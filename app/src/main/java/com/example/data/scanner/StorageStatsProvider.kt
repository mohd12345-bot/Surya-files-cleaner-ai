package com.example.data.scanner

import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.example.data.model.DeviceStorageInfo
import java.io.File

class StorageStatsProvider(private val context: Context) {

    fun getRealStorageInfo(): DeviceStorageInfo {
        val dataDir = Environment.getDataDirectory()
        val statFs = StatFs(dataDir.path)
        val totalBytes = statFs.totalBytes
        val freeBytes = statFs.availableBytes
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val appCacheBytes = computeDirectorySize(context.cacheDir) +
            (context.externalCacheDir?.let { computeDirectorySize(it) } ?: 0L)

        return DeviceStorageInfo(
            totalBytes = totalBytes,
            usedBytes = usedBytes,
            freeBytes = freeBytes,
            appCacheBytes = appCacheBytes
        )
    }

    fun computeDirectorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        dir.listFiles()?.forEach { child ->
            total += if (child.isDirectory) computeDirectorySize(child) else child.length()
        }
        return total
    }
}
