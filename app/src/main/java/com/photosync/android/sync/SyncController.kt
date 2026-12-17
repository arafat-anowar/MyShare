package com.photosync.android.sync

import android.content.Context
import com.photosync.android.data.SyncRepository

/**
 * High-level user controls for pausing, resuming, and triggering immediate backups.
 */
class SyncController(
    private val context: Context?,
    private val preferencesStore: SyncPreferencesStore,
    private val syncRepository: SyncRepository,
) {
    fun pauseBackup() {
        preferencesStore.setPaused(true)
        context?.let(SyncScheduler::cancelSync)
    }

    fun resumeBackup() {
        preferencesStore.setPaused(false)
        val prefs = preferencesStore.preferences.value
        context?.let { ctx ->
            SyncScheduler.enqueueSync(ctx, prefs = prefs, replaceExisting = true)
        }
    }

    fun syncNow() {
        if (preferencesStore.preferences.value.isPaused) {
            preferencesStore.setPaused(false)
        }
        val prefs = preferencesStore.preferences.value
        context?.let { ctx ->
            SyncScheduler.enqueueSyncNow(ctx, prefs = prefs)
        }
    }

    suspend fun retryFailed() {
        syncRepository.retryAllFailed()
        if (preferencesStore.preferences.value.isPaused) {
            preferencesStore.setPaused(false)
        }
        val prefs = preferencesStore.preferences.value
        context?.let { ctx ->
            SyncScheduler.enqueueSyncNow(ctx, prefs = prefs)
        }
    }
}
