package com.photosync.android.network

import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.UploadInitRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class UploadClientTest {

    @Test
    fun `uploads multi-chunk 5MB file, verifies hash, and skips duplicate`() = runTest {
        MockPhotoSyncServer(serverName = "Upload-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val store = createTestCredentialStore()
            val pairing = PairingRepository(store, deviceNameProvider = { "TestPhone" })
            val creds = pairing.pairWithQr(qr).getOrThrow()

            // 5 MB payload forces >1 chunk (ProtocolConstants.CHUNK_SIZE_BYTES = 4 MB)
            val data = ByteArray(5 * 1024 * 1024 + 123) { i -> (i % 199).toByte() }
            val sha256 = Sha256Hasher.hashBytes(data)

            UploadClient().use { client ->
                val missingBefore = client.checkMissingHashes(creds, listOf(sha256, "f".repeat(64)))
                assertEquals(setOf(sha256, "f".repeat(64)), missingBefore)

                val progressUpdates = mutableListOf<Long>()
                val request = UploadInitRequest(
                    fileName = "IMG_5MB.jpg",
                    albumName = "Camera",
                    relativePath = "Camera/IMG_5MB.jpg",
                    fileSize = data.size.toLong(),
                    sha256 = sha256,
                    mimeType = "image/jpeg",
                    takenAtMillis = 1_700_000_000_000L,
                    modifiedAtMillis = 1_700_000_000_000L,
                )

                val completed = client.uploadStream(
                    creds = creds,
                    request = request,
                    streamProvider = { ByteArrayInputStream(data) },
                    onProgress = { uploaded, _ -> progressUpdates += uploaded },
                )
                assertEquals(sha256, completed.sha256)
                assertEquals("Camera/IMG_5MB.jpg", completed.storedRelativePath)
                assertEquals(2, progressUpdates.size)
                assertEquals(data.size.toLong(), progressUpdates.last())

                // Duplicate check now reports file present on PC
                val missingAfter = client.checkMissingHashes(creds, listOf(sha256))
                assertTrue(missingAfter.isEmpty())

                // Re-init detects alreadyExists and avoids re-uploading
                val initAgain = client.initUpload(creds, request)
                assertTrue(initAgain.alreadyExists)
            }
        }
    }
}
