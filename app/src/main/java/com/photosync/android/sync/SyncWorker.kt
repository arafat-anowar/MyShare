package com.photosync.android.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.photosync.android.PhotoSyncApp
import kotlinx.coroutines.CancellationException

/**
 * WorkManager worker that executes PhotoSync media scans and chunked uploads
 * while reporting foreground progress notifications.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as PhotoSyncApp
        val notifications = SyncNotificationManager(applicationContext)
        trySetForeground(notifications, BackupProgressState(isSyncing = true))

        val fullScan = inputData.getBoolean(KEY_FULL_SCAN, false)
        var lastNotifiedFile: String? = null
        var lastNotifiedCount = -1

        val result = app.backupEngine.runBackup(fullScan = fullScan) { state ->
            if (state.isSyncing &&
                (state.currentFileName != lastNotifiedFile || state.completedCount != lastNotifiedCount)
            ) {
                lastNotifiedFile = state.currentFileName
                lastNotifiedCount = state.completedCount
                trySetForeground(notifications, state)
            }
        }

        if (result is BackupRunResult.Completed) {
            notifications.notifyResult(result.uploadedCount, result.failedCount)
        }

        return mapBackupResultToWorkerResult(
            result = result,
            runAttemptCount = runAttemptCount,
            onOnline = { app.connectionMonitor.markPairedOnline() },
            onUnpaired = { app.connectionMonitor.markUnpaired() },
        )
    }

    private suspend fun trySetForeground(
        notifications: SyncNotificationManager,
        state: BackupProgressState,
    ) {
        try {
            setForeground(notifications.buildForegroundInfo(state))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            // Best-effort foreground promotion when background restrictions block promotion.
        }
    }

    companion object {
        const val KEY_FULL_SCAN = "full_scan"

        fun mapBackupResultToWorkerResult(
            result: BackupRunResult,
            runAttemptCount: Int,
            maxRetries: Int = 5,
            onOnline: () -> Unit = {},
            onUnpaired: () -> Unit = {},
        ): Result = when (result) {
            is BackupRunResult.Completed -> {
                onOnline()
                if (result.failedCount > 0 && runAttemptCount < maxRetries) {
                    Result.retry()
                } else {
                    Result.success()
                }
            }
            BackupRunResult.NothingToUpload -> {
                onOnline()
                Result.success()
            }
            BackupRunResult.NotPaired -> {
                onUnpaired()
                Result.success()
            }
            BackupRunResult.Paused -> Result.success()
            BackupRunResult.PcOffline -> {
                if (runAttemptCount < maxRetries) Result.retry() else Result.failure()
            }
        }
    }
}
