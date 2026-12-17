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
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import com.photosync.android.ai.AiMaskStroke
import com.photosync.android.data.AiJobEntity
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.editor.DrawPoint
import com.photosync.android.editor.EditorImageExporter
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-screen V4 AI Studio workspace featuring freehand mask painting,
 * PC-executed AI enhancement/erase tools, live job queue progress, and split before/after comparison.
 */
@Composable
fun AiStudioScreen(
    item: SyncMediaEntity,
    jobs: List<AiJobEntity>,
    exporter: EditorImageExporter,
    isPaired: Boolean,
    isPcOnline: Boolean,
    pcName: String?,
    onPairOrConnectClick: () -> Unit,
    onRunAiOperation: suspend (AiOperationType, List<AiMaskStroke>, Float) -> Result<Long>,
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

    var selectedOperation by remember(item.mediaStoreId) { mutableStateOf(AiOperationType.ENHANCE) }
    var maskStrokes by remember(item.mediaStoreId) { mutableStateOf<List<AiMaskStroke>>(emptyList()) }
    var draftMaskPoints by remember(item.mediaStoreId) { mutableStateOf<List<DrawPoint>>(emptyList()) }
    var brushRadiusFraction by remember { mutableFloatStateOf(0.042f) }
    var nextStrokeId by remember(item.mediaStoreId) { mutableLongStateOf(1L) }
    var intensity by remember { mutableFloatStateOf(0.75f) }

    var compareModeJobId by remember(item.mediaStoreId) { mutableLongStateOf(-1L) }
    var compareSplitFraction by remember { mutableFloatStateOf(0.5f) }
    var isSubmitting by remember { mutableStateOf(false) }
    var isSavingCopy by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf<String?>(null) }
    var isActionError by remember { mutableStateOf(false) }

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

    // Automatically switch into Before/After compare when an operation finishes cleanly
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF0E1015),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AiStudioTopBar(
                isPaired = isPaired,
                isPcOnline = isPcOnline,
                pcName = pcName,
                canUndoMask = !isShowingComparison && maskStrokes.isNotEmpty(),
                isShowingComparison = isShowingComparison,
                onBackClick = onBackClick,
                onPcChipClick = onPairOrConnectClick,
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
                selectedOperation = selectedOperation,
                brushRadiusFraction = brushRadiusFraction,
                intensity = intensity,
                hasMask = maskStrokes.isNotEmpty(),
                isPaired = isPaired,
                isPcOnline = isPcOnline,
                activeJob = activeJob,
                latestJobForOp = latestJobForOp,
                completedJob = selectedCompletedJob,
                isShowingComparison = isShowingComparison,
                isSubmitting = isSubmitting,
                isSavingCopy = isSavingCopy,
                onSelectOperation = { op ->
                    selectedOperation = op
                    compareModeJobId = -1L
                    actionMessage = null
                },
                onBrushSizeChange = { brushRadiusFraction = it },
                onIntensityChange = { intensity = it },
                onClearMask = {
                    maskStrokes = emptyList()
                    draftMaskPoints = emptyList()
                },
                onRunOnPcClick = {
                    if (!isPaired || !isPcOnline) {
                        onPairOrConnectClick()
                        return@AiStudioBottomDock
                    }
                    if (selectedOperation.requiresMask && maskStrokes.isEmpty()) {
                        isActionError = true
                        actionMessage = "Paint over the object on the photo before running ${selectedOperation.displayName}."
                        return@AiStudioBottomDock
                    }
                    isSubmitting = true
                    actionMessage = null
                    isActionError = false
                    scope.launch {
                        onRunAiOperation(selectedOperation, maskStrokes, intensity)
                            .onFailure { err ->
                                isActionError = true
                                actionMessage = err.message ?: "Failed to queue AI job"
                            }
                        isSubmitting = false
                    }
                },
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
    isPaired: Boolean,
    isPcOnline: Boolean,
    pcName: String?,
    canUndoMask: Boolean,
    isShowingComparison: Boolean,
    onBackClick: () -> Unit,
    onPcChipClick: () -> Unit,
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
        IconButton(
            onClick = onBackClick,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "AI Studio",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Surface(
                onClick = onPcChipClick,
                shape = RoundedCornerShape(999.dp),
                color = if (isPaired && isPcOnline) Color(0xFF193C2B) else Color(0xFF3A281A),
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
                            !isPaired -> "Pair PC to run AI"
                            isPcOnline -> "PC: ${pcName ?: "Connected"}"
                            else -> "PC Offline · Retry"
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (isShowingComparison) {
            TextButton(onClick = onExitCompareClick) {
                Text("Mask view", color = Color.White)
            }
        } else if (canUndoMask) {
            IconButton(
                onClick = onUndoMaskClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo mask stroke",
                    tint = Color.White,
                )
            }
            IconButton(
                onClick = onClearMaskClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Clear mask",
                    tint = Color(0xFFFFB4AB),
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
        val imageAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val containerAspect = maxW / maxH
        val fitWidthPx: Float
        val fitHeightPx: Float
        if (imageAspect > containerAspect) {
            fitWidthPx = maxW
            fitHeightPx = maxW / imageAspect
        } else {
            fitHeightPx = maxH
            fitWidthPx = maxH * imageAspect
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
                        imageVector = Icons.Rounded.CompareArrows,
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
    selectedOperation: AiOperationType,
    brushRadiusFraction: Float,
    intensity: Float,
    hasMask: Boolean,
    isPaired: Boolean,
    isPcOnline: Boolean,
    activeJob: AiJobEntity?,
    latestJobForOp: AiJobEntity?,
    completedJob: AiJobEntity?,
    isShowingComparison: Boolean,
    isSubmitting: Boolean,
    isSavingCopy: Boolean,
    onSelectOperation: (AiOperationType) -> Unit,
    onBrushSizeChange: (Float) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onClearMask: () -> Unit,
    onRunOnPcClick: () -> Unit,
    onCancelActiveJob: (Long) -> Unit,
    onRetryJob: (Long) -> Unit,
    onSaveCopyClick: (Long) -> Unit,
    onEditNewClick: () -> Unit,
) {
    Surface(
        color = Color(0xFF171B24),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (latestJobForOp?.status == AiRemoteJobStatus.FAILED && activeJob == null) {
                Surface(
                    color = Color(0xFF3E1F20),
                    shape = RoundedCornerShape(12.dp),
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
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retry")
                        }
                    }
                }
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
                        Icon(
                            imageVector = Icons.Rounded.Brush,
                            contentDescription = null,
                            tint = Color(0xFFFF7AA2),
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (selectedOperation.requiresMask && !hasMask) {
                                "Paint over area to erase"
                            } else if (hasMask) {
                                "Mask ready"
                            } else {
                                "Optional mask brush"
                            },
                            color = Color(0xFFD5DCE8),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f),
                        )
                        listOf("S" to 0.022f, "M" to 0.042f, "L" to 0.075f).forEach { (label, radius) ->
                            val selected = kotlin.math.abs(brushRadiusFraction - radius) < 0.005f
                            FilterChip(
                                selected = selected,
                                onClick = { onBrushSizeChange(radius) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFFFF3B6B),
                                    selectedLabelColor = Color.White,
                                    containerColor = Color(0xFF232936),
                                    labelColor = Color.White,
                                ),
                                border = null,
                            )
                        }
                        if (hasMask) {
                            IconButton(
                                onClick = onClearMask,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear mask",
                                    tint = Color(0xFFFFB4AB),
                                    modifier = Modifier.size(18.dp),
                                )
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
                    ) {
                        Text(
                            text = "Strength",
                            color = Color(0xFFCBD2E1),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(64.dp),
                        )
                        Slider(
                            value = intensity,
                            onValueChange = onIntensityChange,
                            valueRange = 0.1f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = Color(0xFF32394A),
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${(intensity * 100f).roundToInt()}%",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(40.dp),
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiOperationType.entries.forEach { op ->
                    val isSelected = op == selectedOperation
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectOperation(op) },
                        leadingIcon = {
                            Icon(
                                imageVector = when {
                                    op.requiresMask -> Icons.Rounded.Brush
                                    op == AiOperationType.BLUR_BACKGROUND -> Icons.Rounded.BlurOn
                                    else -> Icons.Rounded.AutoAwesome
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(op.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = Color(0xFF232936),
                            labelColor = Color(0xFFD7DCE6),
                            iconColor = Color(0xFFD7DCE6),
                        ),
                        border = null,
                    )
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
                        border = BorderStroke(1.dp, Color(0xFF4C556A)),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Run another", color = Color.White)
                    }
                    Button(
                        onClick = { onSaveCopyClick(completedJob.id) },
                        enabled = !isSavingCopy,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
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
                            .height(48.dp),
                    ) {
                        Text("Cancel ${activeJob.operation.displayName}", color = Color(0xFFFFB4AB))
                    }
                } else {
                    Button(
                        onClick = onRunOnPcClick,
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPaired && isPcOnline) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color(0xFF3E4759)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sending to PC...")
                        } else if (!isPaired || !isPcOnline) {
                            Text(if (!isPaired) "Pair PC to run AI" else "Reconnect PC to run AI")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Run ${selectedOperation.displayName} on PC", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}
