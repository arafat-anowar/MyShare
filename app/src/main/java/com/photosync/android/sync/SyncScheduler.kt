package com.photosync.android.sync

import android.content.Context
import android.provider.MediaStore
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/**
 * Configures and enqueues WorkManager backup, MediaStore observation, and periodic scan jobs.
 */
object SyncScheduler {
    const val UNIQUE_WORK_SYNC = "photosync_upload_work"
    const val UNIQUE_WORK_MEDIA_OBSERVER = "photosync_media_observer_work"
    const val UNIQUE_WORK_PERIODIC_SCAN = "photosync_periodic_scan_work"

    const val TAG_SYNC = "photosync_sync"
    const val TAG_MEDIA_OBSERVER = "photosync_media_observer"
    const val TAG_PERIODIC_SCAN = "photosync_periodic_scan"

    fun buildSyncConstraints(prefs: SyncPreferences = SyncPreferences()): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(
                if (prefs.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
            )
            .setRequiresCharging(prefs.chargingOnly)
            .build()

    fun buildSyncRequest(
        fullScan: Boolean = false,
        prefs: SyncPreferences = SyncPreferences(),
        constraints: Constraints = buildSyncConstraints(prefs),
    ): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(SyncWorker.KEY_FULL_SCAN to fullScan))
            .addTag(TAG_SYNC)
            .build()

    fun buildMediaObserverConstraints(
        imageUri: android.net.Uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        videoUri: android.net.Uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
    ): Constraints =
        Constraints.Builder()
            .addContentUriTrigger(imageUri, true)
            .addContentUriTrigger(videoUri, true)
            .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(30, TimeUnit.SECONDS)
            .build()

    fun buildMediaObserverRequest(
        constraints: Constraints = buildMediaObserverConstraints(),
    ): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<MediaObserverWorker>()
            .setConstraints(constraints)
            .addTag(TAG_MEDIA_OBSERVER)
            .build()

    fun buildPeriodicScanRequest(repeatIntervalHours: Long = 6L): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<PeriodicScanWorker>(repeatIntervalHours, TimeUnit.HOURS)
            .addTag(TAG_PERIODIC_SCAN)
            .build()

    fun buildSyncNowRequest(prefs: SyncPreferences = SyncPreferences()): OneTimeWorkRequest {
        val manualPrefs = prefs.copy(chargingOnly = false)
        return OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(buildSyncConstraints(manualPrefs))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setInputData(workDataOf(SyncWorker.KEY_FULL_SCAN to true))
            .addTag(TAG_SYNC)
            .build()
    }

    fun enqueueSyncNow(
        context: Context,
        prefs: SyncPreferences = SyncPreferences(),
    ) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_SYNC,
            ExistingWorkPolicy.REPLACE,
            buildSyncNowRequest(prefs),
        )
    }

    fun enqueueSync(
        context: Context,
        prefs: SyncPreferences = SyncPreferences(),
        fullScan: Boolean = false,
        replaceExisting: Boolean = false,
    ) {
        if (prefs.isPaused) return
        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_SYNC,
            policy,
            buildSyncRequest(fullScan = fullScan, prefs = prefs),
        )
    }

    fun scheduleMediaContentObserver(
        context: Context,
        replaceExisting: Boolean = false,
    ) {
        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_MEDIA_OBSERVER,
            policy,
            buildMediaObserverRequest(),
        )
    }

    fun schedulePeriodicScan(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_PERIODIC_SCAN,
            ExistingPeriodicWorkPolicy.KEEP,
            buildPeriodicScanRequest(),
        )
    }

    fun cancelSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_SYNC)
    }

    fun cancelMediaContentObserver(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_MEDIA_OBSERVER)
    }

    fun cancelPeriodicScan(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_PERIODIC_SCAN)
    }
}
