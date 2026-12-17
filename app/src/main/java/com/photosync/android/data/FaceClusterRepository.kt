package com.photosync.android.data

import com.photosync.android.smart.SmartMediaAnalyzer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Coordinates clustering detected face signatures into named People groups in Room.
 */
class FaceClusterRepository(
    private val faceClusterDao: FaceClusterDao,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    fun observeClusters(): Flow<List<FaceClusterEntity>> = faceClusterDao.observeAll()

    fun observeMediaIdsForCluster(clusterId: Long): Flow<List<Long>> =
        faceClusterDao.observeMediaIdsForCluster(clusterId)

    /**
     * Emits a lookup mapping `mediaStoreId -> list of assigned person labels` for semantic Search.
     */
    fun observeMediaLabelsMap(): Flow<Map<Long, List<String>>> =
        faceClusterDao.observeAllCrossRefs().map { refs ->
            val clustersById = faceClusterDao.getAll().associateBy { it.id }
            val result = HashMap<Long, MutableList<String>>()
            for (ref in refs) {
                val label = clustersById[ref.clusterId]?.label ?: continue
                result.getOrPut(ref.mediaStoreId) { mutableListOf() }.add(label)
            }
            result
        }

    suspend fun renameCluster(clusterId: Long, newLabel: String) {
        val cleaned = newLabel.trim().ifEmpty { return }
        faceClusterDao.renameCluster(clusterId, cleaned, clockMillis())
    }

    suspend fun assignDetectedFaces(
        mediaStoreId: Long,
        contentUri: String,
        faceSignatureHexes: List<String>,
        maxHammingDistance: Int = 12,
    ) {
        if (faceSignatureHexes.isEmpty()) return
        val existing = faceClusterDao.getAll().toMutableList()
        val now = clockMillis()

        for (sig in faceSignatureHexes) {
            val match = existing.minByOrNull { cluster ->
                SmartMediaAnalyzer.hammingDistanceHex(cluster.signatureHex, sig)
            }?.takeIf { cluster ->
                SmartMediaAnalyzer.hammingDistanceHex(cluster.signatureHex, sig) <= maxHammingDistance
            }

            val clusterId = if (match != null) {
                match.id
            } else {
                val nextIndex = existing.size + 1
                val created = FaceClusterEntity(
                    label = "Person $nextIndex",
                    coverMediaStoreId = mediaStoreId,
                    coverContentUri = contentUri,
                    signatureHex = sig,
                    photoCount = 1,
                    updatedAtMillis = now,
                )
                val insertedId = faceClusterDao.insertCluster(created)
                existing += created.copy(id = insertedId)
                insertedId
            }

            faceClusterDao.insertCrossRef(
                FaceClusterMediaCrossRef(
                    clusterId = clusterId,
                    mediaStoreId = mediaStoreId,
                ),
            )
            val totalCount = faceClusterDao.countMediaInCluster(clusterId)
            faceClusterDao.updateCount(clusterId, totalCount.coerceAtLeast(1), now)
        }
    }
}
