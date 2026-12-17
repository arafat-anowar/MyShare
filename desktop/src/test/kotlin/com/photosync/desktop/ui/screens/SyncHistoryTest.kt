package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.SyncSessionStatus
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadCompleteResult
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.UploadInitRequest
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SyncHistoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `records completed and failed sync sessions with file count and total bytes`() = runTest {
        val root = tempFolder.newFolder("history").toPath()
        val backupRoot = root.resolve("backup")
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        var now = 10_000L
        val manager = UploadSessionManager(
            backupRootProvider = { backupRoot },
            mediaRepository = repo,
            thumbnailGenerator = ThumbnailGenerator(cacheDir = root.resolve("thumbs")),
            deviceNameResolver = { id -> if (id == "dev-1") "Pixel 9" else id },
            clockMillis = { now },
        )

        try {
            val payload = "History item bytes".toByteArray()
            val sha = Sha256Hasher.hashBytes(payload)

            val init1 = manager.initUpload(
                deviceId = "dev-1",
                request = UploadInitRequest(
                    fileName = "h1.jpg",
                    fileSize = payload.size.toLong(),
                    sha256 = sha,
                    mimeType = "image/jpeg",
                    takenAtMillis = 1_700_000_000_000L,
                    modifiedAtMillis = 1_700_000_000_000L,
                ),
            )
            manager.appendChunk(init1.uploadId, 0L, payload)
            now = 12_000L
            val ok = manager.completeUpload(init1.uploadId, sha)
            assertTrue(ok is UploadCompleteResult.Success)

            val sessionsAfterOk = repo.listSyncSessions()
            assertEquals(1, sessionsAfterOk.size)
            assertEquals("Pixel 9", sessionsAfterOk.first().deviceName)
            assertEquals(1, sessionsAfterOk.first().fileCount)
            assertEquals(payload.size.toLong(), sessionsAfterOk.first().totalBytes)
            assertEquals(SyncSessionStatus.COMPLETED, sessionsAfterOk.first().status)

            // Trigger a failed upload in a new burst (> 60s later)
            now = 100_000L
            val badPayload = "different".toByteArray()
            val init2 = manager.initUpload(
                deviceId = "dev-1",
                request = UploadInitRequest(
                    fileName = "h2.jpg",
                    fileSize = badPayload.size.toLong(),
                    sha256 = "f".repeat(64),
                    mimeType = "image/jpeg",
                    modifiedAtMillis = 2_000L,
                ),
            )
            manager.appendChunk(init2.uploadId, 0L, badPayload)
            val fail = manager.completeUpload(init2.uploadId, "f".repeat(64))
            assertTrue(fail is UploadCompleteResult.HashMismatch)

            val sessions = repo.listSyncSessions()
            assertEquals(2, sessions.size)
            assertEquals(SyncSessionStatus.FAILED, sessions.first().status)
            assertEquals("1 file", SyncHistoryFormatter.formatFileCount(1))
            assertEquals("2 files", SyncHistoryFormatter.formatFileCount(2))
            assertEquals("Completed", SyncHistoryFormatter.statusLabel(SyncSessionStatus.COMPLETED))
        } finally {
            repo.close()
        }
    }
}
