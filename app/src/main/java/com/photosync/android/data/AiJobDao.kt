package com.photosync.android.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface AiJobDao {

    @Query("SELECT * FROM ai_jobs ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAll(): Flow<List<AiJobEntity>>

    @Query("SELECT * FROM ai_jobs WHERE mediaStoreId = :mediaStoreId ORDER BY updatedAtMillis DESC, id DESC")
    fun observeForMedia(mediaStoreId: Long): Flow<List<AiJobEntity>>

    @Query("SELECT * FROM ai_jobs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AiJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AiJobEntity): Long

    @Query(
        """
        UPDATE ai_jobs
        SET remoteJobId = :remoteJobId,
            status = :status,
            progressPercent = :progressPercent,
            statusMessage = :statusMessage,
            errorMessage = :errorMessage,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :id
        """,
    )
    suspend fun updateProgress(
        id: Long,
        remoteJobId: String?,
        status: AiRemoteJobStatus,
        progressPercent: Int,
        statusMessage: String?,
        errorMessage: String?,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE ai_jobs
        SET status = :status,
            progressPercent = 100,
            statusMessage = :statusMessage,
            errorMessage = NULL,
            resultLocalPath = :resultLocalPath,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :id
        """,
    )
    suspend fun markCompleted(
        id: Long,
        status: AiRemoteJobStatus = AiRemoteJobStatus.COMPLETED,
        statusMessage: String?,
        resultLocalPath: String,
        updatedAtMillis: Long,
    )

    @Query("DELETE FROM ai_jobs WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished(): Int

    @Query("DELETE FROM ai_jobs WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}
