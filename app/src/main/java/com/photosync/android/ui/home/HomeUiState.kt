package com.photosync.android.ui.home

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.permissions.MediaAccessLevel
import com.photosync.android.ui.components.PcConnectionStatus

/**
 * High-level display states defined in design-mobile.md Section 5.
 */
enum class HomeBodyState {
    NotPaired,
    PcOffline,
    NoPermission,
    Empty,
    Ready,
}

/**
 * UI state for the Photos home screen.
 */
data class HomeUiState(
    val pcStatus: PcConnectionStatus = PcConnectionStatus.NotPaired,
    val bodyState: HomeBodyState = HomeBodyState.NotPaired,
    val mediaAccessLevel: MediaAccessLevel = MediaAccessLevel.Full,
    val mediaItems: List<SyncMediaEntity> = emptyList(),
    val totalPendingOrActive: Int = 0,
    val completedInBatch: Int = 0,
    val pairedPcName: String? = null,
    val isLoading: Boolean = false,
) {
    val isSyncThreadVisible: Boolean
        get() = totalPendingOrActive > 0 && completedInBatch < totalPendingOrActive

    val syncThreadProgress: Float
        get() = if (totalPendingOrActive <= 0) {
            0f
        } else {
            (completedInBatch.toFloat() / totalPendingOrActive.toFloat()).coerceIn(0f, 1f)
        }
}
