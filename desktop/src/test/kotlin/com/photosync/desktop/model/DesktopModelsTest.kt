package com.photosync.desktop.model

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopModelsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `media item record converts to shared RemoteMediaItem`() {
        val record = MediaItemRecord(
            id = "m-1",
            fileName = "IMG_001.jpg",
            relativePath = "2026/12/IMG_001.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 1024L,
            sha256 = "abc123",
            takenAtMillis = 1700000000000L,
            modifiedAtMillis = 1700000001000L,
            deviceId = "dev-1",
            storedFilePath = "C:/Photos/2026/12/IMG_001.jpg",
            createdAtMillis = 1700000002000L,
        )

        val remote = record.toRemoteMediaItem()
        assertEquals(record.id, remote.id)
        assertEquals(record.fileName, remote.fileName)
        assertEquals(record.relativePath, remote.relativePath)
        assertEquals(record.mimeType, remote.mimeType)
        assertEquals(record.sizeBytes, remote.sizeBytes)
        assertEquals(record.sha256, remote.sha256)
        assertEquals(record.takenAtMillis, remote.takenAtMillis)
        assertEquals(record.modifiedAtMillis, remote.modifiedAtMillis)
    }

    @Test
    fun `paired device store persists, authenticates, updates last seen, and removes devices`() {
        val storeFile = tempFolder.newFolder("devices").toPath().resolve("paired-devices.json")
        val store = PairedDeviceStore(storeFile)

        assertTrue(store.listAll().isEmpty())

        val device = PairedDevice(
            deviceId = "pixel-9",
            deviceName = "Pixel 9 Pro",
            deviceKey = "dk_secret_123",
            pairedAtMillis = 1000L,
        )
        store.upsert(device)

        val reloaded = PairedDeviceStore(storeFile)
        assertEquals(1, reloaded.listAll().size)
        assertNotNull(reloaded.findByDeviceKey("dk_secret_123"))
        assertNull(reloaded.findByDeviceKey("wrong-key"))

        reloaded.touchLastSeen("pixel-9", 2500L)
        assertEquals(2500L, reloaded.listAll().first().lastSeenMillis)

        assertTrue(reloaded.remove("pixel-9"))
        assertTrue(reloaded.listAll().isEmpty())
    }
}
