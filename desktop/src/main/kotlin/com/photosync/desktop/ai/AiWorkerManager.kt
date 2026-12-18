package com.photosync.desktop.ai

import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiJobStatusResponse
import com.photosync.shared.protocol.AiModelLicenseRegistry
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class AiWorkInput(
    val jobId: String,
    val operation: AiOperationType,
    val fileName: String,
    val imageBytes: ByteArray,
    val maskPngBytes: ByteArray?,
    val intensity: Float,
    val prompt: String?,
    val expandDirection: AiExpandDirection?,
    val stylePreset: String?,
)

data class AiProcessedOutput(
    val bytes: ByteArray,
    val mimeType: String = "image/png",
    val statusMessage: String = "Completed",
)

fun interface AiOperationExecutor {
    suspend fun execute(
        input: AiWorkInput,
        onProgress: (percent: Int, message: String) -> Unit,
    ): AiProcessedOutput
}

data class AiJobSnapshot(
    val jobId: String,
    val fileName: String,
    val operation: AiOperationType,
    val status: AiRemoteJobStatus,
    val progressPercent: Int,
    val statusMessage: String?,
    val errorMessage: String?,
    val createdAtMillis: Long,
    val resultSha256: String?,
    val resultSizeBytes: Long?,
    val resultPath: Path?,
    val resultMimeType: String?,
) {
    fun toStatusResponse(): AiJobStatusResponse = AiJobStatusResponse(
        jobId = jobId,
        operation = operation,
        status = status,
        progressPercent = progressPercent,
        statusMessage = statusMessage,
        errorMessage = errorMessage,
        resultSha256 = resultSha256,
        resultSizeBytes = resultSizeBytes,
    )
}

/**
 * Manages asynchronous local AI job queuing, license policy validation,
 * progress updates, cancellation, and disk result storage.
 */
