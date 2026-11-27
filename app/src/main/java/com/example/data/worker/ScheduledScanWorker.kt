package com.example.data.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.model.formatBytes
import com.example.data.scanner.StorageStatsProvider
import java.util.concurrent.TimeUnit

class ScheduledScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val stats = StorageStatsProvider(applicationContext).getRealStorageInfo()
        val usedPercent = (stats.usedFraction * 100).toInt()
        if (usedPercent >= 80 || stats.appCacheBytes >= 10L * 1024L * 1024L) {
            showStorageReminderNotification(
                usedPercent = usedPercent,
                freeFormatted = formatBytes(stats.freeBytes)
            )
        }
        return Result.success()
    }

    private fun showStorageReminderNotification(usedPercent: Int, freeFormatted: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val channelId = "storage_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Storage Health Reminders",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Optional low-storage reminders from Smart AI Cleaner"
            }
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Storage is $usedPercent% full")
            .setContentText("$freeFormatted free. Tap to review recoverable files locally.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(1042, notification)
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "smart_ai_cleaner_periodic_check"

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<ScheduledScanWorker>(3, TimeUnit.DAYS)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } else {
                wm.cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}
