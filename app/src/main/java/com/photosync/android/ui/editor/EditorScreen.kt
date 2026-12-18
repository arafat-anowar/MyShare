package com.photosync.android.ui.editor

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.editor.AspectRatioPreset
import com.photosync.android.editor.CropCorner
import com.photosync.android.editor.CropRect
import com.photosync.android.editor.DrawPoint
import com.photosync.android.editor.EditorAdjustments
import com.photosync.android.editor.EditorColorMatrix
import com.photosync.android.editor.EditorFilter
import com.photosync.android.editor.EditorHistory
import com.photosync.android.editor.EditorImageExporter
import com.photosync.android.editor.EditorToolTab
import com.photosync.android.editor.EditorTransformMath
import com.photosync.android.editor.MarkupStroke
import com.photosync.android.editor.PhotoEditState
import com.photosync.android.editor.StickerOverlayItem
import com.photosync.android.editor.TextOverlayItem
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class MarkupMode(val label: String) {
    Draw("Draw"),
    Text("Text"),
    Sticker("Sticker"),
}

private val EditorPaletteColors: List<Long> = listOf(
    0xFFFFFFFFL,
    0xFF14171FL,
    0xFFFF4D4FL,
    0xFFFFB020L,
    0xFF28C76FL,
    0xFF3399FFL,
    0xFF9E66FFL,
)

private val QuickEmojiStickers: List<String> = listOf(
    "❤️",
    "🔥",
    "✨",
    "😂",
    "🎉",
    "⭐",
    "👍",
    "🌿",
    "📍",
    "😎",
)