class AiWorkerManager(
    private val workspaceDir: Path,
    private val executor: AiOperationExecutor = GenerativeAiExecutor(),
    private val capabilitiesProvider: () -> AiCapabilitiesResponse = { PcGpuCapabilitiesProbe.probe() },
    workerDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : AutoCloseable {

    private val scope = CoroutineScope(SupervisorJob() + workerDispatcher)
    private val queue = Channel<String>(Channel.UNLIMITED)
    private val jobs = ConcurrentHashMap<String, AiJobSnapshot>()
    private val inputs = ConcurrentHashMap<String, AiWorkInput>()
    private val runningExecutionJobs = ConcurrentHashMap<String, Job>()

    private val _jobSnapshots = MutableStateFlow<List<AiJobSnapshot>>(emptyList())
    val jobSnapshots: StateFlow<List<AiJobSnapshot>> = _jobSnapshots.asStateFlow()

    private val _acceptingJobs = MutableStateFlow(true)
    val acceptingJobs: StateFlow<Boolean> = _acceptingJobs.asStateFlow()

    val capabilities: AiCapabilitiesResponse
        get() = capabilitiesProvider()

    fun setAcceptingJobs(enabled: Boolean) {
        _acceptingJobs.value = enabled
    }

    fun clearFinishedJobs() {
        val terminalIds = jobs.values.filter { it.status.isTerminal }.map { it.jobId }
        if (terminalIds.isEmpty()) return
        terminalIds.forEach { id ->
            val snap = jobs.remove(id)
            snap?.resultPath?.let { path -> runCatching { Files.deleteIfExists(path) } }
        }
        publishSnapshots()
    }

    init {
        AiModelLicenseRegistry.BUILTIN_V4_COMPONENTS.forEach { entry ->
            AiModelLicenseRegistry.requirePermitted(entry)
        }
        AiModelLicenseRegistry.BUILTIN_V5_COMPONENTS.forEach { entry ->
            AiModelLicenseRegistry.requirePermitted(entry)
        }
        Files.createDirectories(workspaceDir)
        scope.launch {
            for (jobId in queue) {
                runQueuedJob(jobId)
            }
        }
    }

    fun submit(request: AiCreateJobRequest): Result<AiJobStatusResponse> {
        if (!_acceptingJobs.value) {
            return Result.failure(IllegalStateException("Local AI worker is currently paused in PC Settings."))
        }
        val caps = capabilities
        if (request.operation !in caps.supportedOperations) {
            return Result.failure(
                IllegalStateException(
                    caps.unavailableReason ?: "${request.operation.displayName} is not supported in this PC build.",
                ),
            )
        }
        val imageBytes = runCatching { Base64.getDecoder().decode(request.imageBase64) }.getOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid base64 image payload."))
        if (imageBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty image payload."))
        }
        val actualSha = Sha256Hasher.hashBytes(imageBytes)
        if (!actualSha.equals(request.imageSha256.trim(), ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Image SHA-256 checksum mismatch."))
        }
        val maskBytes = request.maskPngBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
            runCatching { Base64.getDecoder().decode(b64) }.getOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid base64 mask PNG payload."))
        }
        if (request.operation.requiresMask && maskBytes == null) {
            return Result.failure(IllegalArgumentException("${request.operation.displayName} requires a brush mask."))
        }
        val cleanPrompt = request.prompt?.trim()?.takeIf { it.isNotEmpty() }
        val cleanStyle = request.stylePreset?.trim()?.takeIf { it.isNotEmpty() }
        if (request.operation == AiOperationType.STYLE_TRANSFER) {
            if (cleanPrompt == null && cleanStyle == null) {
                return Result.failure(IllegalArgumentException("Style Transfer requires a style preset or prompt."))
            }
        } else if (request.operation.requiresPrompt && cleanPrompt == null) {
            return Result.failure(IllegalArgumentException("${request.operation.displayName} requires a prompt."))
        }

        val resolvedDirection = if (request.operation == AiOperationType.EXPAND_CANVAS) {
            request.expandDirection ?: AiExpandDirection.ALL
        } else {
            request.expandDirection
        }

        val jobId = UUID.randomUUID().toString()
        val input = AiWorkInput(
            jobId = jobId,
            operation = request.operation,
            fileName = request.fileName,
            imageBytes = imageBytes,
            maskPngBytes = maskBytes,
            intensity = request.intensity.coerceIn(0f, 1f),
            prompt = cleanPrompt ?: cleanStyle,
            expandDirection = resolvedDirection,
            stylePreset = cleanStyle,
        )
        val snapshot = AiJobSnapshot(
            jobId = jobId,
            fileName = request.fileName,
            operation = request.operation,
            status = AiRemoteJobStatus.QUEUED,
            progressPercent = 0,
            statusMessage = "Queued on PC",
            errorMessage = null,
            createdAtMillis = System.currentTimeMillis(),
            resultSha256 = null,
            resultSizeBytes = null,
            resultPath = null,
            resultMimeType = null,
        )
        inputs[jobId] = input
        jobs[jobId] = snapshot
        publishSnapshots()
        queue.trySend(jobId)
        return Result.success(snapshot.toStatusResponse())
    }

    fun getStatus(jobId: String): AiJobStatusResponse? = jobs[jobId]?.toStatusResponse()

    fun getSnapshot(jobId: String): AiJobSnapshot? = jobs[jobId]

    fun cancel(jobId: String): AiJobStatusResponse? {
        val current = jobs[jobId] ?: return null
        if (current.status.isTerminal) return current.toStatusResponse()
        runningExecutionJobs.remove(jobId)?.cancel()
        inputs.remove(jobId)
        val cancelled = current.copy(
            status = AiRemoteJobStatus.CANCELLED,
            statusMessage = "Cancelled",
        )
        jobs[jobId] = cancelled
        publishSnapshots()
        return cancelled.toStatusResponse()
    }

    fun readResult(jobId: String): Pair<ByteArray, AiJobSnapshot>? {
        val snap = jobs[jobId] ?: return null
        if (snap.status != AiRemoteJobStatus.COMPLETED) return null
        val path = snap.resultPath ?: return null
        if (!Files.isRegularFile(path)) return null
        return Files.readAllBytes(path) to snap
    }

    private suspend fun runQueuedJob(jobId: String) {
        val current = jobs[jobId] ?: return
        val input = inputs.remove(jobId)
        if (current.status == AiRemoteJobStatus.CANCELLED || input == null) {
            return
        }

        val processingSnap = current.copy(
            status = AiRemoteJobStatus.PROCESSING,
            progressPercent = 5,
            statusMessage = "Running ${input.operation.displayName}...",
        )
        jobs[jobId] = processingSnap
        publishSnapshots()

        val executionJob = scope.launch {
            try {
                val output = executor.execute(input) { pct, msg ->
                    val latest = jobs[jobId]
                    if (latest != null && latest.status == AiRemoteJobStatus.PROCESSING) {
                        jobs[jobId] = latest.copy(
                            progressPercent = pct.coerceIn(0, 99),
                            statusMessage = msg,
                        )
                        publishSnapshots()
                    }
                }
                val afterLatest = jobs[jobId]
                if (afterLatest == null || afterLatest.status == AiRemoteJobStatus.CANCELLED) {
                    return@launch
                }
                Files.createDirectories(workspaceDir)
                val ext = if (output.mimeType.contains("jpeg", ignoreCase = true)) "jpg" else "png"
                val outPath = workspaceDir.resolve("$jobId.$ext")
                Files.write(outPath, output.bytes)
                val resultSha = Sha256Hasher.hashBytes(output.bytes)
                jobs[jobId] = afterLatest.copy(
                    status = AiRemoteJobStatus.COMPLETED,
                    progressPercent = 100,
                    statusMessage = output.statusMessage,
                    resultSha256 = resultSha,
                    resultSizeBytes = output.bytes.size.toLong(),
                    resultPath = outPath,
                    resultMimeType = output.mimeType,
                )
                publishSnapshots()
            } catch (_: CancellationException) {
                val latest = jobs[jobId]
                if (latest != null && !latest.status.isTerminal) {
                    jobs[jobId] = latest.copy(
                        status = AiRemoteJobStatus.CANCELLED,
                        statusMessage = "Cancelled",
                    )
                    publishSnapshots()
                }
            } catch (t: Throwable) {
                val latest = jobs[jobId]
                if (latest != null && latest.status != AiRemoteJobStatus.CANCELLED) {
                    jobs[jobId] = latest.copy(
                        status = AiRemoteJobStatus.FAILED,
                        statusMessage = "Failed",
                        errorMessage = t.message ?: "AI processing error",
                    )
                    publishSnapshots()
                }
            } finally {
                runningExecutionJobs.remove(jobId)
            }
        }
        runningExecutionJobs[jobId] = executionJob
        executionJob.join()
    }

    private fun publishSnapshots() {
        _jobSnapshots.value = jobs.values.sortedByDescending { it.createdAtMillis }
    }

    override fun close() {
        queue.close()
        scope.cancel()
    }
}
