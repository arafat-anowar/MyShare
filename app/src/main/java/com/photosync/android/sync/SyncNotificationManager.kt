package com.photosync.android.sync

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.photosync.android.MainActivity
import com.photosync.android.R

/**
 * Builds and posts PhotoSync backup progress and completion notifications.
 */
class SyncNotificationManager(
    private val context: Context,
) {
    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Photo backup",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows progress while photos and videos back up to your PC"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildForegroundInfo(progress: BackupProgressState): ForegroundInfo {
        ensureChannel()
        val notification = buildProgressNotification(progress)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    private fun buildProgressNotification(progress: BackupProgressState): Notification {
        val title = formatProgressTitle(progress.completedCount, progress.totalCount)
        val content = progress.currentFileName ?: "Preparing backup..."
        val indeterminate = progress.totalCount <= 0
        val current = if (progress.totalCount > 0) progress.completedCount.coerceIn(0, progress.totalCount) else 0

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sync_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(progress.totalCount.coerceAtLeast(0), current, indeterminate)
            .setContentIntent(openAppPendingIntent())
            .build()
    }

    fun notifyResult(uploadedCount: Int, failedCount: Int) {
        if (uploadedCount <= 0 && failedCount <= 0) return
        if (!hasPostNotificationPermission()) return
        ensureChannel()

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_sync_notification)
            .setContentTitle(formatCompletionTitle(failedCount))
            .setContentText(formatCompletionText(uploadedCount, failedCount))
            .setAutoCancel(true)
            .setContentIntent(openAppPendingIntent())
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_SUMMARY, notification)
        }
    }

    private fun hasPostNotificationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_ID = "photosync_backup"
        const val NOTIFICATION_ID_PROGRESS = 1001
        const val NOTIFICATION_ID_SUMMARY = 1002

        fun formatProgressTitle(completedCount: Int, totalCount: Int): String =
            if (totalCount > 0) {
                val activeIndex = (completedCount + 1).coerceAtMost(totalCount)
                "Backing up $activeIndex of $totalCount"
            } else {
                "Checking for new media"
            }

        fun formatCompletionTitle(failedCount: Int): String =
            if (failedCount > 0) "Backup finished with issues" else "Backup complete"

        fun formatCompletionText(uploadedCount: Int, failedCount: Int): String = when {
            failedCount > 0 && uploadedCount > 0 ->
                "$uploadedCount backed up, $failedCount failed"
            failedCount > 0 ->
                "$failedCount items failed to back up"
            uploadedCount == 1 ->
                "1 item safely backed up to your PC"
            else ->
                "$uploadedCount items safely backed up to your PC"
        }
    }
}
