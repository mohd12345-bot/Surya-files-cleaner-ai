package com.example.data.model

import java.text.DecimalFormat
import kotlin.math.log10
import kotlin.math.pow

data class DeviceStorageInfo(
    val totalBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val freeBytes: Long = 0L,
    val appCacheBytes: Long = 0L,
    val scannedPhotosBytes: Long = 0L,
    val scannedVideosBytes: Long = 0L,
    val scannedAudioBytes: Long = 0L,
    val scannedDocsBytes: Long = 0L,
    val scannedDownloadsBytes: Long = 0L,
    val scannedJunkBytes: Long = 0L
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

enum class CleanupCategoryType {
    JUNK_FILES,
    DUPLICATE_PHOTOS,
    SIMILAR_PHOTOS,
    LARGE_VIDEOS,
    SCREENSHOTS,
    DOWNLOADS,
    DOCUMENTS,
    AUDIO,
    CONTACTS,
    EMAIL
}

enum class FileCategory {
    ALL,
    PHOTOS,
    VIDEOS,
    AUDIO,
    DOCUMENTS,
    DOWNLOADS,
    ARCHIVES,
    APK_AND_TEMP,
    OTHER
}

enum class FileSortOption {
    NAME_ASC,
    SIZE_DESC,
    DATE_DESC
}

data class ScannedFileItem(
    val uriString: String,
    val name: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val mimeType: String,
    val locationLabel: String,
    val category: FileCategory,
    val width: Int = 0,
    val height: Int = 0,
    val sha256: String? = null,
    val dHash: Long? = null,
    val sharpnessScore: Double = 0.0,
    val qualityScore: Double = 0.0,
    val isFavorite: Boolean = false,
    val isScreenshot: Boolean = false,
    val isAppOwned: Boolean = false,
    val isJunkCandidate: Boolean = false,
    val junkReason: String? = null,
    val canDeleteDirectly: Boolean = true
) {
    val resolutionLabel: String
        get() = if (width > 0 && height > 0) "${width}×${height}" else ""
}

data class DuplicateGroup(
    val groupId: String,
    val sha256: String,
    val fileSizeBytes: Long,
    val items: List<ScannedFileItem>,
    val bestItemUri: String
) {
    val recoverableBytes: Long
        get() = (items.size - 1).coerceAtLeast(0) * fileSizeBytes
}

data class SimilarPhotoGroup(
    val groupId: String,
    val items: List<ScannedFileItem>,
    val bestItemUri: String,
    val averageSimilarityPercent: Int
) {
    val potentialSavingsBytes: Long
        get() = items.filter { it.uriString != bestItemUri }.sumOf { it.sizeBytes }
}

data class ScanProgressState(
    val isScanning: Boolean = false,
    val currentStage: String = "",
    val scannedCount: Int = 0,
    val currentFileName: String = "",
    val progressFraction: Float = 0f
)

data class BeforeAfterReport(
    val id: Long = 0L,
    val timestamp: Long,
    val beforeUsedBytes: Long,
    val afterUsedBytes: Long,
    val freedBytes: Long,
    val filesCleanedCount: Int,
    val summaryLabel: String
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
    val value = bytes / 1024.0.pow(digitGroups.toDouble())
    val formatter = if (digitGroups >= 3) DecimalFormat("#,##0.00") else DecimalFormat("#,##0.#")
    return "${formatter.format(value)} ${units[digitGroups]}"
}
