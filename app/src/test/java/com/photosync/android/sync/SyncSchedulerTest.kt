package com.photosync.android.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncSchedulerTest {

    @Test
    fun `buildSyncRequest enforces unmetered network when wifiOnly is true`() {
        val wifiRequest = SyncScheduler.buildSyncRequest(
            fullScan = true,
            prefs = SyncPreferences(wifiOnly = true),
        )
        assertEquals(NetworkType.UNMETERED, wifiRequest.workSpec.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, wifiRequest.workSpec.backoffPolicy)
        assertEquals(30_000L, wifiRequest.workSpec.backoffDelayDuration)
        assertTrue(wifiRequest.workSpec.input.getBoolean(SyncWorker.KEY_FULL_SCAN, false))
        assertTrue(SyncScheduler.TAG_SYNC in wifiRequest.tags)

        val anyNetRequest = SyncScheduler.buildSyncRequest(
            fullScan = false,
            prefs = SyncPreferences(wifiOnly = false, chargingOnly = true),
        )
        assertEquals(NetworkType.CONNECTED, anyNetRequest.workSpec.constraints.requiredNetworkType)
        assertTrue(anyNetRequest.workSpec.constraints.requiresCharging())
    }

    @Test
    fun `buildSyncNowRequest is expedited and ignores chargingOnly gate`() {
        val request = SyncScheduler.buildSyncNowRequest(
            prefs = SyncPreferences(wifiOnly = true, chargingOnly = true),
        )
        assertTrue(request.workSpec.expedited)
        assertEquals(NetworkType.UNMETERED, request.workSpec.constraints.requiredNetworkType)
        assertEquals(false, request.workSpec.constraints.requiresCharging())
        assertTrue(request.workSpec.input.getBoolean(SyncWorker.KEY_FULL_SCAN, false))
    }

    @Test
    fun `buildMediaObserverRequest watches tag`() {
        val request = SyncScheduler.buildMediaObserverRequest(constraints = Constraints.NONE)
        assertTrue(SyncScheduler.TAG_MEDIA_OBSERVER in request.tags)
    }

    @Test
    fun `buildPeriodicScanRequest configures 6 hour periodic interval`() {
        val request = SyncScheduler.buildPeriodicScanRequest()
        assertTrue(request.workSpec.isPeriodic)
        assertEquals(6L * 60L * 60L * 1000L, request.workSpec.intervalDuration)
        assertTrue(SyncScheduler.TAG_PERIODIC_SCAN in request.tags)
    }

    @Test
    fun `worker result mapping handles completed, offline, paused, and retry cap`() {
        assertEquals(
            ListenableWorker.Result.success(),
            SyncWorker.mapBackupResultToWorkerResult(BackupRunResult.NothingToUpload, runAttemptCount = 0),
        )
        assertEquals(
            ListenableWorker.Result.success(),
            SyncWorker.mapBackupResultToWorkerResult(BackupRunResult.Paused, runAttemptCount = 0),
        )
        assertEquals(
            ListenableWorker.Result.retry(),
            SyncWorker.mapBackupResultToWorkerResult(BackupRunResult.PcOffline, runAttemptCount = 1, maxRetries = 5),
        )
        assertEquals(
            ListenableWorker.Result.failure(),
            SyncWorker.mapBackupResultToWorkerResult(BackupRunResult.PcOffline, runAttemptCount = 5, maxRetries = 5),
        )
    }
}
