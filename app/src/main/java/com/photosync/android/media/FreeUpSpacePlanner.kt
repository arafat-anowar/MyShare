package com.photosync.android.media

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.network.UploadClient
import com.photosync.android.security.PairedPcCredentials
import java.util.Locale

/**
 * Selects only local media items verified as safely backed up on the paired PC
 * so deleting local copies never risks losing unbacked-up originals.
 */
object FreeUpSpacePlanner {
    private const val CHECK_BATCH_SIZE = 500

    /**
     * Pure filter returning items whose local copy can safely be deleted:
     * non-trashed, marked [SyncStatus.SYNCED], carrying a non-blank SHA-256 hash,
     * and absent from [missingHashesFromServer].
     */
    fun findEligibleItems(
        items: List<SyncMediaEntity>,
        missingHashesFromServer: Set<String>,
    ): List<SyncMediaEntity> {
        val missingNormalized = missingHashesFromServer
            .asSequence()
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .toSet()

        return items.filter { item ->
            val hash = item.sha256?.trim().orEmpty()
            item.syncStatus == SyncStatus.SYNCED &&
                item.trashedAtMillis == null &&
                hash.isNotEmpty() &&
                hash.lowercase(Locale.ROOT) !in missingNormalized
        }
    }

    /**
     * Queries the paired PC via `/files/check` in chunks and returns only
     * items confirmed present on the PC right now.
     */
    suspend fun verifyEligibleWithPc(
        items: List<SyncMediaEntity>,
        uploadClient: UploadClient,
        creds: PairedPcCredentials,
        chunkSize: Int = CHECK_BATCH_SIZE,
    ): List<SyncMediaEntity> {
        val localCandidates = items.filter { item ->
            item.syncStatus == SyncStatus.SYNCED &&
                item.trashedAtMillis == null &&
                !item.sha256.isNullOrBlank()
        }
        if (localCandidates.isEmpty()) return emptyList()

        val distinctHashes = localCandidates
            .mapNotNull { it.sha256?.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val missingFromPc = LinkedHashSet<String>()
        distinctHashes.chunked(chunkSize.coerceAtLeast(1)).forEach { batch ->
            missingFromPc.addAll(uploadClient.checkMissingHashes(creds, batch))
        }
        return findEligibleItems(localCandidates, missingFromPc)
    }

    fun totalBytes(items: List<SyncMediaEntity>): Long =
        items.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        if (safe < 1024L) return "$safe B"
        val kb = safe / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}
