package com.photosync.android.security

/**
 * Pure state machine deciding when PhotoSync should present its biometric lock gate.
 */
object AppLockPolicy {
    fun initialLockState(appLockEnabled: Boolean): Boolean = appLockEnabled

    /**
     * Returns whether the app should lock upon backgrounding (`ON_STOP`).
     * External system dialogs (such as `BiometricPrompt`, Share chooser, or OS delete sheets)
     * trigger transient stops and must pass [suppressBackgroundLock] = true so the user isn't locked mid-flow.
     */
    fun shouldLockOnBackground(
        appLockEnabled: Boolean,
        lockOnBackground: Boolean,
        isAlreadyLocked: Boolean,
        isAuthenticating: Boolean,
        suppressBackgroundLock: Boolean,
    ): Boolean {
        if (!appLockEnabled || !lockOnBackground) return false
        if (isAlreadyLocked || isAuthenticating || suppressBackgroundLock) return false
        return true
    }

    /**
     * Returns the updated lock flag when the user turns App Lock on or off in Settings.
     */
    fun onLockSettingChanged(
        currentlyLocked: Boolean,
        newAppLockEnabled: Boolean,
    ): Boolean = if (!newAppLockEnabled) false else currentlyLocked
}
