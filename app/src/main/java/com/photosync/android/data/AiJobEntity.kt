package com.photosync.android.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus

/**
 * Room-persisted AI processing job submitted to or queued for the paired PC.
 */
@Entity(
    tableName = "ai_jobs",
    indices = [
        Index(value = ["mediaStoreId"]),
        Index(value = ["status"]),
    ],
)
data class AiJobEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val operation: AiOperationType,
    val remoteJobId: String? = null,
    val status: AiRemoteJobStatus = AiRemoteJobStatus.QUEUED,
    val progressPercent: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val maskStrokesCount: Int = 0,
    val intensity: Float = 0.75f,
    val prompt: String? = null,
    val expandDirection: String? = null,
    val stylePreset: String? = null,
    val resultLocalPath: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)
