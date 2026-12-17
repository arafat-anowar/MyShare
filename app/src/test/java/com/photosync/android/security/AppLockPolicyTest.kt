package com.photosync.android.security

import com.photosync.android.sync.SyncPreferencesStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockPolicyTest {

    @Test
    fun `initial lock matches appLockEnabled setting`() {
        assertFalse(AppLockPolicy.initialLockState(appLockEnabled = false))
        assertTrue(AppLockPolicy.initialLockState(appLockEnabled = true))
    }

    @Test
    fun `locks on background only when enabled and not suppressed by active auth or picker`() {
        assertTrue(
            AppLockPolicy.shouldLockOnBackground(
                appLockEnabled = true,
                lockOnBackground = true,
                isAlreadyLocked = false,
                isAuthenticating = false,
                suppressBackgroundLock = false,
            ),
        )
        assertFalse(
            AppLockPolicy.shouldLockOnBackground(
                appLockEnabled = true,
                lockOnBackground = false,
                isAlreadyLocked = false,
                isAuthenticating = false,
                suppressBackgroundLock = false,
            ),
        )
        assertFalse(
            AppLockPolicy.shouldLockOnBackground(
                appLockEnabled = true,
                lockOnBackground = true,
                isAlreadyLocked = false,
                isAuthenticating = true,
                suppressBackgroundLock = false,
            ),
        )
        assertFalse(
            AppLockPolicy.shouldLockOnBackground(
                appLockEnabled = true,
                lockOnBackground = true,
                isAlreadyLocked = false,
                isAuthenticating = false,
                suppressBackgroundLock = true,
            ),
        )
    }

    @Test
    fun `disabling app lock immediately clears lock gate`() {
        assertFalse(AppLockPolicy.onLockSettingChanged(currentlyLocked = true, newAppLockEnabled = false))
        assertTrue(AppLockPolicy.onLockSettingChanged(currentlyLocked = true, newAppLockEnabled = true))
    }

    @Test
    fun `preferences store persists app lock and lock on background flags`() {
        val backing = InMemoryStorage()
        val first = SyncPreferencesStore(backing)
        assertFalse(first.preferences.value.appLockEnabled)
        assertTrue(first.preferences.value.lockOnBackground)

        first.setAppLockEnabled(true)
        first.setLockOnBackground(false)

        val reloaded = SyncPreferencesStore(backing)
        assertTrue(reloaded.preferences.value.appLockEnabled)
        assertFalse(reloaded.preferences.value.lockOnBackground)
    }
}
