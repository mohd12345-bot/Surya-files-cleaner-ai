package com.example.data.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Xml
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.CleanerDao
import com.example.data.local.TrashRecordEntity
import com.example.data.model.FileCategory
import com.example.data.model.SmsCategory
import com.example.data.model.SmsMessagePreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ManagedFileNode(
    val id: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String,
    val category: FileCategory,
    val locationPath: String,
    val localFilePath: String? = null,
    val documentUri: String? = null
)

class FileManagerRepository(
    private val context: Context,
    private val dao: CleanerDao
) {
    val workspaceRoot: File
        get() = File(context.filesDir, "my_files").apply {
            if (!exists()) {
                mkdirs()
                File(this, "Documents").mkdirs()
                File(this, "Archives").mkdirs()
                File(this, "Restored").mkdirs()
            }
        }

    val trashDir: File
        get() = File(context.filesDir, "recycle_bin").apply { mkdirs() }

    val trashRecordsFlow: Flow<List<TrashRecordEntity>> = dao.getTrashRecords()

    suspend fun listLocalDirectory(dir: File): List<ManagedFileNode> = withContext(Dispatchers.IO) {
        val children = dir.listFiles() ?: return@withContext emptyList()
        children
            .filter { it.name != "recycle_bin" }
            .map { file ->
                ManagedFileNode(
                    id = file.absolutePath,
                    name = file.name,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                    lastModified = file.lastModified(),
                    mimeType = guessMime(file.name),
                    category = if (file.isDirectory) FileCategory.ALL else classifyByName(file.name),
                    locationPath = file.parentFile?.name ?: "Workspace",
                    localFilePath = file.absolutePath
                )
            }
    }

    suspend fun listSafDirectory(treeUri: Uri): List<ManagedFileNode> = withContext(Dispatchers.IO) {
        val doc = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        listSafDocumentChildren(doc, doc.name ?: "Storage")
    }

    suspend fun listSafDocumentChildren(parent: DocumentFile, locationLabel: String): List<ManagedFileNode> =
        withContext(Dispatchers.IO) {
            val children = runCatching { parent.listFiles() }.getOrElse { emptyArray() }
            children.mapNotNull { child ->
                val name = child.name ?: return@mapNotNull null
                ManagedFileNode(
                    id = child.uri.toString(),
                    name = name,
                    isDirectory = child.isDirectory,
                    sizeBytes = if (child.isDirectory) 0L else child.length(),
                    lastModified = child.lastModified(),
                    mimeType = child.type ?: guessMime(name),
                    category = if (child.isDirectory) FileCategory.ALL else classifyByName(name),
                    locationPath = locationLabel,
                    documentUri = child.uri.toString()
                )
            }
        }

    suspend fun createFolder(parentDir: File, folderName: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val sanitized = folderName.trim().replace('/', '_')
            require(sanitized.isNotEmpty()) { "Folder name cannot be empty" }
            val target = File(parentDir, sanitized)
            if (!target.exists() && !target.mkdirs()) {
                throw IllegalStateException("Could not create folder")
            }
            target
        }
    }

    suspend fun renameNode(node: ManagedFileNode, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = newName.trim().replace('/', '_')
            require(cleanName.isNotEmpty()) { "Name cannot be empty" }
            if (node.localFilePath != null) {
                val src = File(node.localFilePath)
                val dest = File(src.parentFile, cleanName)
                require(src.renameTo(dest)) { "Rename failed" }
            } else if (node.documentUri != null) {
                val doc = DocumentFile.fromSingleUri(context, Uri.parse(node.documentUri))
                    ?: throw IllegalStateException("Document unavailable")
                require(doc.renameTo(cleanName)) { "SAF rename failed" }
            }
        }
    }

    suspend fun copyOrMoveToLocalFolder(
        node: ManagedFileNode,
        destinationDir: File,
        isMove: Boolean
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destinationDir.mkdirs()
            val target = uniqueFile(destinationDir, node.name)
            if (node.localFilePath != null) {
                val src = File(node.localFilePath)
                if (src.isDirectory) {
                    src.copyRecursively(target, overwrite = false)
                    if (isMove) src.deleteRecursively()
                } else {
                    src.copyTo(target, overwrite = false)
                    if (isMove) src.delete()
                }
            } else if (node.documentUri != null) {
                val uri = Uri.parse(node.documentUri)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Unable to read source file")
                if (isMove) {
                    DocumentFile.fromSingleUri(context, uri)?.delete()
                }
            }
            target
        }
    }

    suspend fun compressToZip(node: ManagedFileNode, outputDir: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = node.name.substringBeforeLast('.')
            val zipFile = uniqueFile(outputDir, "$baseName.zip")
            ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
                if (node.localFilePath != null) {
                    val src = File(node.localFilePath)
                    addFileToZip(src, src.name, zos)
                } else if (node.documentUri != null) {
                    val uri = Uri.parse(node.documentUri)
                    zos.putNextEntry(ZipEntry(node.name))
                    context.contentResolver.openInputStream(uri)?.use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            zipFile
        }
    }

    suspend fun extractZip(node: ManagedFileNode, outputDir: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val targetDir = uniqueFile(outputDir, node.name.substringBeforeLast('.') + "_extracted")
            targetDir.mkdirs()
            val canonicalTarget = targetDir.canonicalPath

            val inputStream = when {
                node.localFilePath != null -> FileInputStream(File(node.localFilePath))
                node.documentUri != null -> context.contentResolver.openInputStream(Uri.parse(node.documentUri))
                else -> null
            } ?: throw IllegalStateException("Cannot open ZIP archive")

            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(targetDir, entry.name)
                    // Zip-slip path traversal guard
                    require(outFile.canonicalPath.startsWith(canonicalTarget + File.separator)) {
                        "Unsafe ZIP entry blocked: ${entry.name}"
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            targetDir
        }
    }

    suspend fun moveToRecycleBin(node: ManagedFileNode): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val trashFile = uniqueFile(trashDir, "${System.currentTimeMillis()}_${node.name}")
            var moved = false
            if (node.localFilePath != null) {
                val src = File(node.localFilePath)
                if (src.isFile) {
                    src.copyTo(trashFile, overwrite = true)
                    moved = src.delete()
                } else if (src.isDirectory) {
                    moved = src.deleteRecursively()
                    return@runCatching
                }
            } else if (node.documentUri != null) {
                val uri = Uri.parse(node.documentUri)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    trashFile.outputStream().use { output -> input.copyTo(output) }
                }
                val doc = DocumentFile.fromSingleUri(context, uri)
                moved = doc?.delete() == true
            }
            if (moved) {
                dao.insertTrashRecord(
                    TrashRecordEntity(
                        originalName = node.name,
                        originalLocation = node.localFilePath ?: node.locationPath,
                        trashFilePath = trashFile.absolutePath,
                        mimeType = node.mimeType,
                        sizeBytes = node.sizeBytes.coerceAtLeast(trashFile.length()),
                        deletedAt = System.currentTimeMillis(),
                        canRestoreToOriginalPath = node.localFilePath != null
                    )
                )
            } else {
                trashFile.delete()
                throw IllegalStateException("Could not delete source file")
            }
        }
    }

    suspend fun restoreTrashRecord(record: TrashRecordEntity): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val trashFile = File(record.trashFilePath)
            require(trashFile.exists()) { "Recycle bin file is no longer available" }
            val restoreDir = File(workspaceRoot, "Restored").apply { mkdirs() }
            val target = uniqueFile(restoreDir, record.originalName)
            trashFile.copyTo(target, overwrite = false)
            trashFile.delete()
            dao.deleteTrashRecord(record.id)
            target
        }
    }

    suspend fun permanentlyDeleteTrashRecord(record: TrashRecordEntity) = withContext(Dispatchers.IO) {
        File(record.trashFilePath).delete()
        dao.deleteTrashRecord(record.id)
    }

    suspend fun emptyRecycleBin(): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        trashDir.listFiles()?.forEach { f ->
            freed += f.length()
            f.delete()
        }
        dao.clearTrashRecords()
        freed
    }

    fun buildShareIntent(node: ManagedFileNode): Intent? {
        val shareUri: Uri = when {
            node.localFilePath != null -> {
                val file = File(node.localFilePath)
                if (!file.exists() || file.isDirectory) return null
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            node.documentUri != null -> Uri.parse(node.documentUri)
            else -> return null
        }
        return Intent(Intent.ACTION_SEND).apply {
            type = node.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * Parses a standard local SMS Backup XML file (opened via SAF) on-device to preview categories
     * without requesting restricted READ_SMS permissions.
     */
    suspend fun parseSmsBackupXml(uri: Uri): Result<List<SmsMessagePreview>> = withContext(Dispatchers.IO) {
        runCatching {
            val results = mutableListOf<SmsMessagePreview>()
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                parser.setInput(stream, null)
                var event = parser.eventType
                var idx = 0
                while (event != XmlPullParser.END_DOCUMENT && results.size < 300) {
                    if (event == XmlPullParser.START_TAG && parser.name.equals("sms", ignoreCase = true)) {
                        val sender = parser.getAttributeValue(null, "address") ?: "Unknown"
                        val body = parser.getAttributeValue(null, "body") ?: ""
                        val ts = parser.getAttributeValue(null, "date")?.toLongOrNull() ?: System.currentTimeMillis()
                        results.add(
                            SmsMessagePreview(
                                id = "sms_${idx++}",
                                sender = sender,
                                body = body,
                                timestampMs = ts,
                                category = classifySms(sender, body)
                            )
                        )
                    }
                    event = parser.next()
                }
            }
            results
        }
    }

    private fun classifySms(sender: String, body: String): SmsCategory {
        val lower = body.lowercase()
        return when {
            lower.contains("otp") || lower.contains("verification code") ||
                Regex("\\b\\d{4,6}\\b").containsMatchIn(lower) &&
                (lower.contains("code") || lower.contains("pin") || lower.contains("verify")) -> SmsCategory.OTP
            lower.contains("debited") || lower.contains("credited") || lower.contains("a/c") ||
                lower.contains("bank") || lower.contains("upi") || lower.contains("txn") -> SmsCategory.TRANSACTION
            lower.contains("offer") || lower.contains("sale") || lower.contains("discount") ||
                lower.contains("promo") || lower.contains("cashback") || lower.contains("% off") ||
                sender.any { it.isLetter() } -> SmsCategory.PROMOTIONAL
            else -> SmsCategory.PERSONAL
        }
    }

    private fun addFileToZip(file: File, entryName: String, zos: ZipOutputStream) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                addFileToZip(child, "$entryName/${child.name}", zos)
            }
        } else {
            zos.putNextEntry(ZipEntry(entryName))
            file.inputStream().use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val base = name.substringBeforeLast('.', name)
        val ext = if (name.contains('.')) ".${name.substringAfterLast('.')}" else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$counter$ext")
            counter++
        }
        return candidate
    }

    private fun classifyByName(name: String): FileCategory {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg", "png", "webp", "heic", "gif" -> FileCategory.PHOTOS
            "mp4", "mkv", "mov", "avi", "webm" -> FileCategory.VIDEOS
            "mp3", "wav", "aac", "flac", "ogg", "m4a" -> FileCategory.AUDIO
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "xml", "json" -> FileCategory.DOCUMENTS
            "zip", "rar", "7z", "tar", "gz" -> FileCategory.ARCHIVES
            "apk", "tmp", "log", "bak" -> FileCategory.APK_AND_TEMP
            else -> FileCategory.OTHER
        }
    }

    private fun guessMime(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "mp4" -> "video/mp4"
            "mp3" -> "audio/mpeg"
            "pdf" -> "application/pdf"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            "json" -> "application/json"
            "xml" -> "application/xml"
            else -> "application/octet-stream"
        }
    }
}
