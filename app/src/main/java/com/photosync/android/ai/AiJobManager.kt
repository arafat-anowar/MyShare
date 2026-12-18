package com.photosync.android.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.photosync.android.data.AiJobDao
import com.photosync.android.data.AiJobEntity
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.editor.EditorImageExporter
import com.photosync.android.security.PairedPcCredentials
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates local Room persistence, GPU capability checks, PC submission, polling, caching,
 * cancellation, and non-destructive MediaStore copy exports for V4 & V5 AI Studio jobs.
 */
class AiJobManager(
    private val context: Context,
    private val aiJobDao: AiJobDao,
    private val aiStudioClient: AiStudioClient,
    private val editorImageExporter: EditorImageExporter,
    private val coroutineScope: CoroutineScope,
    private val pollIntervalMillis: Long = 400L,
) {
    private val activeRunners = ConcurrentHashMap<Long, Job>()
    private val cachedMasks = ConcurrentHashMap<Long, List<AiMaskStroke>>()

    private val resultsDir: File by lazy {
        File(context.cacheDir, "ai_results").apply { mkdirs() }
    }

    fun observeAllJobs(): Flow<List<AiJobEntity>> = aiJobDao.observeAll()

    fun observeJobsForMedia(mediaStoreId: Long): Flow<List<AiJobEntity>> =
        aiJobDao.observeForMedia(mediaStoreId)

    suspend fun fetchPcCapabilities(
        credentials: PairedPcCredentials?,
    ): Result<AiCapabilitiesResponse> = withContext(Dispatchers.IO) {
        if (credentials == null) {
            return@withContext Result.failure(IllegalStateException("Pair with a PC first to check GPU capabilities."))
        }
        runCatching { aiStudioClient.getCapabilities(credentials) }
    }

    suspend fun submitJob(
        item: SyncMediaEntity,
        operation: AiOperationType,
        maskStrokes: List<AiMaskStroke>,
        intensity: Float,
        credentials: PairedPcCredentials?,
        prompt: String? = null,
        expandDirection: AiExpandDirection? = null,
        stylePreset: String? = null,
        knownCapabilities: AiCapabilitiesResponse? = null,
        preferOnDevice: Boolean = false,
    ): Result<Long> = withContext(Dispatchers.IO) {
        val runOnDevice = preferOnDevice && OnDeviceAiProcessor.isSupportedOnDevice(operation)
        if (operation.requiresMask && maskStrokes.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Paint over the area for ${operation.displayName} first."),
            )
        }
        val cleanPrompt = prompt?.trim()?.takeIf { it.isNotEmpty() }
        if (!runOnDevice && operation.requiresPrompt && cleanPrompt == null) {
            return@withContext Result.failure(
                IllegalArgumentException("Enter a prompt describing what to change for ${operation.displayName}."),
            )
        }
        if (!runOnDevice && operation.isGenerativeV5 && knownCapabilities != null &&
            (!knownCapabilities.gpuAvailable || operation !in knownCapabilities.supportedOperations)
        ) {
            return@withContext Result.failure(
                IllegalStateException(
                    knownCapabilities.unavailableReason ?: "Compatible PC GPU is required for ${operation.displayName}.",
                ),
            )
        }

        val now = System.currentTimeMillis()
        val entity = AiJobEntity(
            mediaStoreId = item.mediaStoreId,
            contentUri = item.contentUri,
            displayName = item.displayName,
            operation = operation,
            status = AiRemoteJobStatus.QUEUED,
            progressPercent = 0,
            statusMessage = when {
                runOnDevice -> "Processing on device..."
                credentials == null -> "Waiting for PC connection"
                else -> "Queued for ${credentials.serverName}"
            },
            maskStrokesCount = maskStrokes.size,
            intensity = intensity.coerceIn(0f, 1f),
            prompt = cleanPrompt,
            expandDirection = expandDirection?.name,
            stylePreset = stylePreset?.trim()?.takeIf { it.isNotEmpty() },
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        val localId = aiJobDao.insert(entity)
        if (maskStrokes.isNotEmpty()) {
            cachedMasks[localId] = maskStrokes
        }

        if (runOnDevice) {
            launchOnDeviceRunner(
                localId = localId,
                item = item,
                operation = operation,
                maskStrokes = maskStrokes,
                intensity = intensity.coerceIn(0f, 1f),
                stylePreset = entity.stylePreset ?: cleanPrompt,
            )
            return@withContext Result.success(localId)
        }

        if (credentials == null) {
            aiJobDao.updateProgress(
                id = localId,
                remoteJobId = null,
                status = AiRemoteJobStatus.FAILED,
                progressPercent = 0,
                statusMessage = null,
                errorMessage = "Pair and connect to your PC to run ${operation.displayName}.",
                updatedAtMillis = System.currentTimeMillis(),
            )
            return@withContext Result.success(localId)
        }

        launchJobRunner(localId = localId, item = item, maskStrokes = maskStrokes, creds = credentials)
        Result.success(localId)
    }

    private fun launchOnDeviceRunner(
        localId: Long,
        item: SyncMediaEntity,
        operation: AiOperationType,
        maskStrokes: List<AiMaskStroke>,
        intensity: Float,
        stylePreset: String? = null,
    ) {
        activeRunners.remove(localId)?.cancel()
        val runner = coroutineScope.launch(Dispatchers.Default) {
            try {
                aiJobDao.updateProgress(
                    id = localId,
                    remoteJobId = null,
                    status = AiRemoteJobStatus.PROCESSING,
                    progressPercent = 30,
                    statusMessage = "Running ${operation.displayName} on device...",
                    errorMessage = null,
                    updatedAtMillis = System.currentTimeMillis(),
                )
                val source = editorImageExporter.loadPreviewBitmap(
                    contentUri = item.contentUri,
                    maxDimPx = 1920,
                ).getOrThrow()
                val processed = try {
                    OnDeviceAiProcessor.processBitmap(
                        source = source,
                        operation = operation,
                        strokes = maskStrokes,
                        intensity = intensity,
                        stylePreset = stylePreset,
                    )
                } finally {
                    if (!source.isRecycled) source.recycle()
                }
                val outFile = withContext(Dispatchers.IO) {
                    val file = File(resultsDir, "ai_job_${localId}.jpg")
                    file.outputStream().use { out ->
                        processed.compress(Bitmap.CompressFormat.JPEG, 94, out)
                    }
                    if (!processed.isRecycled) processed.recycle()
                    file
                }
                aiJobDao.markCompleted(
                    id = localId,
                    statusMessage = "Ready on device — drag slider to compare",
                    resultLocalPath = outFile.absolutePath,
                    updatedAtMillis = System.currentTimeMillis(),
                )
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                aiJobDao.updateProgress(
                    id = localId,
                    remoteJobId = null,
                    status = AiRemoteJobStatus.FAILED,
                    progressPercent = 0,
                    statusMessage = null,
                    errorMessage = t.message ?: "On-device ${operation.displayName} failed",
                    updatedAtMillis = System.currentTimeMillis(),
                )
            } finally {
                activeRunners.remove(localId)
            }
        }
        activeRunners[localId] = runner
    }

    suspend fun retryJob(
        localJobId: Long,
        item: SyncMediaEntity,
        credentials: PairedPcCredentials?,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val job = aiJobDao.getById(localJobId)
            ?: return@withContext Result.failure(IllegalArgumentException("AI job not found"))
        val masks = cachedMasks[localJobId].orEmpty()
        if (credentials == null && OnDeviceAiProcessor.isSupportedOnDevice(job.operation)) {
            aiJobDao.updateProgress(
                id = localJobId,
                remoteJobId = null,
                status = AiRemoteJobStatus.QUEUED,
                progressPercent = 0,
                statusMessage = "Retrying on device...",
                errorMessage = null,
                updatedAtMillis = System.currentTimeMillis(),
            )
            launchOnDeviceRunner(
                localId = localJobId,
                item = item,
                operation = job.operation,
                maskStrokes = masks,
                intensity = job.intensity,
                stylePreset = job.stylePreset ?: job.prompt,
            )
            return@withContext Result.success(Unit)
        }
        if (credentials == null) {
            aiJobDao.updateProgress(
                id = localJobId,
                remoteJobId = null,
                status = AiRemoteJobStatus.FAILED,
                progressPercent = 0,
                statusMessage = null,
                errorMessage = "Pair and connect to your PC to retry.",
                updatedAtMillis = System.currentTimeMillis(),
            )
            return@withContext Result.failure(IllegalStateException("PC offline or unpaired"))
        }
        aiJobDao.updateProgress(
            id = localJobId,
            remoteJobId = null,
            status = AiRemoteJobStatus.QUEUED,
            progressPercent = 0,
            statusMessage = "Retrying on ${credentials.serverName}...",
            errorMessage = null,
            updatedAtMillis = System.currentTimeMillis(),
        )
        launchJobRunner(localId = localJobId, item = item, maskStrokes = masks, creds = credentials)
        Result.success(Unit)
    }

    suspend fun cancelJob(
        localJobId: Long,
        credentials: PairedPcCredentials?,
    ) = withContext(Dispatchers.IO) {
        activeRunners.remove(localJobId)?.cancel()
        val job = aiJobDao.getById(localJobId) ?: return@withContext
        val remoteId = job.remoteJobId
        if (credentials != null && !remoteId.isNullOrBlank()) {
            runCatching { aiStudioClient.cancelJob(credentials, remoteId) }
        }
        aiJobDao.updateProgress(
            id = localJobId,
            remoteJobId = remoteId,
            status = AiRemoteJobStatus.CANCELLED,
            progressPercent = job.progressPercent,
            statusMessage = "Cancelled",
            errorMessage = null,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    suspend fun clearFinishedJobs() = withContext(Dispatchers.IO) {
        aiJobDao.clearFinished()
    }

    suspend fun saveResultCopy(
        localJobId: Long,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val job = aiJobDao.getById(localJobId)
            ?: return@withContext Result.failure(IllegalArgumentException("AI job not found"))
        val path = job.resultLocalPath
            ?: return@withContext Result.failure(IllegalStateException("AI result is not ready yet"))
        val file = File(path)
        if (!file.exists()) {
            return@withContext Result.failure(IllegalStateException("Cached AI result file missing"))
        }
        val bytes = file.readBytes()
        editorImageExporter.saveJpegBytesAsCopy(
            originalDisplayName = job.displayName,
            imageBytes = bytes,
            prefixTag = job.operation.name.lowercase(),
        )
    }

    private fun launchJobRunner(
        localId: Long,
        item: SyncMediaEntity,
        maskStrokes: List<AiMaskStroke>,
        creds: PairedPcCredentials,
    ) {
        activeRunners.remove(localId)?.cancel()
        val runner = coroutineScope.launch(Dispatchers.IO) {
            try {
                val jobEntity = aiJobDao.getById(localId) ?: return@launch
                aiJobDao.updateProgress(
                    id = localId,
                    remoteJobId = null,
                    status = AiRemoteJobStatus.PROCESSING,
                    progressPercent = 10,
                    statusMessage = "Preparing image & mask...",
                    errorMessage = null,
                    updatedAtMillis = System.currentTimeMillis(),
                )

                val previewBitmap = editorImageExporter.loadPreviewBitmap(
                    contentUri = item.contentUri,
                    maxDimPx = 2048,
                ).getOrThrow()

                val payload = try {
                    AiMaskEncoder.preparePayload(
                        sourceBitmap = previewBitmap,
                        strokes = maskStrokes,
                        maxDimPx = 2048,
                    )
                } finally {
                    if (!previewBitmap.isRecycled) previewBitmap.recycle()
                }

                val parsedDirection = jobEntity.expandDirection?.let { raw ->
                    runCatching { AiExpandDirection.valueOf(raw) }.getOrNull()
                }

                val request = AiCreateJobRequest(
                    operation = jobEntity.operation,
                    fileName = item.displayName,
                    imageBase64 = payload.imageBase64,
                    imageSha256 = payload.imageSha256,
                    maskPngBase64 = payload.maskPngBase64,
                    intensity = jobEntity.intensity,
                    prompt = jobEntity.prompt,
                    expandDirection = parsedDirection,
                    stylePreset = jobEntity.stylePreset,
                )

                var remoteStatus = aiStudioClient.submitJob(creds, request)
                aiJobDao.updateProgress(
                    id = localId,
                    remoteJobId = remoteStatus.jobId,
                    status = remoteStatus.status,
                    progressPercent = remoteStatus.progressPercent,
                    statusMessage = remoteStatus.statusMessage ?: "Queued on ${creds.serverName}",
                    errorMessage = remoteStatus.errorMessage,
                    updatedAtMillis = System.currentTimeMillis(),
                )

                while (!remoteStatus.status.isTerminal) {
                    delay(pollIntervalMillis)
                    remoteStatus = aiStudioClient.getJobStatus(creds, remoteStatus.jobId)
                    aiJobDao.updateProgress(
                        id = localId,
                        remoteJobId = remoteStatus.jobId,
                        status = remoteStatus.status,
                        progressPercent = remoteStatus.progressPercent,
                        statusMessage = remoteStatus.statusMessage,
                        errorMessage = remoteStatus.errorMessage,
                        updatedAtMillis = System.currentTimeMillis(),
                    )
                }

                when (remoteStatus.status) {
                    AiRemoteJobStatus.COMPLETED -> {
                        val resultBytes = aiStudioClient.downloadResult(
                            creds = creds,
                            jobId = remoteStatus.jobId,
                            expectedSha256 = remoteStatus.resultSha256,
                        )
                        val outFile = File(resultsDir, "ai_job_${localId}.jpg")
                        outFile.writeBytes(resultBytes)
                        cachedMasks.remove(localId)
                        aiJobDao.markCompleted(
                            id = localId,
                            statusMessage = remoteStatus.statusMessage ?: "Ready to preview & save",
                            resultLocalPath = outFile.absolutePath,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    }
                    AiRemoteJobStatus.CANCELLED -> {
                        aiJobDao.updateProgress(
                            id = localId,
                            remoteJobId = remoteStatus.jobId,
                            status = AiRemoteJobStatus.CANCELLED,
                            progressPercent = remoteStatus.progressPercent,
                            statusMessage = "Cancelled",
                            errorMessage = null,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    }
                    AiRemoteJobStatus.FAILED -> {
                        aiJobDao.updateProgress(
                            id = localId,
                            remoteJobId = remoteStatus.jobId,
                            status = AiRemoteJobStatus.FAILED,
                            progressPercent = remoteStatus.progressPercent,
                            statusMessage = null,
                            errorMessage = remoteStatus.errorMessage ?: "PC AI job failed",
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    }
                    else -> Unit
                }
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                aiJobDao.updateProgress(
                    id = localId,
                    remoteJobId = aiJobDao.getById(localId)?.remoteJobId,
                    status = AiRemoteJobStatus.FAILED,
                    progressPercent = 0,
                    statusMessage = null,
                    errorMessage = t.message ?: "PC AI request failed",
                    updatedAtMillis = System.currentTimeMillis(),
                )
            } finally {
                activeRunners.remove(localId)
            }
        }
        activeRunners[localId] = runner
    }
}
