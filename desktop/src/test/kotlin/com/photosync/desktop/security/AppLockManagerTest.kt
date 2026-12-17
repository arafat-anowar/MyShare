package com.photosync.desktop.security

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class AppLockManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `stores PBKDF2 hash instead of plaintext PIN, enforces cooldown, and locks on minimize`() {
        val configFile = tempFolder.newFolder("security").toPath().resolve("app-lock.properties")
        val manager = AppLockManager(configFile)
        assertFalse(manager.state.value.isConfigured)
        assertFalse(manager.state.value.isAppLocked)

        assertIs<PinSetupResult.Error>(manager.setPin("123"))
        assertIs<PinSetupResult.Success>(manager.setPin("4829"))

        // Stored properties must never contain plaintext PIN
        val diskText = Files.readString(configFile)
        assertFalse(diskText.contains("4829"))

        // Reloading from disk starts locked
        val reloaded = AppLockManager(configFile)
        assertTrue(reloaded.state.value.isConfigured)
        assertTrue(reloaded.state.value.isAppLocked)
        assertFalse(reloaded.state.value.isPrivateAlbumUnlocked)

        // Wrong PIN fails and triggers cooldown after 5 attempts
        val now = 1_000_000L
        repeat(4) {
            assertIs<UnlockResult.InvalidPin>(reloaded.unlockApp("0000", now))
        }
        assertIs<UnlockResult.LockedOut>(reloaded.unlockApp("0000", now))
        assertIs<UnlockResult.LockedOut>(reloaded.unlockApp("4829", now + 5_000L))
        assertIs<UnlockResult.Unlocked>(reloaded.unlockApp("4829", now + 16_000L))
        assertFalse(reloaded.state.value.isAppLocked)
        assertTrue(reloaded.state.value.isPrivateAlbumUnlocked)

        // Minimize-to-lock triggers when enabled
        reloaded.onWindowMinimizedOrHidden()
        assertTrue(reloaded.state.value.isAppLocked)
        assertFalse(reloaded.state.value.isPrivateAlbumUnlocked)

        // Disabling lock-on-minimize leaves app unlocked on minimize
        assertIs<UnlockResult.Unlocked>(reloaded.unlockApp("4829", now + 20_000L))
        reloaded.setLockOnMinimize(false)
        reloaded.onWindowMinimizedOrHidden()
        assertFalse(reloaded.state.value.isAppLocked)

        // Disabling PIN requires current PIN
        assertFalse(reloaded.disablePin("9999"))
        assertTrue(reloaded.disablePin("4829"))
        assertFalse(reloaded.state.value.isConfigured)
        assertFalse(Files.exists(configFile))
    }

    @Test
    fun `private items are hidden from main library and visible only in private queries`() = runTest {
        val dbPath = tempFolder.newFolder("private-db").toPath().resolve("photosync.db")
        val repo = MediaRepository(DesktopDatabaseFactory.open(dbPath))
        try {
            val publicRec = MediaItemRecord(
                id = "pub-1",
                fileName = "public.jpg",
                relativePath = "2026/06/public.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 100L,
                sha256 = "a".repeat(64),
                takenAtMillis = 1000L,
                modifiedAtMillis = 1000L,
                deviceId = "dev-1",
                storedFilePath = "C:/Backup/public.jpg",
                createdAtMillis = 1000L,
            )
            val secretRec = publicRec.copy(
                id = "priv-1",
                fileName = "secret.jpg",
                sha256 = "b".repeat(64),
            )
            repo.saveMedia(publicRec, "Camera")
            repo.saveMedia(secretRec, "Camera")
            repo.setPrivateBatch(listOf("priv-1"), isPrivate = true)

            assertEquals(listOf("pub-1"), repo.listLibraryMedia().map { it.record.id })
            assertEquals(listOf("priv-1"), repo.listPrivateMedia().map { it.record.id })

            repo.setPrivateBatch(listOf("priv-1"), isPrivate = false)
            assertEquals(setOf("pub-1", "priv-1"), repo.listLibraryMedia().map { it.record.id }.toSet())
            assertTrue(repo.listPrivateMedia().isEmpty())
        } finally {
            repo.close()
        }
    }
}
