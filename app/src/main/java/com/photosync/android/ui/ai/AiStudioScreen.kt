package com.photosync.android.ui.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photosync.android.ai.AiMaskStroke
import com.photosync.android.ai.OnDeviceAiProcessor
import com.photosync.android.data.AiJobEntity
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.editor.DrawPoint
import com.photosync.android.editor.EditorImageExporter
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val SkyPresetPrompts = listOf(
    "Golden Sunset" to "Golden hour warm sunset sky with soft clouds",
    "Clear Blue" to "Crisp bright clear summer blue sky",
    "Dramatic Clouds" to "Dramatic moody storm clouds at twilight",
    "Milky Way" to "Deep starry night sky with faint Milky Way",
    "Pink Dusk" to "Pastel pink and lavender dusk clouds",
)

private val StylePresetOptions = listOf(
    "Anime" to "Studio anime cel shaded artwork",
    "Oil Painting" to "Textured classic oil painting on canvas",
    "Watercolor" to "Soft luminous watercolor wash",
    "Cyberpunk" to "Neon cyberpunk night cinema lighting",
    "Film Noir" to "High contrast 1950s black and white film noir",
    "3D Clay" to "Playful matte 3D clay figurine render",
)

private val AddReplaceQuickPrompts = listOf(
    "Red umbrella",
    "Potted olive tree",
    "Warm string lights",
    "Minimalist wooden bench",
)

private val PromptEditQuickSuggestions = listOf(
    "Warm golden hour lighting",
    "35mm analog film grain",
    "Crisp snowy winter atmosphere",
    "Emerald green jacket",
)

/**
 * Full-screen V4 & V5 AI Studio workspace featuring:
 * - PC GPU capability verification (`/ai/capabilities`)
 * - Freehand mask brush + 9 V4 enhancement/erase operations
 * - V5 Generative Add, Replace, Expand Canvas, Sky Replacement, Style Transfer & Prompt Editing
 * - Live job progress, cancel/retry, Before/After comparison slider, and non-destructive Save Copy.
 */
private enum class AiExecutionMode(val label: String) {
    OnDevice("On Device"),
    PcStudio("PC Studio"),
}

private val OnDeviceOperations = listOf(
    AiOperationType.ENHANCE,
    AiOperationType.ERASE_OBJECT,
    AiOperationType.BLUR_BACKGROUND,
    AiOperationType.REMOVE_BACKGROUND,
    AiOperationType.DEBLUR,
    AiOperationType.RESTORE,
    AiOperationType.UPSCALE_2X,
    AiOperationType.STYLE_TRANSFER,
)

private val PcStudioOperations = listOf(
    AiOperationType.ERASE_OBJECT,
    AiOperationType.REMOVE_BACKGROUND,
    AiOperationType.COLORIZE,
    AiOperationType.UPSCALE_4X,
    AiOperationType.GENERATIVE_ADD,
    AiOperationType.GENERATIVE_REPLACE,
    AiOperationType.EXPAND_CANVAS,
    AiOperationType.SKY_REPLACE,
    AiOperationType.STYLE_TRANSFER,
    AiOperationType.PROMPT_EDIT,
)

