package com.photosync.android.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FaceClusterDao {

    @Query("SELECT * FROM face_clusters ORDER BY photoCount DESC, updatedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<FaceClusterEntity>>

    @Query("SELECT * FROM face_clusters")
    suspend fun getAll(): List<FaceClusterEntity>

    @Query("SELECT mediaStoreId FROM face_cluster_media WHERE clusterId = :clusterId")
    fun observeMediaIdsForCluster(clusterId: Long): Flow<List<Long>>

    @Query("SELECT * FROM face_cluster_media")
    fun observeAllCrossRefs(): Flow<List<FaceClusterMediaCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCluster(cluster: FaceClusterEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(ref: FaceClusterMediaCrossRef): Long

    @Query("SELECT COUNT(*) FROM face_cluster_media WHERE clusterId = :clusterId")
    suspend fun countMediaInCluster(clusterId: Long): Int

    @Query("UPDATE face_clusters SET photoCount = :photoCount, updatedAtMillis = :updatedAtMillis WHERE id = :clusterId")
    suspend fun updateCount(clusterId: Long, photoCount: Int, updatedAtMillis: Long)

    @Query("UPDATE face_clusters SET label = :label, updatedAtMillis = :updatedAtMillis WHERE id = :clusterId")
    suspend fun renameCluster(clusterId: Long, label: String, updatedAtMillis: Long)
}
