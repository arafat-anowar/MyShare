package com.photosync.android.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.photosync.android.PhotoSyncApp
import com.photosync.android.permissions.MediaAccessLevel
import com.photosync.android.permissions.MediaPermissions

/**
 * WorkManager content-URI trigger worker that detects new photos and videos in MediaStore.
 */
class MediaObserverWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as PhotoSyncApp
        val prefs = app.preferencesStore.preferences.value
        val hasAccess = MediaPermissions.currentAccessLevel(applicationContext) != MediaAccessLevel.Denied
        val isPaired = app.pairingRepository.credentials.value != null

        if (hasAccess && isPaired) {
            val sinceSeconds = if (prefs.lastScanMillis > 0L) {
                ((prefs.lastScanMillis / 1000L) - 60L).coerceAtLeast(0L)
            } else {
                null
            }
            val inserted = app.backupEngine.scanLibrary(sinceModifiedSeconds = sinceSeconds)
            if (!prefs.isPaused && (inserted > 0 || app.syncRepository.getQueuedItems(limit = 1).isNotEmpty())) {
                SyncScheduler.enqueueSync(applicationContext, prefs = prefs, fullScan = false)
            }
        }

        if (isPaired) {
            SyncScheduler.scheduleMediaContentObserver(applicationContext, replaceExisting = true)
        }
        return Result.success()
    }
}
