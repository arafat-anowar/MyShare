package com.photosync.android.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.photosync.android.PhotoSyncApp

/**
 * WorkManager worker that executes PhotoSync media scans and chunked uploads.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as PhotoSyncApp
        val fullScan = inputData.getBoolean(KEY_FULL_SCAN, false)
        val result = app.backupEngine.runBackup(fullScan = fullScan)

        return mapBackupResultToWorkerResult(
            result = result,
            runAttemptCount = runAttemptCount,
            onOnline = { app.connectionMonitor.markPairedOnline() },
            onUnpaired = { app.connectionMonitor.markUnpaired() },
        )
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
