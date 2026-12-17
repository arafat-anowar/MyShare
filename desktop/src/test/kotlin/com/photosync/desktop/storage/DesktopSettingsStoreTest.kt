package com.photosync.desktop.storage

import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.UploadInitRequest
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSettingsStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists backup folder, tray, and auto-start settings`() {
        val root = tempFolder.newFolder("cfg").toPath()
        val settingsFile = root.resolve("desktop-settings.properties")
        val customBackup = root.resolve("D_Photos")

        val store = DesktopSettingsStore(settingsFile)
        assertTrue(store.settings.value.minimizeToTrayOnClose)
        assertFalse(store.settings.value.autoStartEnabled)

        store.updateBackupFolder(customBackup)
        store.updateMinimizeToTray(false)
        store.updateAutoStart(true)

        val reloaded = DesktopSettingsStore(settingsFile)
        assertEquals(customBackup.toAbsolutePath().normalize(), reloaded.settings.value.backupFolder)
        assertFalse(reloaded.settings.value.minimizeToTrayOnClose)
        assertTrue(reloaded.settings.value.autoStartEnabled)
        assertTrue(Files.isDirectory(customBackup))
    }

    @Test
    fun `upload session manager writes new uploads to updated backup folder`() = runTest {
        val root = tempFolder.newFolder("picker-flow").toPath()
        val store = DesktopSettingsStore(root.resolve("desktop-settings.properties"))
        val folderA = root.resolve("FolderA")
        val folderB = root.resolve("FolderB")
        store.updateBackupFolder(folderA)

        val manager = UploadSessionManager(
            backupRootProvider = { store.settings.value.backupFolder },
            thumbnailGenerator = ThumbnailGenerator(cacheDir = root.resolve("thumbs")),
        )

        store.updateBackupFolder(folderB)
        val payload = "picked folder test".toByteArray()
        val sha = Sha256Hasher.hashBytes(payload)
        val init = manager.initUpload(
            deviceId = "dev-1",
            request = UploadInitRequest(
                fileName = "picked.jpg",
                fileSize = payload.size.toLong(),
                sha256 = sha,
                mimeType = "image/jpeg",
                takenAtMillis = 1_700_000_000_000L,
                modifiedAtMillis = 1_700_000_000_000L,
            ),
        )
        manager.appendChunk(init.uploadId, 0L, payload)
        val result = manager.completeUpload(init.uploadId, sha) as UploadCompleteResult.Success
        assertTrue(Files.isRegularFile(folderB.resolve(result.response.storedRelativePath)))
    }
}
