package com.veylco.photosync.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.veylco.photosync.PhotoSyncApp
import com.veylco.photosync.permissions.MediaAccessLevel
import com.veylco.photosync.permissions.MediaPermissions

/**
 * Periodic reconciliation worker that scans MediaStore in case a content URI trigger was missed
 * (for example, while the app was force-stopped or the device restarted).
 */
class PeriodicScanWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as PhotoSyncApp
        val prefs = app.preferencesStore.preferences.value
        val isPaired = app.pairingRepository.credentials.value != null
        val hasAccess = MediaPermissions.currentAccessLevel(applicationContext) != MediaAccessLevel.Denied

        if (!isPaired || !hasAccess) {
            return Result.success()
        }

        app.backupEngine.scanLibrary(sinceModifiedSeconds = null)
        SyncScheduler.scheduleMediaContentObserver(applicationContext, replaceExisting = false)

        if (!prefs.isPaused && app.syncRepository.getQueuedItems(limit = 1).isNotEmpty()) {
            SyncScheduler.enqueueSync(applicationContext, prefs = prefs, fullScan = false)
        }
        return Result.success()
    }
}
