package com.photosync.android.sync

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncRepository
import com.photosync.android.data.SyncStatus
import com.photosync.android.network.UploadClient
import com.photosync.android.security.PairedPcCredentials
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.UploadInitRequest
import kotlinx.coroutines.CancellationException
import java.io.EOFException
import java.io.InputStream

sealed class ResumableUploadOutcome {
    data class Synced(val remoteMediaId: String, val alreadyExisted: Boolean) : ResumableUploadOutcome()
    data class Failed(val errorMessage: String) : ResumableUploadOutcome()
}

/**
 * Executes resumable 4 MB chunked uploads backed by [SyncRepository] checkpoints.
 */
class ResumableUploader(
    private val syncRepository: SyncRepository,
    private val uploadClient: UploadClient,
    private val streamOpener: (contentUri: String) -> InputStream?,
) {
    suspend fun uploadItem(
        creds: PairedPcCredentials,
        entity: SyncMediaEntity,
        onChunkProgress: suspend (uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): ResumableUploadOutcome {
        return try {
            val sha256 = entity.sha256 ?: computeSha256(entity.contentUri)
            val request = UploadInitRequest(
                fileName = entity.displayName,
                albumName = entity.albumName,
                relativePath = entity.relativePath ?: "${entity.albumName}/${entity.displayName}",
                fileSize = entity.sizeBytes,
                sha256 = sha256,
                mimeType = entity.mimeType,
                takenAtMillis = entity.takenAtMillis,
                modifiedAtMillis = entity.modifiedAtMillis,
            )

            val init = uploadClient.initUpload(creds, request)
            if (init.alreadyExists) {
                syncRepository.markSynced(
                    mediaStoreId = entity.mediaStoreId,
                    sha256 = sha256,
                    remoteMediaId = init.uploadId,
                )
                onChunkProgress(entity.sizeBytes, entity.sizeBytes)
                return ResumableUploadOutcome.Synced(init.uploadId, alreadyExisted = true)
            }

            var offset = init.uploadedBytes.coerceIn(0L, entity.sizeBytes)
            syncRepository.updateUploadSession(
                mediaStoreId = entity.mediaStoreId,
                sha256 = sha256,
                uploadId = init.uploadId,
                uploadedBytes = offset,
                status = SyncStatus.UPLOADING,
            )
            onChunkProgress(offset, entity.sizeBytes)

            val chunkSize = init.chunkSizeBytes.coerceAtLeast(64 * 1024)
            val input = streamOpener(entity.contentUri)
                ?: throw IllegalStateException("Cannot open media stream for ${entity.displayName}")

            input.use { stream ->
                skipFully(stream, offset)
                val buffer = ByteArray(chunkSize)
                while (offset < entity.sizeBytes) {
                    val read = UploadClient.readFullChunk(stream, buffer)
                    if (read <= 0) break
                    val chunkResponse = uploadClient.uploadChunk(
                        creds = creds,
                        uploadId = init.uploadId,
                        offset = offset,
                        bytes = buffer,
                        length = read,
                    )
                    offset = chunkResponse.bytesReceived
                    syncRepository.updateUploadProgress(
                        mediaStoreId = entity.mediaStoreId,
                        uploadedBytes = offset,
                        status = SyncStatus.UPLOADING,
                    )
                    onChunkProgress(offset, entity.sizeBytes)
                }
            }

            val completed = uploadClient.completeUpload(creds, init.uploadId, sha256)
            syncRepository.markSynced(
                mediaStoreId = entity.mediaStoreId,
                sha256 = sha256,
                remoteMediaId = completed.mediaId,
            )
            ResumableUploadOutcome.Synced(completed.mediaId, alreadyExisted = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            val message = t.message ?: "Upload failed"
            syncRepository.markFailed(entity.mediaStoreId, message)
            ResumableUploadOutcome.Failed(message)
        }
    }

    private fun computeSha256(contentUri: String): String {
        val stream = streamOpener(contentUri)
            ?: throw IllegalStateException("Cannot open media stream for hashing")
        return stream.use { Sha256Hasher.hashStream(it) }
    }

    companion object {
        fun skipFully(input: InputStream, bytesToSkip: Long) {
            var remaining = bytesToSkip
            val discard = ByteArray(64 * 1024)
            while (remaining > 0L) {
                val skipped = input.skip(remaining)
                if (skipped > 0L) {
                    remaining -= skipped
                    continue
                }
                val read = input.read(discard, 0, minOf(remaining, discard.size.toLong()).toInt())
                if (read < 0) {
                    throw EOFException("Unexpected EOF while seeking to offset $bytesToSkip")
                }
                remaining -= read
            }
        }
    }
}
