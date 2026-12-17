package com.photosync.android.network

import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.RemoteMediaItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PcRestoreIntegrationTest {

    @Test
    fun `lists remote backups and downloads verified bytes over pinned TLS`() = runTest {
        MockPhotoSyncServer(serverName = "Restore-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
                .pairWithQr(qr)
                .getOrThrow()

            val payload = ByteArray(128 * 1024) { i -> (i % 197).toByte() }
            val hash = Sha256Hasher.hashBytes(payload)
            val remote = RemoteMediaItem(
                id = "pc-backup-1",
                fileName = "IMG_RESTORE.jpg",
                relativePath = "Camera/IMG_RESTORE.jpg",
                mimeType = "image/jpeg",
                sizeBytes = payload.size.toLong(),
                sha256 = hash,
                takenAtMillis = 1_700_000_000_000L,
                modifiedAtMillis = 1_700_000_000_000L,
            )
            server.seedRemoteMedia(remote, payload)

            UploadClient().use { client ->
                val list = client.listRemoteMedia(creds)
                assertEquals(1, list.size)
                assertEquals("IMG_RESTORE.jpg", list.first().fileName)

                val downloaded = client.downloadRemoteFile(
                    creds = creds,
                    mediaId = remote.id,
                    expectedSha256 = remote.sha256,
                )
                assertArrayEquals(payload, downloaded)

                // Corrupted / unexpected SHA-256 must fail integrity check.
                val badCheck = runCatching {
                    client.downloadRemoteFile(
                        creds = creds,
                        mediaId = remote.id,
                        expectedSha256 = "0".repeat(64),
                    )
                }
                assertTrue(badCheck.isFailure)
            }
        }
    }
}