@Composable
fun EditorScreen(
    item: SyncMediaEntity,
    exporter: EditorImageExporter,
    onSaveCopy: suspend (SyncMediaEntity, PhotoEditState) -> Result<Unit>,
    onBackClick: () -> Unit,
    onSavedSuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()

    var baseBitmap by remember(item.mediaStoreId) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(item.mediaStoreId) { mutableStateOf<String?>(null) }
    var isLoading by remember(item.mediaStoreId) { mutableStateOf(true) }

    val history = remember(item.mediaStoreId) { EditorHistory() }
    var committedState by remember(item.mediaStoreId) { mutableStateOf(history.current) }
    var historyRevision by remember(item.mediaStoreId) { mutableIntStateOf(0) }
    var selectedTab by remember(item.mediaStoreId) { mutableStateOf(EditorToolTab.Crop) }
    var markupMode by remember(item.mediaStoreId) { mutableStateOf(MarkupMode.Draw) }

    var draftAdjustments by remember(item.mediaStoreId) { mutableStateOf<EditorAdjustments?>(null) }
    var draftCrop by remember(item.mediaStoreId) { mutableStateOf<CropRect?>(null) }
    var draftStrokePoints by remember(item.mediaStoreId) { mutableStateOf<List<DrawPoint>>(emptyList()) }
    var draftTexts by remember(item.mediaStoreId) { mutableStateOf<List<TextOverlayItem>?>(null) }
    var draftStickers by remember(item.mediaStoreId) { mutableStateOf<List<StickerOverlayItem>?>(null) }

    var activeBrushColorArgb by remember { mutableLongStateOf(0xFFFF4D4FL) }
    var activeBrushWidthFraction by remember { mutableFloatStateOf(0.012f) }
    var nextOverlayId by remember(item.mediaStoreId) { mutableLongStateOf(1L) }

    var showAddTextDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var selectedOverlayTag by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(item.mediaStoreId, item.contentUri) {
        isLoading = true
        loadError = null
        exporter.loadPreviewBitmap(item.contentUri)
            .onSuccess { bmp ->
                baseBitmap = bmp
                isLoading = false
            }
            .onFailure { err ->
                loadError = err.message ?: "Unable to decode photo"
                isLoading = false
            }
    }

    DisposableEffect(baseBitmap) {
        val current = baseBitmap
        onDispose {
            if (current != null && !current.isRecycled) {
                current.recycle()
            }
        }
    }

    val effectiveState = committedState.copy(
        adjustments = draftAdjustments ?: committedState.adjustments,
        cropRect = draftCrop ?: committedState.cropRect,
        texts = draftTexts ?: committedState.texts,
        stickers = draftStickers ?: committedState.stickers,
    )

    val transformedBitmap = remember(
        baseBitmap,
        effectiveState.rotationDegrees,
        effectiveState.flipHorizontal,
        effectiveState.flipVertical,
    ) {
        val source = baseBitmap ?: return@remember null
        if (source.isRecycled) return@remember null
        val normalizedRotation = ((effectiveState.rotationDegrees % 360) + 360) % 360
        if (normalizedRotation == 0 && !effectiveState.flipHorizontal && !effectiveState.flipVertical) {
            source
        } else {
            val matrix = Matrix().apply {
                if (normalizedRotation != 0) postRotate(normalizedRotation.toFloat())
                if (effectiveState.flipHorizontal || effectiveState.flipVertical) {
                    postScale(
                        if (effectiveState.flipHorizontal) -1f else 1f,
                        if (effectiveState.flipVertical) -1f else 1f,
                    )
                }
            }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }
    }

    DisposableEffect(transformedBitmap, baseBitmap) {
        val derived = transformedBitmap
        val original = baseBitmap
        onDispose {
            if (derived != null && derived !== original && !derived.isRecycled) {
                derived.recycle()
            }
        }
    }

    val filterPreviewThumb = remember(baseBitmap) {
        val source = baseBitmap ?: return@remember null
        if (source.isRecycled) return@remember null
        val maxEdge = max(source.width, source.height).coerceAtLeast(1)
        val scale = (140f / maxEdge.toFloat()).coerceAtMost(1f)
        val targetW = max(24, (source.width * scale).roundToInt())
        val targetH = max(24, (source.height * scale).roundToInt())
        Bitmap.createScaledBitmap(source, targetW, targetH, true).asImageBitmap()
    }

    fun commitState(next: PhotoEditState) {
        draftAdjustments = null
        draftCrop = null
        draftTexts = null
        draftStickers = null
        committedState = history.commit(next)
        historyRevision++
    }

    fun handleBackRequest() {
        if (isSaving) return
        if (effectiveState.hasChanges) {
            showDiscardDialog = true
        } else {
            onBackClick()
        }
    }

    BackHandler(enabled = !isSaving) {
        handleBackRequest()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color(0xFF090B0F),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            EditorTopBar(
                canUndo = historyRevision >= 0 && history.canUndo,
                canRedo = historyRevision >= 0 && history.canRedo,
                canReset = effectiveState.hasChanges,
                canSave = transformedBitmap != null && !isLoading && !isSaving,
                isSaving = isSaving,
                onBackClick = { handleBackRequest() },
                onUndoClick = {
                    draftAdjustments = null
                    draftCrop = null
                    draftTexts = null
                    draftStickers = null
                    committedState = history.undo()
                    historyRevision++
                },
                onRedoClick = {
                    draftAdjustments = null
                    draftCrop = null
                    draftTexts = null
                    draftStickers = null
                    committedState = history.redo()
                    historyRevision++
                },
                onResetClick = {
                    draftAdjustments = null
                    draftCrop = null
                    draftTexts = null
                    draftStickers = null
                    draftStrokePoints = emptyList()
                    committedState = history.reset()
                    historyRevision++
                },
                onSaveCopyClick = {
                    if (isSaving) return@EditorTopBar
                    isSaving = true
                    saveError = null
                    val snapshot = effectiveState
                    scope.launch {
                        onSaveCopy(item, snapshot)
                            .onSuccess {
                                isSaving = false
                                onSavedSuccess()
                            }
                            .onFailure { err ->
                                isSaving = false
                                saveError = err.message ?: "Failed to save edited copy"
                            }
                    }
                },
            )
        },
        bottomBar = {
            EditorBottomPanel(
                state = effectiveState,
                selectedTab = selectedTab,
                markupMode = markupMode,
                activeBrushColorArgb = activeBrushColorArgb,
                activeBrushWidthFraction = activeBrushWidthFraction,
                filterPreviewThumb = filterPreviewThumb,
                onSelectTab = { selectedTab = it },
                onRotateLeft = {
                    commitState(
                        effectiveState.copy(
                            rotationDegrees = EditorTransformMath.rotateCounterClockwise90(effectiveState.rotationDegrees),
                        ),
                    )
                },
                onRotateRight = {
                    commitState(
                        effectiveState.copy(
                            rotationDegrees = EditorTransformMath.rotateClockwise90(effectiveState.rotationDegrees),
                        ),
                    )
                },
                onFlipHorizontal = {
                    commitState(effectiveState.copy(flipHorizontal = !effectiveState.flipHorizontal))
                },
                onFlipVertical = {
                    commitState(effectiveState.copy(flipVertical = !effectiveState.flipVertical))
                },
                onSelectAspectPreset = { preset ->
                    val bmp = transformedBitmap
                    val orientedW = bmp?.width?.coerceAtLeast(1) ?: 1000
                    val orientedH = bmp?.height?.coerceAtLeast(1) ?: 1000
                    val updatedCrop = EditorTransformMath.applyAspectRatioPreset(
                        preset = preset,
                        orientedWidth = orientedW,
                        orientedHeight = orientedH,
                    )
                    commitState(
                        effectiveState.copy(
                            aspectPreset = preset,
                            cropRect = updatedCrop,
                        ),
                    )
                },
                onResetCrop = {
                    commitState(
                        effectiveState.copy(
                            cropRect = CropRect(),
                            aspectPreset = AspectRatioPreset.Free,
                        ),
                    )
                },
                onAdjustmentsChanging = { updated -> draftAdjustments = updated },
                onAdjustmentsCommitted = { committed ->
                    commitState(effectiveState.copy(adjustments = committed))
                },
                onResetAdjustments = {
                    commitState(effectiveState.copy(adjustments = EditorAdjustments()))
                },
                onSelectFilter = { filter ->
                    commitState(effectiveState.copy(filter = filter))
                },
                onSelectMarkupMode = { markupMode = it },
                onSelectBrushColor = { activeBrushColorArgb = it },
                onSelectBrushWidth = { activeBrushWidthFraction = it },
                onOpenAddText = { showAddTextDialog = true },
                onAddSticker = { emoji ->
                    val newSticker = StickerOverlayItem(
                        id = nextOverlayId++,
                        emoji = emoji,
                        x = 0.5f,
                        y = 0.5f,
                        scale = 1f,
                    )
                    selectedOverlayTag = "sticker_${newSticker.id}"
                    commitState(effectiveState.copy(stickers = effectiveState.stickers + newSticker))
                },
                onClearMarkup = {
                    selectedOverlayTag = null
                    commitState(
                        effectiveState.copy(
                            strokes = emptyList(),
                            texts = emptyList(),
                            stickers = emptyList(),
                        ),
                    )
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (saveError != null) {
                Surface(
                    color = Color(0xFFB3261E),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = saveError.orEmpty(),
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
                    isLoading -> {
                        CircularProgressIndicator(color = Color.White)
                    }
                    loadError != null -> {
                        Text(
                            text = loadError ?: "Unable to load photo",
                            color = Color(0xFFFFB4AB),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    transformedBitmap != null -> {
                        EditorInteractiveCanvas(
                            bitmap = transformedBitmap,
                            state = effectiveState,
                            selectedTab = selectedTab,
                            markupMode = markupMode,
                            activeBrushColorArgb = activeBrushColorArgb,
                            activeBrushWidthFraction = activeBrushWidthFraction,
                            draftStrokePoints = draftStrokePoints,
                            selectedOverlayTag = selectedOverlayTag,
                            onCropChanging = { draftCrop = it },
                            onCropCommitted = { committedCrop ->
                                commitState(effectiveState.copy(cropRect = committedCrop))
                            },
                            onStrokePointsChanging = { draftStrokePoints = it },
                            onStrokeCompleted = { points ->
                                if (points.size >= 2 || points.size == 1) {
                                    val newStroke = MarkupStroke(
                                        id = nextOverlayId++,
                                        points = points,
                                        colorArgb = activeBrushColorArgb,
                                        widthFraction = activeBrushWidthFraction,
                                    )
                                    draftStrokePoints = emptyList()
                                    commitState(
                                        effectiveState.copy(strokes = effectiveState.strokes + newStroke),
                                    )
                                } else {
                                    draftStrokePoints = emptyList()
                                }
                            },
                            onSelectOverlay = { selectedOverlayTag = it },
                            onTextsChanging = { draftTexts = it },
                            onTextsCommitted = { updatedTexts ->
                                commitState(effectiveState.copy(texts = updatedTexts))
                            },
                            onRemoveText = { id ->
                                if (selectedOverlayTag == "text_$id") selectedOverlayTag = null
                                commitState(
                                    effectiveState.copy(texts = effectiveState.texts.filterNot { it.id == id }),
                                )
                            },
                            onStickersChanging = { draftStickers = it },
                            onStickersCommitted = { updatedStickers ->
                                commitState(effectiveState.copy(stickers = updatedStickers))
                            },
                            onRemoveSticker = { id ->
                                if (selectedOverlayTag == "sticker_$id") selectedOverlayTag = null
                                commitState(
                                    effectiveState.copy(stickers = effectiveState.stickers.filterNot { it.id == id }),
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (showAddTextDialog) {
        AddTextOverlayDialog(
            initialColorArgb = activeBrushColorArgb,
            onDismiss = { showAddTextDialog = false },
            onConfirm = { textValue, colorArgb ->
                showAddTextDialog = false
                val cleaned = textValue.trim()
                if (cleaned.isNotEmpty()) {
                    val itemOverlay = TextOverlayItem(
                        id = nextOverlayId++,
                        text = cleaned,
                        x = 0.5f,
                        y = 0.5f,
                        colorArgb = colorArgb,
                        scale = 1f,
                    )
                    selectedOverlayTag = "text_${itemOverlay.id}"
                    commitState(effectiveState.copy(texts = effectiveState.texts + itemOverlay))
                }
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard edits?") },
            text = { Text("Your unsaved changes will be lost. The original photo stays untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBackClick()
                    },
                ) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep editing")
                }
            },
        )
    }
}

@Composable
private fun EditorTopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    canReset: Boolean,
    canSave: Boolean,
    isSaving: Boolean,
    onBackClick: () -> Unit,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    onResetClick: () -> Unit,
    onSaveCopyClick: () -> Unit,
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

        Spacer(modifier = Modifier.weight(1f))

        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xFF1A1F2B),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                IconButton(
                    onClick = onUndoClick,
                    enabled = canUndo && !isSaving,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) Color.White else Color(0xFF545B6B),
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = onRedoClick,
                    enabled = canRedo && !isSaving,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) Color.White else Color(0xFF545B6B),
                        modifier = Modifier.size(19.dp),
                    )
                }
                if (canReset) {
                    IconButton(
                        onClick = onResetClick,
                        enabled = !isSaving,
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset all",
                            tint = Color(0xFFFFB4AB),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onSaveCopyClick,
            enabled = canSave,
            shape = RoundedCornerShape(999.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.height(40.dp),
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Saving", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            } else {
                Text("Save", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun EditorInteractiveCanvas(
    bitmap: Bitmap,
    state: PhotoEditState,
    selectedTab: EditorToolTab,
    markupMode: MarkupMode,
    activeBrushColorArgb: Long,
    activeBrushWidthFraction: Float,
    draftStrokePoints: List<DrawPoint>,
    selectedOverlayTag: String?,
    onCropChanging: (CropRect) -> Unit,
    onCropCommitted: (CropRect) -> Unit,
    onStrokePointsChanging: (List<DrawPoint>) -> Unit,
    onStrokeCompleted: (List<DrawPoint>) -> Unit,
    onSelectOverlay: (String?) -> Unit,
    onTextsChanging: (List<TextOverlayItem>) -> Unit,
    onTextsCommitted: (List<TextOverlayItem>) -> Unit,
    onRemoveText: (Long) -> Unit,
    onStickersChanging: (List<StickerOverlayItem>) -> Unit,
    onStickersCommitted: (List<StickerOverlayItem>) -> Unit,
    onRemoveSticker: (Long) -> Unit,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current

    val combinedColorMatrix = remember(state.adjustments, state.filter) {
        ColorMatrix(
            EditorColorMatrix.buildCombinedMatrix(
                adjustments = state.adjustments,
                filter = state.filter,
            ),
        )
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val isCropMode = selectedTab == EditorToolTab.Crop
        val clampedCrop = EditorTransformMath.clampCropRect(state.cropRect)

        val srcLeftPx: Int
        val srcTopPx: Int
        val srcWidthPx: Int
        val srcHeightPx: Int
        if (isCropMode) {
            srcLeftPx = 0
            srcTopPx = 0
            srcWidthPx = bitmap.width
            srcHeightPx = bitmap.height
        } else {
            srcLeftPx = (clampedCrop.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
            srcTopPx = (clampedCrop.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
            val rightPx = (clampedCrop.right * bitmap.width).roundToInt().coerceIn(srcLeftPx + 1, bitmap.width)
            val bottomPx = (clampedCrop.bottom * bitmap.height).roundToInt().coerceIn(srcTopPx + 1, bitmap.height)
            srcWidthPx = max(1, rightPx - srcLeftPx)
            srcHeightPx = max(1, bottomPx - srcTopPx)
        }

        val displayAspect = srcWidthPx.toFloat() / srcHeightPx.toFloat().coerceAtLeast(1f)
        val containerAspect = maxW / maxH
        val fitWidthPx: Float
        val fitHeightPx: Float
        if (displayAspect > containerAspect) {
            fitWidthPx = maxW
            fitHeightPx = maxW / displayAspect
        } else {
            fitHeightPx = maxH
            fitWidthPx = maxH * displayAspect
        }
        val dstLeftPx = (maxW - fitWidthPx) / 2f
        val dstTopPx = (maxH - fitHeightPx) / 2f
        val minDisplayDim = min(fitWidthPx, fitHeightPx)

        val cornerHitRadiusPx = with(density) { 42.dp.toPx() }
        val isDrawGestureActive = selectedTab == EditorToolTab.Markup && markupMode == MarkupMode.Draw

        Box(
            modifier = Modifier
                .size(
                    width = with(density) { fitWidthPx.toDp() },
                    height = with(density) { fitHeightPx.toDp() },
                )
                .then(
                    if (isCropMode) {
                        Modifier.pointerInput(clampedCrop, state.aspectPreset, fitWidthPx, fitHeightPx, srcWidthPx, srcHeightPx) {
                            var activeCorner: CropCorner? = null
                            var latestCrop = clampedCrop
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    val tl = Offset(clampedCrop.left * fitWidthPx, clampedCrop.top * fitHeightPx)
                                    val tr = Offset(clampedCrop.right * fitWidthPx, clampedCrop.top * fitHeightPx)
                                    val bl = Offset(clampedCrop.left * fitWidthPx, clampedCrop.bottom * fitHeightPx)
                                    val br = Offset(clampedCrop.right * fitWidthPx, clampedCrop.bottom * fitHeightPx)
                                    val candidates = listOf(
                                        CropCorner.TopLeft to hypot(startOffset.x - tl.x, startOffset.y - tl.y),
                                        CropCorner.TopRight to hypot(startOffset.x - tr.x, startOffset.y - tr.y),
                                        CropCorner.BottomLeft to hypot(startOffset.x - bl.x, startOffset.y - bl.y),
                                        CropCorner.BottomRight to hypot(startOffset.x - br.x, startOffset.y - br.y),
                                    )
                                    val closest = candidates.minByOrNull { it.second }
                                    activeCorner = if (closest != null && closest.second <= cornerHitRadiusPx) {
                                        closest.first
                                    } else {
                                        null
                                    }
                                    latestCrop = clampedCrop
                                },
                                onDrag = { change, dragAmount ->
                                    val corner = activeCorner ?: return@detectDragGestures
                                    change.consume()
                                    val next = EditorTransformMath.dragCorner(
                                        current = latestCrop,
                                        corner = corner,
                                        deltaX = dragAmount.x / fitWidthPx.coerceAtLeast(1f),
                                        deltaY = dragAmount.y / fitHeightPx.coerceAtLeast(1f),
                                        aspectPreset = state.aspectPreset,
                                        orientedWidth = srcWidthPx,
                                        orientedHeight = srcHeightPx,
                                    )
                                    latestCrop = next
                                    onCropChanging(next)
                                },
                                onDragEnd = {
                                    if (activeCorner != null) {
                                        onCropCommitted(latestCrop)
                                    }
                                    activeCorner = null
                                },
                                onDragCancel = {
                                    if (activeCorner != null) {
                                        onCropChanging(clampedCrop)
                                    }
                                    activeCorner = null
                                },
                            )
                        }
                    } else if (isDrawGestureActive) {
                        Modifier.pointerInput(fitWidthPx, fitHeightPx) {
                            var collected = emptyList<DrawPoint>()
                            detectDragGestures(
                                onDragStart = { startOffset ->
                                    onSelectOverlay(null)
                                    val pt = DrawPoint(
                                        x = (startOffset.x / fitWidthPx).coerceIn(0f, 1f),
                                        y = (startOffset.y / fitHeightPx).coerceIn(0f, 1f),
                                    )
                                    collected = listOf(pt)
                                    onStrokePointsChanging(collected)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pt = DrawPoint(
                                        x = (change.position.x / fitWidthPx).coerceIn(0f, 1f),
                                        y = (change.position.y / fitHeightPx).coerceIn(0f, 1f),
                                    )
                                    val last = collected.lastOrNull()
                                    if (last == null || hypot(pt.x - last.x, pt.y - last.y) >= 0.004f) {
                                        collected = collected + pt
                                        onStrokePointsChanging(collected)
                                    }
                                },
                                onDragEnd = {
                                    if (collected.isNotEmpty()) {
                                        onStrokeCompleted(collected)
                                    }
                                    collected = emptyList()
                                },
                                onDragCancel = {
                                    collected = emptyList()
                                    onStrokePointsChanging(emptyList())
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
                    srcOffset = IntOffset(srcLeftPx, srcTopPx),
                    srcSize = IntSize(srcWidthPx, srcHeightPx),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    colorFilter = ColorFilter.colorMatrix(combinedColorMatrix),
                )

                val strokeAreaLeft = if (isCropMode) clampedCrop.left * size.width else 0f
                val strokeAreaTop = if (isCropMode) clampedCrop.top * size.height else 0f
                val strokeAreaWidth = if (isCropMode) clampedCrop.width * size.width else size.width
                val strokeAreaHeight = if (isCropMode) clampedCrop.height * size.height else size.height
                val strokeMinDim = min(strokeAreaWidth, strokeAreaHeight)

                for (stroke in state.strokes) {
                    drawNormalizedStroke(
                        points = stroke.points,
                        colorArgb = stroke.colorArgb,
                        widthPx = max(2f, stroke.widthFraction * strokeMinDim),
                        areaLeft = strokeAreaLeft,
                        areaTop = strokeAreaTop,
                        areaWidth = strokeAreaWidth,
                        areaHeight = strokeAreaHeight,
                    )
                }

                if (draftStrokePoints.isNotEmpty()) {
                    drawNormalizedStroke(
                        points = draftStrokePoints,
                        colorArgb = activeBrushColorArgb,
                        widthPx = max(2f, activeBrushWidthFraction * strokeMinDim),
                        areaLeft = strokeAreaLeft,
                        areaTop = strokeAreaTop,
                        areaWidth = strokeAreaWidth,
                        areaHeight = strokeAreaHeight,
                    )
                }

                if (isCropMode) {
                    val left = clampedCrop.left * size.width
                    val top = clampedCrop.top * size.height
                    val right = clampedCrop.right * size.width
                    val bottom = clampedCrop.bottom * size.height
                    val cropW = right - left
                    val cropH = bottom - top

                    val scrim = Color.Black.copy(alpha = 0.58f)
                    if (top > 0f) drawRect(scrim, Offset.Zero, Size(size.width, top))
                    if (bottom < size.height) drawRect(scrim, Offset(0f, bottom), Size(size.width, size.height - bottom))
                    if (left > 0f) drawRect(scrim, Offset(0f, top), Size(left, cropH))
                    if (right < size.width) drawRect(scrim, Offset(right, top), Size(size.width - right, cropH))

                    drawRect(
                        color = Color.White,
                        topLeft = Offset(left, top),
                        size = Size(cropW, cropH),
                        style = Stroke(width = 2.dp.toPx()),
                    )

                    val thirdW = cropW / 3f
                    val thirdH = cropH / 3f
                    val gridColor = Color.White.copy(alpha = 0.42f)
                    for (i in 1..2) {
                        drawLine(gridColor, Offset(left + thirdW * i, top), Offset(left + thirdW * i, bottom), 1.dp.toPx())
                        drawLine(gridColor, Offset(left, top + thirdH * i), Offset(right, top + thirdH * i), 1.dp.toPx())
                    }

                    val handleLen = 22.dp.toPx()
                    val handleStroke = 4.dp.toPx()
                    drawCornerHandle(Offset(left, top), handleLen, handleLen, handleStroke)
                    drawCornerHandle(Offset(right, top), -handleLen, handleLen, handleStroke)
                    drawCornerHandle(Offset(left, bottom), handleLen, -handleLen, handleStroke)
                    drawCornerHandle(Offset(right, bottom), -handleLen, -handleLen, handleStroke)
                }
            }

            if (!isCropMode) {
                val canDragOverlays = selectedTab == EditorToolTab.Markup && markupMode != MarkupMode.Draw
                state.texts.forEach { textItem ->
                    val tag = "text_${textItem.id}"
                    val isSelected = selectedOverlayTag == tag && canDragOverlays
                    val centerX = textItem.x * fitWidthPx
                    val centerY = textItem.y * fitHeightPx
                    val fontSizeSp = with(density) { (minDisplayDim * 0.06f * textItem.scale).coerceAtLeast(16f).toSp() }

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (centerX - (fitWidthPx * 0.25f)).roundToInt(),
                                    (centerY - 36).roundToInt(),
                                )
                            }
                            .width(with(density) { (fitWidthPx * 0.5f).toDp() })
                            .then(
                                if (canDragOverlays) {
                                    Modifier
                                        .clickable { onSelectOverlay(tag) }
                                        .pointerInput(textItem.id, state.texts) {
                                            var latestX = textItem.x
                                            var latestY = textItem.y
                                            detectDragGestures(
                                                onDragStart = {
                                                    onSelectOverlay(tag)
                                                    latestX = textItem.x
                                                    latestY = textItem.y
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    latestX = (latestX + dragAmount.x / fitWidthPx).coerceIn(0.05f, 0.95f)
                                                    latestY = (latestY + dragAmount.y / fitHeightPx).coerceIn(0.05f, 0.95f)
                                                    onTextsChanging(
                                                        state.texts.map {
                                                            if (it.id == textItem.id) it.copy(x = latestX, y = latestY) else it
                                                        },
                                                    )
                                                },
                                                onDragEnd = {
                                                    onTextsCommitted(
                                                        state.texts.map {
                                                            if (it.id == textItem.id) it.copy(x = latestX, y = latestY) else it
                                                        },
                                                    )
                                                },
                                            )
                                        }
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                                        .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = textItem.text,
                                color = Color(textItem.colorArgb),
                                fontSize = fontSizeSp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete text",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFD32F2F))
                                        .clickable { onRemoveText(textItem.id) }
                                        .padding(2.dp),
                                )
                            }
                        }
                    }
                }

                state.stickers.forEach { sticker ->
                    val tag = "sticker_${sticker.id}"
                    val isSelected = selectedOverlayTag == tag && canDragOverlays
                    val centerX = sticker.x * fitWidthPx
                    val centerY = sticker.y * fitHeightPx
                    val emojiSp = with(density) { (minDisplayDim * 0.13f * sticker.scale).coerceAtLeast(24f).toSp() }

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (centerX - 44).roundToInt(),
                                    (centerY - 44).roundToInt(),
                                )
                            }
                            .then(
                                if (canDragOverlays) {
                                    Modifier
                                        .clickable { onSelectOverlay(tag) }
                                        .pointerInput(sticker.id, state.stickers) {
                                            var latestX = sticker.x
                                            var latestY = sticker.y
                                            detectDragGestures(
                                                onDragStart = {
                                                    onSelectOverlay(tag)
                                                    latestX = sticker.x
                                                    latestY = sticker.y
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    latestX = (latestX + dragAmount.x / fitWidthPx).coerceIn(0.05f, 0.95f)
                                                    latestY = (latestY + dragAmount.y / fitHeightPx).coerceIn(0.05f, 0.95f)
                                                    onStickersChanging(
                                                        state.stickers.map {
                                                            if (it.id == sticker.id) it.copy(x = latestX, y = latestY) else it
                                                        },
                                                    )
                                                },
                                                onDragEnd = {
                                                    onStickersCommitted(
                                                        state.stickers.map {
                                                            if (it.id == sticker.id) it.copy(x = latestX, y = latestY) else it
                                                        },
                                                    )
                                                },
                                            )
                                        }
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(1.dp, Color.White, RoundedCornerShape(10.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .padding(4.dp),
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                text = sticker.emoji,
                                fontSize = emojiSp,
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Delete sticker",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFD32F2F))
                                        .clickable { onRemoveSticker(sticker.id) }
                                        .padding(2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNormalizedStroke(
    points: List<DrawPoint>,
    colorArgb: Long,
    widthPx: Float,
    areaLeft: Float,
    areaTop: Float,
    areaWidth: Float,
    areaHeight: Float,
) {
    if (points.isEmpty()) return
    val strokeColor = Color(colorArgb)
    if (points.size == 1) {
        val pt = points.first()
        drawCircle(
            color = strokeColor,
            radius = widthPx / 2f,
            center = Offset(areaLeft + pt.x * areaWidth, areaTop + pt.y * areaHeight),
        )
        return
    }
    val path = Path().apply {
        val first = points.first()
        moveTo(areaLeft + first.x * areaWidth, areaTop + first.y * areaHeight)
        for (i in 1 until points.size) {
            val pt = points[i]
            lineTo(areaLeft + pt.x * areaWidth, areaTop + pt.y * areaHeight)
        }
    }
    drawPath(
        path = path,
        color = strokeColor,
        style = Stroke(
            width = widthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCornerHandle(
    corner: Offset,
    dx: Float,
    dy: Float,
    strokeWidth: Float,
) {
    drawLine(
        color = Color.White,
        start = corner,
        end = Offset(corner.x + dx, corner.y),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Square,
    )
    drawLine(
        color = Color.White,
        start = corner,
        end = Offset(corner.x, corner.y + dy),
        strokeWidth = strokeWidth,
        cap = StrokeCap.Square,
    )
}

@Composable
private fun EditorBottomPanel(
    state: PhotoEditState,
    selectedTab: EditorToolTab,
    markupMode: MarkupMode,
    activeBrushColorArgb: Long,
    activeBrushWidthFraction: Float,
    filterPreviewThumb: androidx.compose.ui.graphics.ImageBitmap?,
    onSelectTab: (EditorToolTab) -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onSelectAspectPreset: (AspectRatioPreset) -> Unit,
    onResetCrop: () -> Unit,
    onAdjustmentsChanging: (EditorAdjustments) -> Unit,
    onAdjustmentsCommitted: (EditorAdjustments) -> Unit,
    onResetAdjustments: () -> Unit,
    onSelectFilter: (EditorFilter) -> Unit,
    onSelectMarkupMode: (MarkupMode) -> Unit,
    onSelectBrushColor: (Long) -> Unit,
    onSelectBrushWidth: (Float) -> Unit,
    onOpenAddText: () -> Unit,
    onAddSticker: (String) -> Unit,
    onClearMarkup: () -> Unit,
) {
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
                .padding(top = 8.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
            )

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedContent(
                targetState = selectedTab,
                label = "editor_tab_controls",
                modifier = Modifier.fillMaxWidth(),
            ) { tab ->
                when (tab) {
                    EditorToolTab.Crop -> CropToolControls(
                        aspectPreset = state.aspectPreset,
                        canResetCrop = !state.cropRect.isFullFrame || state.aspectPreset != AspectRatioPreset.Free,
                        onRotateLeft = onRotateLeft,
                        onRotateRight = onRotateRight,
                        onFlipHorizontal = onFlipHorizontal,
                        onFlipVertical = onFlipVertical,
                        onSelectAspectPreset = onSelectAspectPreset,
                        onResetCrop = onResetCrop,
                    )
                    EditorToolTab.Adjust -> AdjustToolControls(
                        adjustments = state.adjustments,
                        onAdjustmentsChanging = onAdjustmentsChanging,
                        onAdjustmentsCommitted = onAdjustmentsCommitted,
                        onResetAdjustments = onResetAdjustments,
                    )
                    EditorToolTab.Filters -> FilterToolControls(
                        selectedFilter = state.filter,
                        previewThumb = filterPreviewThumb,
                        onSelectFilter = onSelectFilter,
                    )
                    EditorToolTab.Markup -> MarkupToolControls(
                        markupMode = markupMode,
                        activeBrushColorArgb = activeBrushColorArgb,
                        activeBrushWidthFraction = activeBrushWidthFraction,
                        hasMarkup = state.strokes.isNotEmpty() || state.texts.isNotEmpty() || state.stickers.isNotEmpty(),
                        onSelectMarkupMode = onSelectMarkupMode,
                        onSelectBrushColor = onSelectBrushColor,
                        onSelectBrushWidth = onSelectBrushWidth,
                        onOpenAddText = onOpenAddText,
                        onAddSticker = onAddSticker,
                        onClearMarkup = onClearMarkup,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EditorToolTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val icon = when (tab) {
                        EditorToolTab.Crop -> Icons.Rounded.Crop
                        EditorToolTab.Adjust -> Icons.Rounded.Tune
                        EditorToolTab.Filters -> Icons.Rounded.AutoAwesome
                        EditorToolTab.Markup -> Icons.Rounded.Brush
                    }
                    Surface(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) Color(0xFF232B3D) else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label,
                                tint = if (isSelected) Color.White else Color(0xFF8B94A7),
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                color = if (isSelected) Color.White else Color(0xFF8B94A7),
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CropToolControls(
    aspectPreset: AspectRatioPreset,
    canResetCrop: Boolean,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onSelectAspectPreset: (AspectRatioPreset) -> Unit,
    onResetCrop: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AspectRatioPreset.entries.forEach { preset ->
                val selected = preset == aspectPreset
                Surface(
                    onClick = { onSelectAspectPreset(preset) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF1E2432),
                    modifier = Modifier.height(34.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = preset.label,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
            if (canResetCrop) {
                Surface(
                    onClick = onResetCrop,
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF2B2226),
                    modifier = Modifier.height(34.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = "Reset",
                            color = Color(0xFFFFB4AB),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            EditorIconTile(Icons.AutoMirrored.Rounded.RotateLeft, "Rotate -90", onRotateLeft)
            EditorIconTile(Icons.AutoMirrored.Rounded.RotateRight, "Rotate +90", onRotateRight)
            EditorIconTile(Icons.Rounded.Flip, "Flip H", onFlipHorizontal)
            EditorIconTile(Icons.Rounded.Flip, "Flip V", onFlipVertical)
        }
    }
}

@Composable
private fun EditorIconTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFF1E2432),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = Color(0xFFAEB7C8),
            fontSize = 11.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun AdjustToolControls(
    adjustments: EditorAdjustments,
    onAdjustmentsChanging: (EditorAdjustments) -> Unit,
    onAdjustmentsCommitted: (EditorAdjustments) -> Unit,
    onResetAdjustments: () -> Unit,
) {
    var selectedChannel by remember { mutableIntStateOf(0) }
    val channels = listOf(
        "Light" to adjustments.brightness,
        "Contrast" to adjustments.contrast,
        "Color" to adjustments.saturation,
        "Warmth" to adjustments.warmth,
    )
    val (_, currentVal) = channels[selectedChannel]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            channels.forEachIndexed { idx, (label, value) ->
                val isSelected = idx == selectedChannel
                val isModified = abs(value) > 0.01f
                Surface(
                    onClick = { selectedChannel = idx },
                    shape = RoundedCornerShape(999.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFF1E2432),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isModified && !isSelected) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
            }
            if (!adjustments.isNeutral) {
                Surface(
                    onClick = onResetAdjustments,
                    shape = CircleShape,
                    color = Color(0xFF2B2226),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset adjustments",
                            tint = Color(0xFFFFB4AB),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Slider(
                value = currentVal,
                onValueChange = { nextValue ->
                    val updated = when (selectedChannel) {
                        0 -> adjustments.copy(brightness = nextValue)
                        1 -> adjustments.copy(contrast = nextValue)
                        2 -> adjustments.copy(saturation = nextValue)
                        else -> adjustments.copy(warmth = nextValue)
                    }
                    onAdjustmentsChanging(updated)
                },
                onValueChangeFinished = {
                    onAdjustmentsCommitted(adjustments)
                },
                valueRange = -1f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = Color(0xFF2D3446),
                ),
                modifier = Modifier.weight(1f),
            )
            val pct = (currentVal * 100f).roundToInt()
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1E2432),
                modifier = Modifier.width(48.dp),
            ) {
                Text(
                    text = if (pct > 0) "+$pct" else "$pct",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun FilterToolControls(
    selectedFilter: EditorFilter,
    previewThumb: androidx.compose.ui.graphics.ImageBitmap?,
    onSelectFilter: (EditorFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        EditorFilter.entries.forEach { filter ->
            val isSelected = filter == selectedFilter
            val matrix = remember(filter) {
                ColorMatrix(EditorColorMatrix.filterMatrix(filter))
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectFilter(filter) }
                    .padding(vertical = 2.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    color = Color(0xFF1E2432),
                    modifier = Modifier.size(58.dp),
                ) {
                    if (previewThumb != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawImage(
                                image = previewThumb,
                                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                                colorFilter = ColorFilter.colorMatrix(matrix),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = filter.label,
                    color = if (isSelected) Color.White else Color(0xFF9AA3B5),
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MarkupToolControls(
    markupMode: MarkupMode,
    activeBrushColorArgb: Long,
    activeBrushWidthFraction: Float,
    hasMarkup: Boolean,
    onSelectMarkupMode: (MarkupMode) -> Unit,
    onSelectBrushColor: (Long) -> Unit,
    onSelectBrushWidth: (Float) -> Unit,
    onOpenAddText: () -> Unit,
    onAddSticker: (String) -> Unit,
    onClearMarkup: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MarkupMode.entries.forEach { mode ->
                val selected = mode == markupMode
                val icon = when (mode) {
                    MarkupMode.Draw -> Icons.Rounded.Brush
                    MarkupMode.Text -> Icons.Rounded.TextFields
                    MarkupMode.Sticker -> Icons.Rounded.EmojiEmotions
                }
                Surface(
                    onClick = { onSelectMarkupMode(mode) },
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFF1E2432),
                    modifier = Modifier.height(34.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = mode.label,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else Color(0xFFD5DBE7),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            if (hasMarkup) {
                Surface(
                    onClick = onClearMarkup,
                    shape = CircleShape,
                    color = Color(0xFF2B2226),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear markup",
                            tint = Color(0xFFFFB4AB),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }

        when (markupMode) {
            MarkupMode.Draw -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EditorPaletteColors.forEach { colorArgb ->
                        val isSelected = colorArgb == activeBrushColorArgb
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(colorArgb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color(0xFF4C556A),
                                    shape = CircleShape,
                                )
                                .clickable { onSelectBrushColor(colorArgb) },
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    listOf(
                        6.dp to 0.007f,
                        10.dp to 0.012f,
                        14.dp to 0.022f,
                    ).forEach { (dotSize, widthFraction) ->
                        val isSelected = abs(activeBrushWidthFraction - widthFraction) < 0.001f
                        Surface(
                            onClick = { onSelectBrushWidth(widthFraction) },
                            shape = CircleShape,
                            color = if (isSelected) Color(0xFF2D384F) else Color(0xFF1E2432),
                            border = if (isSelected) BorderStroke(1.5.dp, Color.White) else null,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(dotSize)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                )
                            }
                        }
                    }
                }
            }
            MarkupMode.Text -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onOpenAddText,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF242B3B),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.height(38.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add text", style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        text = "Drag text to reposition",
                        color = Color(0xFF8B94A7),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            MarkupMode.Sticker -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickEmojiStickers.forEach { emoji ->
                        Surface(
                            onClick = { onAddSticker(emoji) },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF1E2432),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTextOverlayDialog(
    initialColorArgb: Long,
    onDismiss: () -> Unit,
    onConfirm: (String, Long) -> Unit,
) {
    var textInput by remember { mutableStateOf("") }
    var selectedColorArgb by remember { mutableLongStateOf(initialColorArgb) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add text") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("Write a caption") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EditorPaletteColors.forEach { colorArgb ->
                        val isSelected = colorArgb == selectedColorArgb
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(colorArgb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                                    shape = CircleShape,
                                )
                                .clickable { selectedColorArgb = colorArgb },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(textInput, selectedColorArgb) },
                enabled = textInput.trim().isNotEmpty(),
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