@Composable
fun AiStudioScreen(
    item: SyncMediaEntity,
    jobs: List<AiJobEntity>,
    exporter: EditorImageExporter,
    isPaired: Boolean,
    isPcOnline: Boolean,
    pcName: String?,
    gpuCapabilities: AiCapabilitiesResponse?,
    isCheckingGpu: Boolean,
    onPairOrConnectClick: () -> Unit,
    onRefreshGpuClick: () -> Unit,
    onRunAiOperation: suspend (
        operation: AiOperationType,
        strokes: List<AiMaskStroke>,
        intensity: Float,
        prompt: String?,
        expandDirection: AiExpandDirection?,
        stylePreset: String?,
        preferOnDevice: Boolean,
    ) -> Result<Long>,
    onCancelJob: (Long) -> Unit,
    onRetryJob: (Long) -> Unit,
    onSaveResultCopy: suspend (Long) -> Result<Unit>,
    onBackClick: () -> Unit,
    onSavedSuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var beforeBitmap by remember(item.mediaStoreId) { mutableStateOf<Bitmap?>(null) }
    var isLoadingSource by remember(item.mediaStoreId) { mutableStateOf(true) }
    var sourceError by remember(item.mediaStoreId) { mutableStateOf<String?>(null) }

    var executionMode by remember(item.mediaStoreId) { mutableStateOf(AiExecutionMode.OnDevice) }
    var selectedOperation by remember(item.mediaStoreId) { mutableStateOf(AiOperationType.ENHANCE) }
    var maskStrokes by remember(item.mediaStoreId) { mutableStateOf<List<AiMaskStroke>>(emptyList()) }
    var draftMaskPoints by remember(item.mediaStoreId) { mutableStateOf<List<DrawPoint>>(emptyList()) }
    var brushRadiusFraction by remember { mutableFloatStateOf(0.042f) }
    var nextStrokeId by remember(item.mediaStoreId) { mutableLongStateOf(1L) }
    var intensity by remember { mutableFloatStateOf(0.75f) }

    var promptText by remember(item.mediaStoreId) { mutableStateOf("") }
    var selectedExpandDirection by remember(item.mediaStoreId) { mutableStateOf(AiExpandDirection.ALL) }
    var selectedStylePreset by remember(item.mediaStoreId) { mutableStateOf<String?>(null) }

    var compareModeJobId by remember(item.mediaStoreId) { mutableLongStateOf(-1L) }
    var compareSplitFraction by remember { mutableFloatStateOf(0.5f) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isSavingCopy by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf<String?>(null) }
    var isActionError by remember { mutableStateOf(false) }

    LaunchedEffect(isPaired, isPcOnline) {
        if (isPaired && isPcOnline && gpuCapabilities == null && !isCheckingGpu) {
            onRefreshGpuClick()
        }
    }

    LaunchedEffect(item.mediaStoreId, item.contentUri) {
        isLoadingSource = true
        sourceError = null
        exporter.loadPreviewBitmap(item.contentUri, maxDimPx = 1440)
            .onSuccess { bmp ->
                beforeBitmap = bmp
                isLoadingSource = false
            }
            .onFailure { err ->
                sourceError = err.message ?: "Unable to decode photo"
                isLoadingSource = false
            }
    }

    DisposableEffect(beforeBitmap) {
        val current = beforeBitmap
        onDispose {
            if (current != null && !current.isRecycled) current.recycle()
        }
    }

    val activeJob = remember(jobs) {
        jobs.firstOrNull { !it.status.isTerminal }
    }
    val latestJobForOp = remember(jobs, selectedOperation) {
        jobs.firstOrNull { it.operation == selectedOperation }
    }
    val selectedCompletedJob = remember(jobs, compareModeJobId, selectedOperation) {
        if (compareModeJobId > 0L) {
            jobs.firstOrNull { it.id == compareModeJobId && it.status == AiRemoteJobStatus.COMPLETED }
        } else {
            jobs.firstOrNull { it.operation == selectedOperation && it.status == AiRemoteJobStatus.COMPLETED }
        }
    }

    val latestCompletedId = latestJobForOp?.takeIf { it.status == AiRemoteJobStatus.COMPLETED }?.id ?: -1L
    LaunchedEffect(latestCompletedId) {
        if (latestCompletedId > 0L) {
            compareModeJobId = latestCompletedId
        }
    }

    var afterBitmap by remember(selectedCompletedJob?.id, selectedCompletedJob?.resultLocalPath) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(selectedCompletedJob?.id, selectedCompletedJob?.resultLocalPath) {
        val path = selectedCompletedJob?.resultLocalPath
        if (path.isNullOrBlank()) {
            afterBitmap = null
        } else {
            afterBitmap = withContext(Dispatchers.IO) {
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }
        }
    }
    DisposableEffect(afterBitmap) {
        val current = afterBitmap
        onDispose {
            if (current != null && !current.isRecycled) current.recycle()
        }
    }

    val isShowingComparison = selectedCompletedJob != null && afterBitmap != null
    val isOnDeviceMode = executionMode == AiExecutionMode.OnDevice
    val gpuBlockedReason = remember(selectedOperation, gpuCapabilities, isOnDeviceMode) {
        if (isOnDeviceMode || !selectedOperation.isGenerativeV5 || gpuCapabilities == null) {
            null
        } else if (!gpuCapabilities.gpuAvailable || selectedOperation !in gpuCapabilities.supportedOperations) {
            gpuCapabilities.unavailableReason ?: "${selectedOperation.displayName} requires a compatible PC GPU."
        } else {
            null
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        containerColor = Color(0xFF090B0F),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AiStudioTopBar(
                isOnDeviceMode = isOnDeviceMode,
                isPaired = isPaired,
                isPcOnline = isPcOnline,
                pcName = pcName,
                gpuCapabilities = gpuCapabilities,
                isCheckingGpu = isCheckingGpu,
                canUndoMask = !isShowingComparison && maskStrokes.isNotEmpty(),
                isShowingComparison = isShowingComparison,
                onBackClick = onBackClick,
                onPcChipClick = onPairOrConnectClick,
                onRefreshGpuClick = onRefreshGpuClick,
                onUndoMaskClick = {
                    if (maskStrokes.isNotEmpty()) {
                        maskStrokes = maskStrokes.dropLast(1)
                    }
                },
                onClearMaskClick = {
                    maskStrokes = emptyList()
                    draftMaskPoints = emptyList()
                },
                onExitCompareClick = {
                    compareModeJobId = -1L
                },
            )
        },
        bottomBar = {
            AiStudioBottomDock(
                executionMode = executionMode,
                selectedOperation = selectedOperation,
                brushRadiusFraction = brushRadiusFraction,
                intensity = intensity,
                promptText = promptText,
                selectedExpandDirection = selectedExpandDirection,
                selectedStylePreset = selectedStylePreset,
                hasMask = maskStrokes.isNotEmpty(),
                isPaired = isPaired,
                isPcOnline = isPcOnline,
                gpuBlockedReason = gpuBlockedReason,
                activeJob = activeJob,
                latestJobForOp = latestJobForOp,
                completedJob = selectedCompletedJob,
                isShowingComparison = isShowingComparison,
                isSubmitting = isSubmitting,
                isSavingCopy = isSavingCopy,
                onSelectMode = { nextMode ->
                    executionMode = nextMode
                    compareModeJobId = -1L
                    actionMessage = null
                    selectedOperation = if (nextMode == AiExecutionMode.OnDevice) {
                        if (OnDeviceAiProcessor.isSupportedOnDevice(selectedOperation)) {
                            selectedOperation
                        } else {
                            AiOperationType.ENHANCE
                        }
                    } else {
                        if (selectedOperation in PcStudioOperations) {
                            selectedOperation
                        } else {
                            AiOperationType.ERASE_OBJECT
                        }
                    }
                },
                onSelectOperation = { op ->
                    selectedOperation = op
                    compareModeJobId = -1L
                    actionMessage = null
                    if (op == AiOperationType.SKY_REPLACE && promptText.isBlank()) {
                        promptText = SkyPresetPrompts.first().second
                    } else if (op == AiOperationType.STYLE_TRANSFER && promptText.isBlank()) {
                        val firstStyle = StylePresetOptions.first()
                        selectedStylePreset = firstStyle.first
                        promptText = firstStyle.second
                    } else if (op != AiOperationType.SKY_REPLACE && op != AiOperationType.STYLE_TRANSFER) {
                        selectedStylePreset = null
                    }
                },
                onBrushSizeChange = { brushRadiusFraction = it },
                onIntensityChange = { intensity = it },
                onPromptChange = { promptText = it },
                onSelectExpandDirection = { selectedExpandDirection = it },
                onSelectStylePreset = { presetName, promptValue ->
                    selectedStylePreset = presetName
                    promptText = promptValue
                },
                onClearMask = {
                    maskStrokes = emptyList()
                    draftMaskPoints = emptyList()
                },
                onRunClick = {
                    if (selectedOperation.requiresMask && maskStrokes.isEmpty()) {
                        isActionError = true
                        actionMessage = "Paint over the area for ${selectedOperation.displayName} first."
                        return@AiStudioBottomDock
                    }
                    if (!isOnDeviceMode) {
                        if (!isPaired || !isPcOnline) {
                            onPairOrConnectClick()
                            return@AiStudioBottomDock
                        }
                        if (gpuBlockedReason != null) {
                            isActionError = true
                            actionMessage = gpuBlockedReason
                            return@AiStudioBottomDock
                        }
                        if (selectedOperation.requiresPrompt && promptText.trim().isEmpty()) {
                            isActionError = true
                            actionMessage = "Enter a text prompt for ${selectedOperation.displayName}."
                            return@AiStudioBottomDock
                        }
                    }
                    val resolvedStyle = if (selectedOperation == AiOperationType.STYLE_TRANSFER) {
                        selectedStylePreset ?: StylePresetOptions.first().first
                    } else {
                        selectedStylePreset
                    }
                    isSubmitting = true
                    actionMessage = null
                    isActionError = false
                    scope.launch {
                        onRunAiOperation(
                            selectedOperation,
                            maskStrokes,
                            intensity,
                            promptText.trim().takeIf { it.isNotEmpty() },
                            if (selectedOperation == AiOperationType.EXPAND_CANVAS) selectedExpandDirection else null,
                            resolvedStyle,
                            isOnDeviceMode,
                        )
                            .onFailure { err ->
                                isActionError = true
                                actionMessage = err.message ?: "Failed to process AI edit"
                            }
                        isSubmitting = false
                    }
                },
                onPairOrConnectClick = onPairOrConnectClick,
                onCancelActiveJob = { jobId -> onCancelJob(jobId) },
                onRetryJob = { jobId ->
                    actionMessage = null
                    isActionError = false
                    onRetryJob(jobId)
                },
                onSaveCopyClick = { jobId ->
                    if (isSavingCopy) return@AiStudioBottomDock
                    isSavingCopy = true
                    actionMessage = null
                    scope.launch {
                        onSaveResultCopy(jobId)
                            .onSuccess {
                                isSavingCopy = false
                                onSavedSuccess()
                            }
                            .onFailure { err ->
                                isSavingCopy = false
                                isActionError = true
                                actionMessage = err.message ?: "Failed to save AI copy"
                            }
                    }
                },
                onEditNewClick = {
                    compareModeJobId = -1L
                    maskStrokes = emptyList()
                    actionMessage = null
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (activeJob != null) {
                Surface(
                    color = Color(0xFF1D2433),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${activeJob.operation.displayName}: ${activeJob.statusMessage ?: activeJob.status.name} (${activeJob.progressPercent}%)",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = { onCancelJob(activeJob.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("Cancel", color = Color(0xFFFFB4AB))
                            }
                        }
                        LinearProgressIndicator(
                            progress = { (activeJob.progressPercent / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    }
                }
            } else if (gpuBlockedReason != null) {
                Surface(
                    color = Color(0xFF3E2914),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = gpuBlockedReason,
                            color = Color(0xFFFFD8A8),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onRefreshGpuClick) {
                            Text("Re-check", color = Color.White)
                        }
                    }
                }
            } else if (actionMessage != null) {
                Surface(
                    color = if (isActionError) Color(0xFF8C1D18) else Color(0xFF1C3B2B),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = actionMessage.orEmpty(),
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    isLoadingSource -> CircularProgressIndicator(color = Color.White)
                    sourceError != null -> Text(
                        text = sourceError ?: "Unable to load photo",
                        color = Color(0xFFFFB4AB),
                        textAlign = TextAlign.Center,
                    )
                    beforeBitmap != null && isShowingComparison && afterBitmap != null -> {
                        BeforeAfterCompareCanvas(
                            beforeBitmap = beforeBitmap!!,
                            afterBitmap = afterBitmap!!,
                            splitFraction = compareSplitFraction,
                            onSplitChange = { compareSplitFraction = it },
                        )
                    }
                    beforeBitmap != null -> {
                        AiMaskPaintCanvas(
                            bitmap = beforeBitmap!!,
                            strokes = maskStrokes,
                            draftPoints = draftMaskPoints,
                            brushRadiusFraction = brushRadiusFraction,
                            paintingEnabled = selectedOperation.supportsMask,
                            expandPreviewDirection = if (selectedOperation == AiOperationType.EXPAND_CANVAS) {
                                selectedExpandDirection
                            } else {
                                null
                            },
                            onDraftPointsChanging = { draftMaskPoints = it },
                            onStrokeCompleted = { points ->
                                if (points.isNotEmpty()) {
                                    maskStrokes = maskStrokes + AiMaskStroke(
                                        id = nextStrokeId++,
                                        points = points,
                                        brushRadiusFraction = brushRadiusFraction,
                                    )
                                }
                                draftMaskPoints = emptyList()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiStudioTopBar(
    isOnDeviceMode: Boolean,
    isPaired: Boolean,
    isPcOnline: Boolean,
    pcName: String?,
    gpuCapabilities: AiCapabilitiesResponse?,
    isCheckingGpu: Boolean,
    canUndoMask: Boolean,
    isShowingComparison: Boolean,
    onBackClick: () -> Unit,
    onPcChipClick: () -> Unit,
    onRefreshGpuClick: () -> Unit,
    onUndoMaskClick: () -> Unit,
    onClearMaskClick: () -> Unit,
    onExitCompareClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onBackClick,
            shape = CircleShape,
            color = Color(0xFF1A1F2B),
            modifier = Modifier.size(42.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "AI Studio",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isOnDeviceMode) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF173628),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = Color(0xFF66DF9B),
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "On-Device Ready",
                                color = Color(0xFFD5F7E3),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                } else {
                    Surface(
                        onClick = onPcChipClick,
                        shape = RoundedCornerShape(999.dp),
                        color = if (isPaired && isPcOnline) Color(0xFF173628) else Color(0xFF342419),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (isPaired && isPcOnline) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                contentDescription = null,
                                tint = if (isPaired && isPcOnline) Color(0xFF66DF9B) else Color(0xFFFFB74D),
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = when {
                                    !isPaired -> "Pair PC"
                                    isPcOnline -> pcName ?: "PC Ready"
                                    else -> "PC Offline"
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (isPaired && isPcOnline) {
                        Surface(
                            onClick = onRefreshGpuClick,
                            shape = RoundedCornerShape(999.dp),
                            color = if (gpuCapabilities?.gpuAvailable == true) Color(0xFF1C2F46) else Color(0xFF232936),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Memory,
                                    contentDescription = null,
                                    tint = if (gpuCapabilities?.gpuAvailable == true) Color(0xFF7EC8FF) else Color(0xFFCBD2E1),
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = when {
                                        isCheckingGpu -> "Checking GPU"
                                        gpuCapabilities?.gpuAvailable == true -> gpuCapabilities.gpuName.take(16)
                                        else -> "CPU"
                                    },
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isShowingComparison) {
            Surface(
                onClick = onExitCompareClick,
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF1E2432),
            ) {
                Text(
                    text = "Done",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        } else if (canUndoMask) {
            IconButton(
                onClick = onUndoMaskClick,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo mask",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(
                onClick = onClearMaskClick,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Clear mask",
                    tint = Color(0xFFFFB4AB),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AiMaskPaintCanvas(
    bitmap: Bitmap,
    strokes: List<AiMaskStroke>,
    draftPoints: List<DrawPoint>,
    brushRadiusFraction: Float,
    paintingEnabled: Boolean,
    expandPreviewDirection: AiExpandDirection?,
    onDraftPointsChanging: (List<DrawPoint>) -> Unit,
    onStrokeCompleted: (List<DrawPoint>) -> Unit,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val insetFactor = if (expandPreviewDirection != null) 0.78f else 1f
        val availW = maxW * insetFactor
        val availH = maxH * insetFactor
        val imageAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val containerAspect = availW / availH
        val fitWidthPx: Float
        val fitHeightPx: Float
        if (imageAspect > containerAspect) {
            fitWidthPx = availW
            fitHeightPx = availW / imageAspect
        } else {
            fitHeightPx = availH
            fitWidthPx = availH * imageAspect
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            if (expandPreviewDirection != null) {
                val padPx = with(density) { 26.dp.toPx() }
                val leftExtra = when (expandPreviewDirection) {
                    AiExpandDirection.ALL, AiExpandDirection.WIDE_16_9, AiExpandDirection.LEFT -> padPx
                    else -> 0f
                }
                val rightExtra = when (expandPreviewDirection) {
                    AiExpandDirection.ALL, AiExpandDirection.WIDE_16_9, AiExpandDirection.RIGHT -> padPx
                    else -> 0f
                }
                val topExtra = when (expandPreviewDirection) {
                    AiExpandDirection.ALL, AiExpandDirection.TALL_9_16, AiExpandDirection.TOP -> padPx
                    else -> 0f
                }
                val bottomExtra = when (expandPreviewDirection) {
                    AiExpandDirection.ALL, AiExpandDirection.TALL_9_16, AiExpandDirection.BOTTOM -> padPx
                    else -> 0f
                }
                Canvas(
                    modifier = Modifier.size(
                        width = with(density) { (fitWidthPx + leftExtra + rightExtra).toDp() },
                        height = with(density) { (fitHeightPx + topExtra + bottomExtra).toDp() },
                    ),
                ) {
                    drawRect(
                        color = Color(0x223B82F6),
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height),
                    )
                    drawRect(
                        color = Color(0xFF7EC8FF),
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        ),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(
                        width = with(density) { fitWidthPx.toDp() },
                        height = with(density) { fitHeightPx.toDp() },
                    )
                    .then(
                        if (paintingEnabled) {
                            Modifier.pointerInput(fitWidthPx, fitHeightPx) {
                                var collected = emptyList<DrawPoint>()
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        val pt = DrawPoint(
                                            x = (startOffset.x / fitWidthPx).coerceIn(0f, 1f),
                                            y = (startOffset.y / fitHeightPx).coerceIn(0f, 1f),
                                        )
                                        collected = listOf(pt)
                                        onDraftPointsChanging(collected)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val pt = DrawPoint(
                                            x = (change.position.x / fitWidthPx).coerceIn(0f, 1f),
                                            y = (change.position.y / fitHeightPx).coerceIn(0f, 1f),
                                        )
                                        val last = collected.lastOrNull()
                                        if (last == null || hypot(pt.x - last.x, pt.y - last.y) >= 0.006f) {
                                            collected = collected + pt
                                            onDraftPointsChanging(collected)
                                        }
                                    },
                                    onDragEnd = {
                                        onStrokeCompleted(collected)
                                        collected = emptyList()
                                    },
                                    onDragCancel = {
                                        collected = emptyList()
                                        onDraftPointsChanging(emptyList())
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawImage(
                        image = imageBitmap,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    )

                    val minDim = min(size.width, size.height)
                    val maskColor = Color(0x88FF3B6B)

                    for (stroke in strokes) {
                        drawMaskStroke(
                            points = stroke.points,
                            radiusPx = max(4f, stroke.brushRadiusFraction * minDim),
                            color = maskColor,
                            w = size.width,
                            h = size.height,
                        )
                    }

                    if (draftPoints.isNotEmpty()) {
                        drawMaskStroke(
                            points = draftPoints,
                            radiusPx = max(4f, brushRadiusFraction * minDim),
                            color = maskColor,
                            w = size.width,
                            h = size.height,
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMaskStroke(
    points: List<DrawPoint>,
    radiusPx: Float,
    color: Color,
    w: Float,
    h: Float,
) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        val pt = points.first()
        drawCircle(
            color = color,
            radius = radiusPx,
            center = Offset(pt.x * w, pt.y * h),
        )
        return
    }
    val path = Path().apply {
        val first = points.first()
        moveTo(first.x * w, first.y * h)
        for (i in 1 until points.size) {
            val pt = points[i]
            lineTo(pt.x * w, pt.y * h)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = radiusPx * 2f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

@Composable
private fun BeforeAfterCompareCanvas(
    beforeBitmap: Bitmap,
    afterBitmap: Bitmap,
    splitFraction: Float,
    onSplitChange: (Float) -> Unit,
) {
    val beforeImg = remember(beforeBitmap) { beforeBitmap.asImageBitmap() }
    val afterImg = remember(afterBitmap) { afterBitmap.asImageBitmap() }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val aspect = afterBitmap.width.toFloat() / afterBitmap.height.toFloat().coerceAtLeast(1f)
        val containerAspect = maxW / maxH
        val fitWidthPx: Float
        val fitHeightPx: Float
        if (aspect > containerAspect) {
            fitWidthPx = maxW
            fitHeightPx = maxW / aspect
        } else {
            fitHeightPx = maxH
            fitWidthPx = maxH * aspect
        }
        val clampedSplit = splitFraction.coerceIn(0.05f, 0.95f)

        Box(
            modifier = Modifier
                .size(
                    width = with(density) { fitWidthPx.toDp() },
                    height = with(density) { fitHeightPx.toDp() },
                )
                .pointerInput(fitWidthPx) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        onSplitChange((change.position.x / fitWidthPx).coerceIn(0.05f, 0.95f))
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                drawImage(
                    image = afterImg,
                    dstSize = dstSize,
                )
                val splitX = size.width * clampedSplit
                clipRect(right = splitX) {
                    drawImage(
                        image = beforeImg,
                        dstSize = dstSize,
                    )
                }
                drawLine(
                    color = Color.White,
                    start = Offset(splitX, 0f),
                    end = Offset(splitX, size.height),
                    strokeWidth = 2.dp.toPx(),
                )
            }

            Surface(
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (fitWidthPx * clampedSplit - with(density) { 18.dp.toPx() }).roundToInt(),
                            y = (fitHeightPx * 0.5f - with(density) { 18.dp.toPx() }).roundToInt(),
                        )
                    }
                    .size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                        contentDescription = "Before and after slider",
                        tint = Color(0xFF14171F),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = "Before",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                Text(
                    text = "After AI",
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AiStudioBottomDock(
    executionMode: AiExecutionMode,
    selectedOperation: AiOperationType,
    brushRadiusFraction: Float,
    intensity: Float,
    promptText: String,
    selectedExpandDirection: AiExpandDirection,
    selectedStylePreset: String?,
    hasMask: Boolean,
    isPaired: Boolean,
    isPcOnline: Boolean,
    gpuBlockedReason: String?,
    activeJob: AiJobEntity?,
    latestJobForOp: AiJobEntity?,
    completedJob: AiJobEntity?,
    isShowingComparison: Boolean,
    isSubmitting: Boolean,
    isSavingCopy: Boolean,
    onSelectMode: (AiExecutionMode) -> Unit,
    onSelectOperation: (AiOperationType) -> Unit,
    onBrushSizeChange: (Float) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onPromptChange: (String) -> Unit,
    onSelectExpandDirection: (AiExpandDirection) -> Unit,
    onSelectStylePreset: (String, String) -> Unit,
    onClearMask: () -> Unit,
    onRunClick: () -> Unit,
    onPairOrConnectClick: () -> Unit,
    onCancelActiveJob: (Long) -> Unit,
    onRetryJob: (Long) -> Unit,
    onSaveCopyClick: (Long) -> Unit,
    onEditNewClick: () -> Unit,
) {
    val isOnDevice = executionMode == AiExecutionMode.OnDevice
    val pcNeedsConnection = !isOnDevice && (!isPaired || !isPcOnline) && activeJob == null && !isShowingComparison

    Surface(
        color = Color(0xFF12161F),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
            )

            // Sleek On-Device / PC Studio mode switcher
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF1B202C),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(40.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                ) {
                    AiExecutionMode.entries.forEach { mode ->
                        val selected = mode == executionMode
                        Surface(
                            onClick = { onSelectMode(mode) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) Color(0xFF283247) else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize(),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (mode == AiExecutionMode.OnDevice) {
                                        Icons.Rounded.PhoneAndroid
                                    } else {
                                        Icons.Rounded.Computer
                                    },
                                    contentDescription = null,
                                    tint = if (selected) Color.White else Color(0xFF8B94A7),
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    color = if (selected) Color.White else Color(0xFF8B94A7),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            if (latestJobForOp?.status == AiRemoteJobStatus.FAILED && activeJob == null && !pcNeedsConnection) {
                Surface(
                    color = Color(0xFF3A1D20),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = latestJobForOp.errorMessage ?: "${latestJobForOp.operation.displayName} failed",
                            color = Color(0xFFFFDAD6),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = { onRetryJob(latestJobForOp.id) }) {
                            Text("Retry", color = Color.White)
                        }
                    }
                }
            }

            if (pcNeedsConnection) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1A202D),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (!isPaired) {
                                "Connect your PC for Erase, Remove BG, Colorize & Generative Edits"
                            } else {
                                "Your PC is offline. Connect on the same Wi-Fi to run desktop AI."
                            },
                            color = Color(0xFFD5DCE8),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onPairOrConnectClick,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                        ) {
                            Text(
                                text = if (!isPaired) "Pair PC" else "Reconnect PC",
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                return@Column
            }

            if (!isShowingComparison) {
                if (selectedOperation.supportsMask) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = when {
                                selectedOperation == AiOperationType.BLUR_BACKGROUND && !hasMask -> "Auto focus (or brush subject)"
                                selectedOperation == AiOperationType.REMOVE_BACKGROUND && !hasMask -> "Auto cutout (or brush subject)"
                                selectedOperation == AiOperationType.GENERATIVE_ADD && !hasMask -> "Brush where to add"
                                selectedOperation == AiOperationType.GENERATIVE_REPLACE && !hasMask -> "Brush object to replace"
                                selectedOperation.requiresMask && !hasMask -> "Brush over area"
                                else -> "Brush mask active"
                            },
                            color = Color(0xFFAEB7C8),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        listOf(
                            6.dp to 0.022f,
                            10.dp to 0.042f,
                            14.dp to 0.075f,
                        ).forEach { (dotSize, radius) ->
                            val selected = abs(brushRadiusFraction - radius) < 0.005f
                            Surface(
                                onClick = { onBrushSizeChange(radius) },
                                shape = CircleShape,
                                color = if (selected) Color(0xFF3E2634) else Color(0xFF1E2432),
                                border = if (selected) BorderStroke(1.5.dp, Color(0xFFFF5C8A)) else null,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(dotSize)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF5C8A)),
                                    )
                                }
                            }
                        }
                        if (hasMask) {
                            Surface(
                                onClick = onClearMask,
                                shape = CircleShape,
                                color = Color(0xFF2B2226),
                                modifier = Modifier.size(32.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear mask",
                                        tint = Color(0xFFFFB4AB),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isOnDevice && selectedOperation == AiOperationType.EXPAND_CANVAS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AiExpandDirection.entries.forEach { dir ->
                            val selected = dir == selectedExpandDirection
                            Surface(
                                onClick = { onSelectExpandDirection(dir) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF1E2432),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = dir.label,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isOnDevice && selectedOperation == AiOperationType.SKY_REPLACE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkyPresetPrompts.forEach { (title, presetPrompt) ->
                            val selected = promptText == presetPrompt
                            Surface(
                                onClick = { onPromptChange(presetPrompt) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF1E2432),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = title,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedOperation == AiOperationType.STYLE_TRANSFER) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StylePresetOptions.forEach { (styleName, stylePrompt) ->
                            val selected = selectedStylePreset == styleName
                            Surface(
                                onClick = { onSelectStylePreset(styleName, stylePrompt) },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF1E2432),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                ) {
                                    Text(
                                        text = styleName,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isOnDevice && (selectedOperation.requiresPrompt || selectedOperation == AiOperationType.EXPAND_CANVAS)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedTextField(
                            value = promptText,
                            onValueChange = onPromptChange,
                            shape = RoundedCornerShape(16.dp),
                            placeholder = {
                                Text(
                                    text = when (selectedOperation) {
                                        AiOperationType.GENERATIVE_ADD -> "What should appear inside mask?"
                                        AiOperationType.GENERATIVE_REPLACE -> "Replace painted area with..."
                                        AiOperationType.EXPAND_CANVAS -> "Optional edge extension hint..."
                                        AiOperationType.SKY_REPLACE -> "Describe the new sky..."
                                        AiOperationType.STYLE_TRANSFER -> "Style description..."
                                        else -> "Describe your edit..."
                                    },
                                    color = Color(0xFF8B94A7),
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = Color(0xFF2D3446),
                                focusedContainerColor = Color(0xFF1B202C),
                                unfocusedContainerColor = Color(0xFF1B202C),
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        val quickList = when (selectedOperation) {
                            AiOperationType.GENERATIVE_ADD, AiOperationType.GENERATIVE_REPLACE -> AddReplaceQuickPrompts
                            AiOperationType.PROMPT_EDIT -> PromptEditQuickSuggestions
                            else -> emptyList()
                        }
                        if (quickList.isNotEmpty()) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                quickList.forEach { sample ->
                                    SuggestionChip(
                                        onClick = { onPromptChange(sample) },
                                        label = { Text(sample, maxLines = 1) },
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = Color(0xFF1E2432),
                                            labelColor = Color(0xFFD5DBE7),
                                        ),
                                        border = null,
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedOperation.supportsIntensity) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Strength",
                            color = Color(0xFFAEB7C8),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Slider(
                            value = intensity,
                            onValueChange = onIntensityChange,
                            valueRange = 0.1f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color(0xFF2D3446),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF1E2432),
                            modifier = Modifier.width(46.dp),
                        ) {
                            Text(
                                text = "${(intensity * 100f).roundToInt()}%",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            val visibleOperations = if (isOnDevice) OnDeviceOperations else PcStudioOperations
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visibleOperations.forEach { op ->
                    val isSelected = op == selectedOperation
                    val icon = when (op) {
                        AiOperationType.BLUR_BACKGROUND -> Icons.Rounded.BlurOn
                        AiOperationType.DEBLUR -> Icons.Rounded.Tune
                        AiOperationType.RESTORE -> Icons.Rounded.Refresh
                        AiOperationType.UPSCALE_2X,
                        AiOperationType.UPSCALE_4X,
                        AiOperationType.EXPAND_CANVAS -> Icons.Rounded.AspectRatio
                        AiOperationType.SKY_REPLACE -> Icons.Rounded.WbSunny
                        AiOperationType.STYLE_TRANSFER -> Icons.Rounded.Palette
                        AiOperationType.ERASE_OBJECT,
                        AiOperationType.GENERATIVE_ADD,
                        AiOperationType.GENERATIVE_REPLACE -> Icons.Rounded.Brush
                        else -> Icons.Rounded.AutoAwesome
                    }
                    Surface(
                        onClick = { onSelectOperation(op) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF1E2432),
                        modifier = Modifier.height(54.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = op.displayName,
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = op.displayName,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isShowingComparison && completedJob != null) {
                    OutlinedButton(
                        onClick = onEditNewClick,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, Color(0xFF424B5E)),
                        modifier = Modifier.height(46.dp),
                    ) {
                        Text("New edit", color = Color.White)
                    }
                    Button(
                        onClick = { onSaveCopyClick(completedJob.id) },
                        enabled = !isSavingCopy,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                    ) {
                        if (isSavingCopy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Saving...")
                        } else {
                            Text("Save Copy", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else if (activeJob != null) {
                    OutlinedButton(
                        onClick = { onCancelActiveJob(activeJob.id) },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, Color(0xFFFF8A80)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Text("Cancel ${activeJob.operation.displayName}", color = Color(0xFFFFB4AB))
                    }
                } else {
                    Button(
                        onClick = onRunClick,
                        enabled = !isSubmitting && gpuBlockedReason == null,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isOnDevice) "Applying..." else "Sending...")
                        } else if (gpuBlockedReason != null) {
                            Text("PC GPU required for ${selectedOperation.displayName}")
                        } else {
                            Icon(
                                imageVector = if (isOnDevice) Icons.Rounded.Bolt else Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isOnDevice) {
                                    "Apply ${selectedOperation.displayName}"
                                } else {
                                    "Generate ${selectedOperation.displayName}"
                                },
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
