package com.photosync.android.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

/**
 * Configures and enqueues WorkManager backup jobs.
 */
object SyncScheduler {
    const val UNIQUE_WORK_SYNC = "photosync_upload_work"
    const val TAG_SYNC = "photosync_sync"

    fun buildSyncConstraints(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

    fun buildSyncRequest(
        fullScan: Boolean = false,
        constraints: Constraints = buildSyncConstraints(),
    ): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(SyncWorker.KEY_FULL_SCAN to fullScan))
            .addTag(TAG_SYNC)
            .build()

    fun enqueueSync(
        context: Context,
        fullScan: Boolean = false,
        replaceExisting: Boolean = false,
    ) {
        val policy = if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        WorkManager.getInstance(context).enqueueUniqueWork(
            UNIQUE_WORK_SYNC,
            policy,
            buildSyncRequest(fullScan = fullScan),
        )
    }

    fun cancelSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_SYNC)
    }
}
