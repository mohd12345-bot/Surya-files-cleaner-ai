package com.example.data.scanner

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.CleanerDao
import com.example.data.local.FileHashCacheEntity
import com.example.data.local.TrashRecordEntity
import com.example.data.model.DuplicateGroup
import com.example.data.model.FileCategory
import com.example.data.model.ScanProgressState
import com.example.data.model.ScannedFileItem
import com.example.data.model.SimilarPhotoGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

data class FullScanResult(
    val allFiles: List<ScannedFileItem>,
    val duplicateGroups: List<DuplicateGroup>,
    val similarPhotoGroups: List<SimilarPhotoGroup>,
    val junkFiles: List<ScannedFileItem>,
    val largeVideos: List<ScannedFileItem>,
    val screenshots: List<ScannedFileItem>,
    val downloads: List<ScannedFileItem>,
    val documents: List<ScannedFileItem>,
    val audioFiles: List<ScannedFileItem>
) {
    val totalRecoverableBytes: Long
        get() {
            val dupBytes = duplicateGroups.sumOf { it.recoverableBytes }
            val junkBytes = junkFiles.sumOf { it.sizeBytes }
            return dupBytes + junkBytes
        }
}

class DeviceScanEngine(
    private val context: Context,
    private val dao: CleanerDao
) {
    companion object {
        private val JUNK_EXTENSIONS = setOf("tmp", "temp", "log", "bak", "old", "cache", "chk", "dmp")
        private val APK_EXTENSIONS = setOf("apk", "apks", "xapk")
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v")
        private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "aac", "flac", "ogg", "m4a", "opus")
        private val DOC_EXTENSIONS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md")
        private val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz")
        private const val LARGE_VIDEO_THRESHOLD = 20L * 1024L * 1024L // 20 MB
        private const val MAX_HASH_SIZE_BYTES = 150L * 1024L * 1024L // 150 MB cap for SHA-256 safety
    }

    suspend fun runFullScan(
        authorizedFolderUris: Set<String>,
        extraPickedPhotoUris: Set<String>,
        favoriteUris: Set<String>,
        onProgress: (ScanProgressState) -> Unit
    ): FullScanResult = withContext(Dispatchers.IO) {
        val protectedPaths = dao.getProtectedFoldersOnce().map { it.uriOrPath.lowercase() }.toSet()
        val collected = mutableListOf<ScannedFileItem>()

        onProgress(ScanProgressState(true, "Scanning app cache & temporary files…", 0, "", 0.08f))
        scanAppCacheDirectories(collected)

        val folderList = authorizedFolderUris.toList()
        folderList.forEachIndexed { idx, uriStr ->
            coroutineContext.ensureActive()
            if (isProtected(uriStr, protectedPaths)) return@forEachIndexed
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return@forEachIndexed
            val rootDoc = DocumentFile.fromTreeUri(context, uri) ?: return@forEachIndexed
            val rootLabel = rootDoc.name ?: "Authorized Folder"
            onProgress(
                ScanProgressState(
                    isScanning = true,
                    currentStage = "Scanning $rootLabel…",
                    scannedCount = collected.size,
                    currentFileName = rootLabel,
                    progressFraction = 0.15f + (0.35f * (idx + 1) / folderList.size.coerceAtLeast(1))
                )
            )
            traverseDocumentTree(
                doc = rootDoc,
                locationPath = rootLabel,
                protectedPaths = protectedPaths,
                favoriteUris = favoriteUris,
                sink = collected,
                onItemVisited = { name ->
                    onProgress(
                        ScanProgressState(
                            isScanning = true,
                            currentStage = "Scanning $rootLabel…",
                            scannedCount = collected.size,
                            currentFileName = name,
                            progressFraction = 0.15f + (0.35f * (idx + 1) / folderList.size.coerceAtLeast(1))
                        )
                    )
                }
            )
        }

        // Also analyze user-selected Photo Picker URIs
        if (extraPickedPhotoUris.isNotEmpty()) {
            onProgress(ScanProgressState(true, "Analyzing selected photos…", collected.size, "", 0.55f))
            extraPickedPhotoUris.forEach { uriStr ->
                coroutineContext.ensureActive()
                if (collected.none { it.uriString == uriStr }) {
                    inspectPickedUri(Uri.parse(uriStr), favoriteUris)?.let { collected.add(it) }
                }
            }
        }

        // Step 2: Hash exact duplicate candidates (same file size > 0) + analyze all images for perceptual similarity
        onProgress(ScanProgressState(true, "Computing SHA-256 & perceptual hashes…", collected.size, "", 0.65f))
        val sizeCounts = collected.filter { it.sizeBytes > 0L && !it.isAppOwned }
            .groupingBy { it.sizeBytes }.eachCount()

        val enriched = mutableListOf<ScannedFileItem>()
        val totalToProcess = collected.size.coerceAtLeast(1)
        collected.forEachIndexed { index, item ->
            coroutineContext.ensureActive()
            val needsSha = !item.isAppOwned &&
                (sizeCounts[item.sizeBytes] ?: 0) > 1 &&
                item.sizeBytes <= MAX_HASH_SIZE_BYTES
            val isPhoto = item.category == FileCategory.PHOTOS
            val updated = if (needsSha || isPhoto) {
                enrichWithHashes(item, computeSha = needsSha || isPhoto, analyzeImage = isPhoto)
            } else {
                item
            }
            enriched.add(updated)
            if (index % 8 == 0 || index == collected.lastIndex) {
                onProgress(
                    ScanProgressState(
                        isScanning = true,
                        currentStage = "Analyzing duplicates & photo sharpness…",
                        scannedCount = enriched.size,
                        currentFileName = item.name,
                        progressFraction = 0.65f + (0.30f * (index + 1) / totalToProcess)
                    )
                )
            }
        }

        onProgress(ScanProgressState(true, "Grouping exact duplicates & similar photos…", enriched.size, "", 0.96f))

        // Group exact duplicates by (sizeBytes + sha256)
        val duplicateGroups = enriched
            .filter { !it.isAppOwned && !it.sha256.isNullOrEmpty() && it.sizeBytes > 0L }
            .groupBy { "${it.sizeBytes}_${it.sha256}" }
            .filter { it.value.size > 1 }
            .entries
            .mapIndexed { idx, (_, groupItems) ->
                val scored = groupItems.map { it.copy(qualityScore = ImageSimilarityEngine.computeQualityScore(it)) }
                    .sortedByDescending { it.qualityScore }
                val best = scored.first()
                DuplicateGroup(
                    groupId = "dup_$idx",
                    sha256 = best.sha256.orEmpty(),
                    fileSizeBytes = best.sizeBytes,
                    items = scored,
                    bestItemUri = best.uriString
                )
            }
            .sortedByDescending { it.recoverableBytes }

        // Group visually similar photos (distinct from exact SHA-256 duplicates)
        val photosWithDHash = enriched
            .filter { it.category == FileCategory.PHOTOS && it.dHash != null }
            .distinctBy { it.sha256 ?: it.uriString }

        val similarGroups = buildSimilarPhotoGroups(photosWithDHash)

        val junkFiles = enriched.filter { it.isJunkCandidate }.sortedByDescending { it.sizeBytes }
        val largeVideos = enriched
            .filter { it.category == FileCategory.VIDEOS && it.sizeBytes >= LARGE_VIDEO_THRESHOLD }
            .sortedByDescending { it.sizeBytes }
        val screenshots = enriched.filter { it.isScreenshot }.sortedByDescending { it.lastModified }
        val downloads = enriched
            .filter { it.locationLabel.contains("download", ignoreCase = true) && !it.isAppOwned }
            .sortedByDescending { it.sizeBytes }
        val documents = enriched.filter { it.category == FileCategory.DOCUMENTS }.sortedByDescending { it.sizeBytes }
        val audioFiles = enriched.filter { it.category == FileCategory.AUDIO }.sortedByDescending { it.sizeBytes }

        onProgress(ScanProgressState(false, "Scan complete", enriched.size, "", 1f))

        FullScanResult(
            allFiles = enriched,
            duplicateGroups = duplicateGroups,
            similarPhotoGroups = similarGroups,
            junkFiles = junkFiles,
            largeVideos = largeVideos,
            screenshots = screenshots,
            downloads = downloads,
            documents = documents,
            audioFiles = audioFiles
        )
    }

    private fun scanAppCacheDirectories(sink: MutableList<ScannedFileItem>) {
        val dirs = listOfNotNull(context.cacheDir, context.externalCacheDir)
        dirs.forEach { root ->
            collectLocalFilesRecursive(root, "App Cache", sink)
        }
    }

    private fun collectLocalFilesRecursive(dir: File, label: String, sink: MutableList<ScannedFileItem>) {
        val children = dir.listFiles() ?: return
        for (file in children) {
            // Never touch Room databases, shared prefs, or recycle bin
            if (file.name.contains("smart_ai_cleaner_db") || file.name == "recycle_bin") continue
            if (file.isDirectory) {
                collectLocalFilesRecursive(file, label, sink)
            } else if (file.isFile && file.length() > 0L) {
                sink.add(
                    ScannedFileItem(
                        uriString = Uri.fromFile(file).toString(),
                        name = file.name,
                        sizeBytes = file.length(),
                        lastModified = file.lastModified(),
                        mimeType = "application/octet-stream",
                        locationLabel = label,
                        category = FileCategory.APK_AND_TEMP,
                        isAppOwned = true,
                        isJunkCandidate = true,
                        junkReason = "App-owned temporary cache"
                    )
                )
            }
        }
    }

    private suspend fun traverseDocumentTree(
        doc: DocumentFile,
        locationPath: String,
        protectedPaths: Set<String>,
        favoriteUris: Set<String>,
        sink: MutableList<ScannedFileItem>,
        onItemVisited: (String) -> Unit,
        depth: Int = 0
    ) {
        if (depth > 6) return
        coroutineContext.ensureActive()
        val uriStr = doc.uri.toString()
        if (isProtected(uriStr, protectedPaths) || isProtected(locationPath, protectedPaths)) return

        val children = runCatching { doc.listFiles() }.getOrElse { emptyArray() }
        for (child in children) {
            coroutineContext.ensureActive()
            val childName = child.name ?: continue
            // Skip Android system or hidden protected directories
            if (childName.startsWith(".") && !childName.equals(".thumbnails", ignoreCase = true)) continue
            if (childName.equals("Android", ignoreCase = true)) continue

            if (child.isDirectory) {
                traverseDocumentTree(
                    doc = child,
                    locationPath = "$locationPath/$childName",
                    protectedPaths = protectedPaths,
                    favoriteUris = favoriteUris,
                    sink = sink,
                    onItemVisited = onItemVisited,
                    depth = depth + 1
                )
            } else if (child.isFile) {
                val size = child.length().coerceAtLeast(0L)
                val mime = child.type ?: guessMime(childName)
                val ext = childName.substringAfterLast('.', "").lowercase()
                val category = classifyCategory(ext, mime, locationPath)
                val isScreenshot = category == FileCategory.PHOTOS &&
                    (childName.contains("screenshot", ignoreCase = true) ||
                        locationPath.contains("screenshot", ignoreCase = true))
                val (isJunk, junkReason) = evaluateJunk(childName, ext, locationPath, size)

                sink.add(
                    ScannedFileItem(
                        uriString = child.uri.toString(),
                        name = childName,
                        sizeBytes = size,
                        lastModified = child.lastModified(),
                        mimeType = mime,
                        locationLabel = locationPath,
                        category = category,
                        isFavorite = child.uri.toString() in favoriteUris,
                        isScreenshot = isScreenshot,
                        isAppOwned = false,
                        isJunkCandidate = isJunk,
                        junkReason = junkReason,
                        canDeleteDirectly = true
                    )
                )
                onItemVisited(childName)
            }
        }
    }

    private fun inspectPickedUri(uri: Uri, favoriteUris: Set<String>): ScannedFileItem? {
        return runCatching {
            val resolver = context.contentResolver
            var name = uri.lastPathSegment ?: "Photo"
            var size = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = c.getString(nameIdx) ?: name
                    if (sizeIdx >= 0) size = c.getLong(sizeIdx)
                }
            }
            val mime = resolver.getType(uri) ?: guessMime(name)
            val ext = name.substringAfterLast('.', "").lowercase()
            val category = classifyCategory(ext, mime, "Photo Picker")
            ScannedFileItem(
                uriString = uri.toString(),
                name = name,
                sizeBytes = size,
                lastModified = System.currentTimeMillis(),
                mimeType = mime,
                locationLabel = "Selected Media",
                category = category,
                isFavorite = uri.toString() in favoriteUris,
                isScreenshot = name.contains("screenshot", ignoreCase = true),
                canDeleteDirectly = false
            )
        }.getOrNull()
    }

    private suspend fun enrichWithHashes(
        item: ScannedFileItem,
        computeSha: Boolean,
        analyzeImage: Boolean
    ): ScannedFileItem {
        val cached = dao.getCachedHash(item.uriString)
        if (cached != null &&
            cached.sizeBytes == item.sizeBytes &&
            cached.lastModified == item.lastModified &&
            (!analyzeImage || cached.dHash != null)
        ) {
            return item.copy(
                sha256 = cached.sha256,
                dHash = cached.dHash,
                sharpnessScore = cached.sharpnessScore,
                width = cached.width,
                height = cached.height
            )
        }

        val uri = Uri.parse(item.uriString)
        val sha = if (computeSha) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.let {
                    ImageSimilarityEngine.computeSha256(it)
                }
            }.getOrNull()
        } else null

        val imgResult = if (analyzeImage) {
            ImageSimilarityEngine.analyzeImage(context.contentResolver, uri)
        } else {
            ImageAnalysisResult(null, 0.0, 0, 0)
        }

        if (sha != null) {
            dao.upsertHash(
                FileHashCacheEntity(
                    uriString = item.uriString,
                    sizeBytes = item.sizeBytes,
                    lastModified = item.lastModified,
                    sha256 = sha,
                    dHash = imgResult.dHash,
                    sharpnessScore = imgResult.sharpnessScore,
                    width = imgResult.width,
                    height = imgResult.height
                )
            )
        }

        return item.copy(
            sha256 = sha,
            dHash = imgResult.dHash,
            sharpnessScore = imgResult.sharpnessScore,
            width = imgResult.width,
            height = imgResult.height
        )
    }

    private fun buildSimilarPhotoGroups(photos: List<ScannedFileItem>): List<SimilarPhotoGroup> {
        val visited = BooleanArray(photos.size)
        val groups = mutableListOf<SimilarPhotoGroup>()

        for (i in photos.indices) {
            if (visited[i]) continue
            val cluster = mutableListOf(photos[i])
            visited[i] = true
            var simSum = 0
            var pairs = 0

            for (j in i + 1 until photos.size) {
                if (visited[j]) continue
                if (ImageSimilarityEngine.isVisuallySimilar(photos[i], photos[j], maxHammingDistance = 10)) {
                    visited[j] = true
                    cluster.add(photos[j])
                    val h1 = photos[i].dHash
                    val h2 = photos[j].dHash
                    if (h1 != null && h2 != null) {
                        simSum += ImageSimilarityEngine.similarityPercent(h1, h2)
                        pairs++
                    }
                }
            }

            if (cluster.size > 1) {
                val scored = cluster.map { it.copy(qualityScore = ImageSimilarityEngine.computeQualityScore(it)) }
                    .sortedByDescending { it.qualityScore }
                val avgSim = if (pairs > 0) (simSum / pairs) else 88
                groups.add(
                    SimilarPhotoGroup(
                        groupId = "sim_${groups.size}",
                        items = scored,
                        bestItemUri = scored.first().uriString,
                        averageSimilarityPercent = avgSim
                    )
                )
            }
        }
        return groups.sortedByDescending { it.potentialSavingsBytes }
    }

    /**
     * Moves supported files into the app-managed Recycle Bin first (copy + remove original),
     * or permanently deletes when requested after explicit user confirmation.
     */
    suspend fun cleanItems(
        items: List<ScannedFileItem>,
        moveToTrash: Boolean
    ): Pair<Int, Long> = withContext(Dispatchers.IO) {
        var cleanedCount = 0
        var freedBytes = 0L
        val trashDir = File(context.filesDir, "recycle_bin").apply { mkdirs() }

        for (item in items) {
            val uri = Uri.parse(item.uriString)
            if (item.isAppOwned && uri.scheme == "file") {
                val localFile = uri.path?.let { File(it) }
                if (localFile != null && localFile.exists()) {
                    val size = localFile.length()
                    if (localFile.delete()) {
                        cleanedCount++
                        freedBytes += size
                    }
                }
                continue
            }

            val doc = DocumentFile.fromSingleUri(context, uri)
            if (doc != null && doc.exists() && item.canDeleteDirectly) {
                if (moveToTrash && item.sizeBytes <= 50L * 1024L * 1024L) {
                    val trashFile = File(trashDir, "${System.currentTimeMillis()}_${item.name.replace('/', '_')}")
                    val copied = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            trashFile.outputStream().use { output -> input.copyTo(output) }
                        }
                        trashFile.exists() && trashFile.length() > 0L
                    }.getOrDefault(false)

                    if (copied && doc.delete()) {
                        dao.insertTrashRecord(
                            TrashRecordEntity(
                                originalName = item.name,
                                originalLocation = item.locationLabel,
                                trashFilePath = trashFile.absolutePath,
                                mimeType = item.mimeType,
                                sizeBytes = item.sizeBytes,
                                deletedAt = System.currentTimeMillis(),
                                canRestoreToOriginalPath = true
                            )
                        )
                        cleanedCount++
                        freedBytes += item.sizeBytes
                    } else {
                        trashFile.delete()
                    }
                } else {
                    if (doc.delete()) {
                        cleanedCount++
                        freedBytes += item.sizeBytes
                    }
                }
            }
        }
        cleanedCount to freedBytes
    }

    private fun evaluateJunk(name: String, ext: String, location: String, size: Long): Pair<Boolean, String?> {
        return when {
            ext in JUNK_EXTENSIONS -> true to "Temporary / log file (.$ext)"
            ext in APK_EXTENSIONS -> true to "Leftover installer (.apk)"
            location.contains(".thumbnails", ignoreCase = true) -> true to "Thumbnail cache file"
            size == 0L -> true to "Empty 0-byte file"
            else -> false to null
        }
    }

    private fun classifyCategory(ext: String, mime: String, location: String): FileCategory {
        return when {
            mime.startsWith("image/") || ext in IMAGE_EXTENSIONS -> FileCategory.PHOTOS
            mime.startsWith("video/") || ext in VIDEO_EXTENSIONS -> FileCategory.VIDEOS
            mime.startsWith("audio/") || ext in AUDIO_EXTENSIONS -> FileCategory.AUDIO
            ext in APK_EXTENSIONS || ext in JUNK_EXTENSIONS -> FileCategory.APK_AND_TEMP
            ext in ARCHIVE_EXTENSIONS -> FileCategory.ARCHIVES
            ext in DOC_EXTENSIONS || mime.startsWith("text/") || mime == "application/pdf" -> FileCategory.DOCUMENTS
            location.contains("download", ignoreCase = true) -> FileCategory.DOWNLOADS
            else -> FileCategory.OTHER
        }
    }

    private fun guessMime(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    private fun isProtected(candidate: String, protectedPaths: Set<String>): Boolean {
        val lower = candidate.lowercase()
        return protectedPaths.any { lower.contains(it) }
    }
}
