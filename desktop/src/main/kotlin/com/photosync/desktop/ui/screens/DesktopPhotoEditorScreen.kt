package com.photosync.desktop.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photosync.desktop.ai.AiWorkerManager
import com.photosync.desktop.ai.LocalAiImageProcessor
import com.photosync.desktop.ai.PcGpuCapabilitiesProbe
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.editor.ColorAdjustments
import com.photosync.desktop.editor.CropAspectPreset
import com.photosync.desktop.editor.CropRect
import com.photosync.desktop.editor.DrawStrokeLayer
import com.photosync.desktop.editor.EditorHistoryStack
import com.photosync.desktop.editor.NormalizedPoint
import com.photosync.desktop.editor.PhotoEditEngine
import com.photosync.desktop.editor.PhotoEditRecipe
import com.photosync.desktop.editor.PhotoFilterPreset
import com.photosync.desktop.editor.PhotoTransformState
import com.photosync.desktop.editor.StickerKind
import com.photosync.desktop.editor.StickerOverlayLayer
import com.photosync.desktop.editor.TextOverlayLayer
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Paths
import java.util.Base64
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropDragHandle {
    NONE, MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
}

private enum class EditorToolTab(val label: String) {
    CROP("Crop"),
    ADJUST("Adjust"),
    FILTERS("Filters"),
    MARKUP("Markup"),
    AI_TOOLS("AI Tools"),
    GENERATE("Generative"),
}

private val AI_STYLE_PRESETS: List<String> = listOf(
    "Cyberpunk Neon",
    "Oil Painting",
    "Anime Sketch",
    "Watercolor",
    "Film Noir",
    "Golden Vintage",
)

private val AI_BACKDROP_OPTIONS: List<String> = listOf(
    "Transparent",
    "Studio White",
    "Dark Studio",
    "Sky Blue",
    "Warm Cream",
    "Sage",
)

private enum class MarkupToolMode(val label: String) {
    DRAW("Draw"),
    TEXT("Text"),
    STICKER("Stickers"),
}

private val MARKUP_COLOR_SWATCHES: List<Pair<String, Int>> = listOf(
    "White" to 0xFFFFFFFF.toInt(),
    "Black" to 0xFF14181F.toInt(),
    "Red" to 0xFFEF4444.toInt(),
    "Amber" to 0xFFF59E0B.toInt(),
    "Green" to 0xFF22C55E.toInt(),
    "Blue" to 0xFF3B82F6.toInt(),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPhotoEditorScreen(
    item: LibraryMediaItem,
    aiWorkerManager: AiWorkerManager? = null,
    aiCapabilities: AiCapabilitiesResponse = aiWorkerManager?.capabilities ?: PcGpuCapabilitiesProbe.probe(),
    onSaveAsCopy: suspend (PhotoEditRecipe) -> Result<LibraryMediaItem>,
    onSaveAiCopy: (suspend (bytes: ByteArray, operationName: String, mimeType: String) -> Result<LibraryMediaItem>)? = null,
    onClose: (savedCopy: LibraryMediaItem?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var sourceImage by remember(item.record.id) { mutableStateOf<BufferedImage?>(null) }
    var loadError by remember(item.record.id) { mutableStateOf<String?>(null) }
    var history by remember(item.record.id) { mutableStateOf(EditorHistoryStack()) }
    val recipe = history.current
    var activeTab by remember(item.record.id) { mutableStateOf(EditorToolTab.CROP) }
    var activePreset by remember(item.record.id) { mutableStateOf(CropAspectPreset.FREE) }

    var markupMode by remember(item.record.id) { mutableStateOf(MarkupToolMode.DRAW) }
    var activeColorArgb by remember(item.record.id) { mutableStateOf(0xFFEF4444.toInt()) }
    var brushWidthFraction by remember(item.record.id) { mutableStateOf(0.010f) }
    var pendingText by remember(item.record.id) { mutableStateOf("PhotoSync") }
    var textFontScale by remember(item.record.id) { mutableStateOf(1.0f) }
    var activeStickerKind by remember(item.record.id) { mutableStateOf(StickerKind.STAR) }
    var stickerSizeFraction by remember(item.record.id) { mutableStateOf(0.14f) }

    var aiOperation by remember(item.record.id) { mutableStateOf(AiOperationType.ENHANCE) }
    var aiIntensity by remember(item.record.id) { mutableStateOf(0.75f) }
    var aiMaskStrokes by remember(item.record.id) { mutableStateOf<List<DrawStrokeLayer>>(emptyList()) }
    var aiMaskBrushWidth by remember(item.record.id) { mutableStateOf(0.035f) }
    var aiBackdropOption by remember(item.record.id) { mutableStateOf("Transparent") }
    var aiPrompt by remember(item.record.id) { mutableStateOf("") }
    var aiExpandDirection by remember(item.record.id) { mutableStateOf(AiExpandDirection.WIDE_16_9) }
    var aiStylePreset by remember(item.record.id) { mutableStateOf(AI_STYLE_PRESETS.first()) }
    var activeAiJobId by remember(item.record.id) { mutableStateOf<String?>(null) }
    var aiSubmitError by remember(item.record.id) { mutableStateOf<String?>(null) }
    var aiTriggerRun by remember { mutableStateOf(false) }
    var aiResultBytes by remember(item.record.id) { mutableStateOf<Pair<ByteArray, String>?>(null) }
    var showAiResultPreview by remember(item.record.id) { mutableStateOf(true) }
    var saveAiTrigger by remember { mutableStateOf(false) }

    var isSaving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var saveTrigger by remember { mutableStateOf(false) }

    val aiSnapshots = aiWorkerManager?.jobSnapshots?.collectAsState()?.value.orEmpty()
    val activeAiSnapshot = activeAiJobId?.let { id -> aiSnapshots.firstOrNull { it.jobId == id } }
    val aiResultPreviewBitmap = remember(aiResultBytes) {
        val bytes = aiResultBytes?.first ?: return@remember null
        runCatching { ByteArrayInputStream(bytes).use { ImageIO.read(it)?.toComposeImageBitmap() } }.getOrNull()
    }

    LaunchedEffect(activeAiSnapshot?.status) {
        val snap = activeAiSnapshot
        if (snap != null && snap.status == AiRemoteJobStatus.COMPLETED && aiWorkerManager != null) {
            val loaded = withContext(Dispatchers.IO) { aiWorkerManager.readResult(snap.jobId) }
            if (loaded != null) {
                aiResultBytes = loaded.first to (loaded.second.resultMimeType ?: "image/png")
                showAiResultPreview = true
            }
        }
    }

    if (aiTriggerRun && aiWorkerManager != null) {
        LaunchedEffect(aiTriggerRun) {
            aiTriggerRun = false
            aiSubmitError = null
            aiResultBytes = null
            val src = sourceImage ?: return@LaunchedEffect
            val prepared = withContext(Dispatchers.IO) {
                val baseImg = PhotoEditEngine.applyRecipe(src, recipe)
                val imgBytes = ByteArrayOutputStream().use { out ->
                    ImageIO.write(baseImg, "png", out)
                    out.toByteArray()
                }
                val maskBase64 = if (aiOperation.supportsMask && aiMaskStrokes.isNotEmpty()) {
                    val maskPng = LocalAiImageProcessor.encodeMaskPngFromStrokes(
                        width = baseImg.width,
                        height = baseImg.height,
                        strokes = aiMaskStrokes,
                    )
                    Base64.getEncoder().encodeToString(maskPng)
                } else {
                    null
                }
                AiCreateJobRequest(
                    operation = aiOperation,
                    fileName = item.record.fileName,
                    imageBase64 = Base64.getEncoder().encodeToString(imgBytes),
                    imageSha256 = Sha256Hasher.hashBytes(imgBytes),
                    maskPngBase64 = maskBase64,
                    intensity = aiIntensity,
                    prompt = aiPrompt.trim().ifEmpty { null },
                    expandDirection = if (aiOperation == AiOperationType.EXPAND_CANVAS) aiExpandDirection else null,
                    stylePreset = when (aiOperation) {
                        AiOperationType.REMOVE_BACKGROUND -> aiBackdropOption
                        AiOperationType.STYLE_TRANSFER -> aiStylePreset
                        else -> null
                    },
                )
            }
            aiWorkerManager.submit(prepared)
                .onSuccess { status -> activeAiJobId = status.jobId }
                .onFailure { err -> aiSubmitError = err.message ?: "Failed to queue AI job." }
        }
    }

    if (saveAiTrigger && onSaveAiCopy != null) {
        LaunchedEffect(saveAiTrigger) {
            val output = aiResultBytes
            saveAiTrigger = false
            if (output != null) {
                isSaving = true
                saveError = null
                val res = withContext(Dispatchers.IO) {
                    onSaveAiCopy(output.first, aiOperation.displayName, output.second)
                }
                isSaving = false
                res.onSuccess { savedCopy -> onClose(savedCopy) }
                    .onFailure { err -> saveError = err.message ?: "Failed to save AI copy." }
            }
        }
    }

    val pushRecipe: (PhotoEditRecipe) -> Unit = { next ->
        history = history.push(next)
    }

    LaunchedEffect(item.record.id, item.record.storedFilePath) {
        val loaded = withContext(Dispatchers.IO) {
            PhotoEditEngine.loadSourceImage(Paths.get(item.record.storedFilePath))
        }
        if (loaded == null) {
            loadError = "Unable to decode photo file for editing."
        } else {
            sourceImage = loaded
        }
    }

    val orientedPreview = remember(
        sourceImage,
        recipe.transform.normalizedRotation,
        recipe.transform.flipHorizontal,
        recipe.transform.flipVertical,
    ) {
        val src = sourceImage ?: return@remember null
        val previewRecipe = PhotoEditRecipe(
            transform = recipe.transform.copy(cropRect = CropRect.FULL),
        )
        PhotoEditEngine.renderPreview(src, previewRecipe, maxEdgePx = 1280)
    }

    val fullStagePreview = remember(sourceImage, recipe, activeTab) {
        val src = sourceImage ?: return@remember null
        if (activeTab == EditorToolTab.CROP) {
            val previewOnly = PhotoEditRecipe(
                transform = recipe.transform.copy(cropRect = CropRect.FULL),
                adjustments = recipe.adjustments,
                filterPreset = recipe.filterPreset,
                strokes = recipe.strokes,
                textOverlays = recipe.textOverlays,
                stickerOverlays = recipe.stickerOverlays,
            )
            PhotoEditEngine.renderPreview(src, previewOnly, maxEdgePx = 1280)
        } else {
            PhotoEditEngine.renderPreview(src, recipe, maxEdgePx = 1280)
        }
    }

    val previewBitmap = remember(fullStagePreview) {
        fullStagePreview?.toComposeImageBitmap()
    }

    val filterThumbnails = remember(orientedPreview) {
        val base = orientedPreview ?: return@remember emptyMap<PhotoFilterPreset, ImageBitmap>()
        PhotoFilterPreset.entries.associateWith { preset ->
            PhotoEditEngine.renderFilterThumbnail(base, preset, thumbEdgePx = 88).toComposeImageBitmap()
        }
    }

    if (saveTrigger) {
        LaunchedEffect(saveTrigger) {
            isSaving = true
            saveError = null
            val result = withContext(Dispatchers.IO) { onSaveAsCopy(recipe) }
            isSaving = false
            saveTrigger = false
            result.onSuccess { savedCopy ->
                onClose(savedCopy)
            }.onFailure { err ->
                saveError = err.message ?: "Failed to save edited copy."
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0A0E14),
        contentColor = Color(0xFFE8EDF4),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF141A22))
                    .padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                    modifier = Modifier.weight(1f),
                ) {
                    OutlinedButton(
                        enabled = !isSaving,
                        onClick = { onClose(null) },
                    ) {
                        Text("Cancel", color = Color(0xFFE8EDF4))
                    }
                    Column {
                        Text(
                            text = "Edit: ${item.record.fileName}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFE8EDF4),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val dimLabel = orientedPreview?.let {
                            val norm = recipe.transform.cropRect.normalized()
                            val w = (it.width * norm.width).roundToInt()
                            val h = (it.height * norm.height).roundToInt()
                            "Preview ${w}x${h} (non-destructive copy)"
                        } ?: "Loading image..."
                        Text(
                            text = dimLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF93A0B1),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    OutlinedButton(
                        enabled = !isSaving && history.canUndo,
                        onClick = { history = history.undo() },
                    ) {
                        Text("Undo", color = Color(0xFFE8EDF4))
                    }
                    OutlinedButton(
                        enabled = !isSaving && history.canRedo,
                        onClick = { history = history.redo() },
                    ) {
                        Text("Redo", color = Color(0xFFE8EDF4))
                    }
                    TextButton(
                        enabled = !isSaving && recipe.hasChanges,
                        onClick = {
                            history = history.reset()
                            activePreset = CropAspectPreset.FREE
                        },
                    ) {
                        Text("Reset", color = Color(0xFFE8EDF4))
                    }
                    Button(
                        enabled = !isSaving && sourceImage != null && recipe.hasChanges,
                        onClick = { saveTrigger = true },
                    ) {
                        Text(if (isSaving) "Saving copy..." else "Save as copy")
                    }
                }
            }

            if (saveError != null) {
                Text(
                    text = saveError.orEmpty(),
                    color = Color(0xFFFFB4AB),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.xs),
                )
            }

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Center interactive crop canvas
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(PhotoSyncSpacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = previewBitmap
                    if (loadError != null) {
                        Text(
                            text = loadError.orEmpty(),
                            color = Color(0xFFFFB4AB),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (bmp == null) {
                        Text(
                            text = "Loading photo...",
                            color = Color(0xFF93A0B1),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        val density = LocalDensity.current
                        val boxWidthPx = with(density) { maxWidth.toPx() }
                        val boxHeightPx = with(density) { maxHeight.toPx() }
                        val scale = min(boxWidthPx / bmp.width.toFloat(), boxHeightPx / bmp.height.toFloat())
                        val dispW = bmp.width * scale
                        val dispH = bmp.height * scale
                        val offsetX = (boxWidthPx - dispW) / 2f
                        val offsetY = (boxHeightPx - dispH) / 2f

                        val isAiPreviewTab = activeTab == EditorToolTab.AI_TOOLS || activeTab == EditorToolTab.GENERATE
                        if (isAiPreviewTab && showAiResultPreview && aiResultPreviewBitmap != null) {
                            Image(
                                bitmap = aiResultPreviewBitmap,
                                contentDescription = "AI output preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (isAiPreviewTab && aiOperation.supportsMask) {
                            InteractiveMarkupPreview(
                                bitmap = bmp,
                                displayedOffset = Offset(offsetX, offsetY),
                                displayedSize = Size(dispW, dispH),
                                markupMode = MarkupToolMode.DRAW,
                                activeColorArgb = 0xAAEC4899.toInt(),
                                brushWidthFraction = aiMaskBrushWidth,
                                persistedStrokes = aiMaskStrokes,
                                onCommitStroke = { points ->
                                    if (points.isNotEmpty()) {
                                        val maskStroke = DrawStrokeLayer(
                                            id = UUID.randomUUID().toString(),
                                            points = points,
                                            colorArgb = 0xAAEC4899.toInt(),
                                            widthFraction = aiMaskBrushWidth,
                                        )
                                        aiMaskStrokes = aiMaskStrokes + maskStroke
                                    }
                                },
                                onTapPlaceAnnotation = {},
                            )
                        } else if (activeTab == EditorToolTab.CROP) {
                            InteractiveCropPreview(
                                bitmap = bmp,
                                cropRect = recipe.transform.cropRect,
                                displayedOffset = Offset(offsetX, offsetY),
                                displayedSize = Size(dispW, dispH),
                                onCropRectChange = { next ->
                                    activePreset = CropAspectPreset.FREE
                                    pushRecipe(
                                        recipe.copy(
                                            transform = recipe.transform.copy(cropRect = next.normalized()),
                                        ),
                                    )
                                },
                            )
                        } else if (activeTab == EditorToolTab.MARKUP) {
                            InteractiveMarkupPreview(
                                bitmap = bmp,
                                displayedOffset = Offset(offsetX, offsetY),
                                displayedSize = Size(dispW, dispH),
                                markupMode = markupMode,
                                activeColorArgb = activeColorArgb,
                                brushWidthFraction = brushWidthFraction,
                                onCommitStroke = { points ->
                                    if (points.isNotEmpty()) {
                                        val layer = DrawStrokeLayer(
                                            id = UUID.randomUUID().toString(),
                                            points = points,
                                            colorArgb = activeColorArgb,
                                            widthFraction = brushWidthFraction,
                                        )
                                        pushRecipe(recipe.copy(strokes = recipe.strokes + layer))
                                    }
                                },
                                onTapPlaceAnnotation = { pt ->
                                    when (markupMode) {
                                        MarkupToolMode.TEXT -> {
                                            val clean = pendingText.trim()
                                            if (clean.isNotEmpty()) {
                                                val textLayer = TextOverlayLayer(
                                                    id = UUID.randomUUID().toString(),
                                                    text = clean,
                                                    x = pt.x,
                                                    y = pt.y,
                                                    colorArgb = activeColorArgb,
                                                    fontScale = textFontScale,
                                                )
                                                pushRecipe(recipe.copy(textOverlays = recipe.textOverlays + textLayer))
                                            }
                                        }
                                        MarkupToolMode.STICKER -> {
                                            val stickerLayer = StickerOverlayLayer(
                                                id = UUID.randomUUID().toString(),
                                                kind = activeStickerKind,
                                                x = pt.x,
                                                y = pt.y,
                                                sizeFraction = stickerSizeFraction,
                                                colorArgb = activeColorArgb,
                                            )
                                            pushRecipe(recipe.copy(stickerOverlays = recipe.stickerOverlays + stickerLayer))
                                        }
                                        MarkupToolMode.DRAW -> Unit
                                    }
                                },
                            )
                        } else {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Edited preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                // Right control rail
                Surface(
                    modifier = Modifier.width(300.dp).fillMaxHeight(),
                    color = Color(0xFF141A22),
                    contentColor = Color(0xFFE8EDF4),
                ) {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(scrollState)
                            .padding(PhotoSyncSpacing.lg),
                        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                    ) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                        ) {
                            EditorToolTab.entries.forEach { tab ->
                                FilterChip(
                                    selected = activeTab == tab,
                                    onClick = {
                                        activeTab = tab
                                        if (tab == EditorToolTab.AI_TOOLS && aiOperation.isGenerativeV5) {
                                            aiOperation = AiOperationType.ENHANCE
                                            aiSubmitError = null
                                        } else if (tab == EditorToolTab.GENERATE && !aiOperation.isGenerativeV5) {
                                            aiOperation = aiCapabilities.supportedOperations.firstOrNull { it.isGenerativeV5 }
                                                ?: AiOperationType.GENERATIVE_ADD
                                            aiSubmitError = null
                                        }
                                    },
                                    label = { Text(tab.label) },
                                )
                            }
                        }

                        when (activeTab) {
                            EditorToolTab.CROP -> {
                                CropControlsPanel(
                                    transform = recipe.transform,
                                    activePreset = activePreset,
                                    previewWidth = orientedPreview?.width,
                                    previewHeight = orientedPreview?.height,
                                    onTransformChange = { next -> pushRecipe(recipe.copy(transform = next)) },
                                    onSelectPreset = { preset, fitted ->
                                        activePreset = preset
                                        pushRecipe(recipe.copy(transform = recipe.transform.copy(cropRect = fitted)))
                                    },
                                )
                            }
                            EditorToolTab.ADJUST -> {
                                AdjustmentsControlsPanel(
                                    adjustments = recipe.adjustments,
                                    onAdjustmentsChange = { next ->
                                        pushRecipe(recipe.copy(adjustments = next.clamped()))
                                    },
                                )
                            }
                            EditorToolTab.FILTERS -> {
                                FiltersControlsPanel(
                                    activePreset = recipe.filterPreset,
                                    thumbnails = filterThumbnails,
                                    onSelectFilter = { preset ->
                                        pushRecipe(recipe.copy(filterPreset = preset))
                                    },
                                )
                            }
                            EditorToolTab.MARKUP -> {
                                MarkupControlsPanel(
                                    markupMode = markupMode,
                                    onSelectMode = { markupMode = it },
                                    activeColorArgb = activeColorArgb,
                                    onSelectColor = { activeColorArgb = it },
                                    brushWidthFraction = brushWidthFraction,
                                    onBrushWidthChange = { brushWidthFraction = it },
                                    pendingText = pendingText,
                                    onPendingTextChange = { pendingText = it },
                                    textFontScale = textFontScale,
                                    onTextFontScaleChange = { textFontScale = it },
                                    activeStickerKind = activeStickerKind,
                                    onSelectStickerKind = { activeStickerKind = it },
                                    stickerSizeFraction = stickerSizeFraction,
                                    onStickerSizeChange = { stickerSizeFraction = it },
                                    onAddCenteredText = {
                                        val clean = pendingText.trim()
                                        if (clean.isNotEmpty()) {
                                            pushRecipe(
                                                recipe.copy(
                                                    textOverlays = recipe.textOverlays + TextOverlayLayer(
                                                        id = UUID.randomUUID().toString(),
                                                        text = clean,
                                                        x = 0.5f,
                                                        y = 0.5f,
                                                        colorArgb = activeColorArgb,
                                                        fontScale = textFontScale,
                                                    ),
                                                ),
                                            )
                                        }
                                    },
                                    onAddCenteredSticker = {
                                        pushRecipe(
                                            recipe.copy(
                                                stickerOverlays = recipe.stickerOverlays + StickerOverlayLayer(
                                                    id = UUID.randomUUID().toString(),
                                                    kind = activeStickerKind,
                                                    x = 0.5f,
                                                    y = 0.5f,
                                                    sizeFraction = stickerSizeFraction,
                                                    colorArgb = activeColorArgb,
                                                ),
                                            ),
                                        )
                                    },
                                    hasMarkup = recipe.strokes.isNotEmpty() ||
                                        recipe.textOverlays.isNotEmpty() ||
                                        recipe.stickerOverlays.isNotEmpty(),
                                    onClearMarkup = {
                                        pushRecipe(
                                            recipe.copy(
                                                strokes = emptyList(),
                                                textOverlays = emptyList(),
                                                stickerOverlays = emptyList(),
                                            ),
                                        )
                                    },
                                )
                            }
                            EditorToolTab.AI_TOOLS, EditorToolTab.GENERATE -> {
                                AiToolsControlsPanel(
                                    showGenerativeV5 = activeTab == EditorToolTab.GENERATE,
                                    capabilities = aiCapabilities,
                                    selectedOp = aiOperation,
                                    onSelectOp = { op ->
                                        aiOperation = op
                                        aiSubmitError = null
                                    },
                                    intensity = aiIntensity,
                                    onIntensityChange = { aiIntensity = it },
                                    maskStrokeCount = aiMaskStrokes.size,
                                    maskBrushWidth = aiMaskBrushWidth,
                                    onMaskBrushWidthChange = { aiMaskBrushWidth = it },
                                    onClearMask = { aiMaskStrokes = emptyList() },
                                    backdropOption = aiBackdropOption,
                                    onBackdropChange = { aiBackdropOption = it },
                                    prompt = aiPrompt,
                                    onPromptChange = { aiPrompt = it },
                                    expandDirection = aiExpandDirection,
                                    onExpandDirectionChange = { aiExpandDirection = it },
                                    stylePreset = aiStylePreset,
                                    onStylePresetChange = { aiStylePreset = it },
                                    activeJob = activeAiSnapshot,
                                    submitError = aiSubmitError,
                                    hasAiResult = aiResultBytes != null,
                                    showingResult = showAiResultPreview,
                                    onToggleShowingResult = { showAiResultPreview = !showAiResultPreview },
                                    onRunAi = { aiTriggerRun = true },
                                    onCancelAi = {
                                        activeAiSnapshot?.jobId?.let { aiWorkerManager?.cancel(it) }
                                    },
                                    canSaveAiCopy = onSaveAiCopy != null && aiResultBytes != null && !isSaving,
                                    onSaveAiCopy = { saveAiTrigger = true },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiToolsControlsPanel(
    showGenerativeV5: Boolean,
    capabilities: AiCapabilitiesResponse,
    selectedOp: AiOperationType,
    onSelectOp: (AiOperationType) -> Unit,
    intensity: Float,
    onIntensityChange: (Float) -> Unit,
    maskStrokeCount: Int,
    maskBrushWidth: Float,
    onMaskBrushWidthChange: (Float) -> Unit,
    onClearMask: () -> Unit,
    backdropOption: String,
    onBackdropChange: (String) -> Unit,
    prompt: String,
    onPromptChange: (String) -> Unit,
    expandDirection: AiExpandDirection,
    onExpandDirectionChange: (AiExpandDirection) -> Unit,
    stylePreset: String,
    onStylePresetChange: (String) -> Unit,
    activeJob: com.photosync.desktop.ai.AiJobSnapshot?,
    submitError: String?,
    hasAiResult: Boolean,
    showingResult: Boolean,
    onToggleShowingResult: () -> Unit,
    onRunAi: () -> Unit,
    onCancelAi: () -> Unit,
    canSaveAiCopy: Boolean,
    onSaveAiCopy: () -> Unit,
) {
    val isRunning = activeJob != null && !activeJob.status.isTerminal
    val tabOps = AiOperationType.entries.filter { it.isGenerativeV5 == showGenerativeV5 }
    val supportedSet = capabilities.supportedOperations.toSet()
    val generativeEnabled = !showGenerativeV5 || tabOps.any { it in supportedSet }
    val selectedSupported = selectedOp in supportedSet
    val promptSatisfied = !selectedOp.requiresPrompt ||
        prompt.isNotBlank() ||
        (selectedOp == AiOperationType.STYLE_TRANSFER && stylePreset.isNotBlank())

    Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md)) {
        Text(
            text = if (showGenerativeV5) "Generative AI (${capabilities.backendName})" else "AI Tools (Local PC)",
            style = MaterialTheme.typography.titleMedium,
        )

        if (showGenerativeV5 && !generativeEnabled) {
            Text(
                text = capabilities.unavailableReason
                    ?: "Discrete GPU or Opt-In Cloud AI API required. Enable Opt-In Cloud API in Settings -> Local AI Runtime & GPU.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFB4AB),
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
        ) {
            tabOps.forEach { op ->
                val opSupported = op in supportedSet
                FilterChip(
                    selected = selectedOp == op,
                    enabled = opSupported,
                    onClick = { onSelectOp(op) },
                    label = { Text(op.displayName) },
                )
            }
        }

        if (selectedOp.supportsMask) {
            Text(
                text = when {
                    selectedOp == AiOperationType.GENERATIVE_ADD ->
                        "Paint where to generate new elements ($maskStrokeCount stroke(s))."
                    selectedOp == AiOperationType.GENERATIVE_REPLACE ->
                        "Paint the object or region to replace ($maskStrokeCount stroke(s))."
                    selectedOp.requiresMask ->
                        "Paint directly over the object to erase ($maskStrokeCount stroke(s))."
                    else ->
                        "Optional: paint subject mask ($maskStrokeCount stroke(s)) or leave blank for auto-detection."
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF93A0B1),
            )
            EditorSliderRow(
                label = "Mask brush size ${(maskBrushWidth * 100).roundToInt()}%",
                value = maskBrushWidth,
                range = 0.01f..0.10f,
                onValueChange = onMaskBrushWidthChange,
            )
            if (maskStrokeCount > 0) {
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onClearMask,
                ) {
                    Text("Clear mask ($maskStrokeCount)", color = Color(0xFFE8EDF4))
                }
            }
        }

        if (selectedOp == AiOperationType.EXPAND_CANVAS) {
            Text(text = "Expand direction / ratio", style = MaterialTheme.typography.bodySmall, color = Color(0xFF93A0B1))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
            ) {
                AiExpandDirection.entries.forEach { dir ->
                    val label = when (dir) {
                        AiExpandDirection.ALL -> "All sides"
                        AiExpandDirection.WIDE_16_9 -> "16:9 Wide"
                        AiExpandDirection.TALL_9_16 -> "9:16 Tall"
                        AiExpandDirection.LEFT -> "Left"
                        AiExpandDirection.RIGHT -> "Right"
                        AiExpandDirection.TOP -> "Top"
                        AiExpandDirection.BOTTOM -> "Bottom"
                    }
                    FilterChip(
                        selected = expandDirection == dir,
                        onClick = { onExpandDirectionChange(dir) },
                        label = { Text(label) },
                    )
                }
            }
        }

        if (selectedOp == AiOperationType.STYLE_TRANSFER) {
            Text(text = "Style preset", style = MaterialTheme.typography.bodySmall, color = Color(0xFF93A0B1))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
            ) {
                AI_STYLE_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = stylePreset == preset,
                        onClick = { onStylePresetChange(preset) },
                        label = { Text(preset) },
                    )
                }
            }
        }

        if (selectedOp.requiresPrompt || selectedOp == AiOperationType.EXPAND_CANVAS) {
            OutlinedTextField(
                value = prompt,
                onValueChange = onPromptChange,
                modifier = Modifier.fillMaxWidth(),
                label = {
                    Text(
                        if (selectedOp == AiOperationType.EXPAND_CANVAS) {
                            "Edge fill hint (optional)"
                        } else if (selectedOp == AiOperationType.STYLE_TRANSFER) {
                            "Custom style prompt (optional)"
                        } else {
                            "Prompt"
                        },
                    )
                },
                placeholder = {
                    Text(
                        when (selectedOp) {
                            AiOperationType.GENERATIVE_ADD -> "e.g. warm glowing table lamp"
                            AiOperationType.GENERATIVE_REPLACE -> "e.g. autumn forest foliage"
                            AiOperationType.SKY_REPLACE -> "e.g. golden sunset clouds"
                            AiOperationType.STYLE_TRANSFER -> "e.g. neon cyberpunk rain"
                            AiOperationType.PROMPT_EDIT -> "e.g. warm golden hour contrast"
                            AiOperationType.EXPAND_CANVAS -> "e.g. seamless studio backdrop"
                            else -> "Describe desired edit"
                        },
                    )
                },
                singleLine = false,
                maxLines = 3,
            )
        }

        if (selectedOp == AiOperationType.REMOVE_BACKGROUND) {
            Text(text = "Backdrop", style = MaterialTheme.typography.bodySmall, color = Color(0xFF93A0B1))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
            ) {
                AI_BACKDROP_OPTIONS.forEach { option ->
                    FilterChip(
                        selected = backdropOption == option,
                        onClick = { onBackdropChange(option) },
                        label = { Text(option) },
                    )
                }
            }
        }

        if (selectedOp.supportsIntensity) {
            EditorSliderRow(
                label = "Strength ${(intensity * 100).roundToInt()}%",
                value = intensity,
                range = 0.1f..1f,
                onValueChange = onIntensityChange,
            )
        }

        Button(
            modifier = Modifier.fillMaxWidth(),
            enabled = !isRunning && selectedSupported && (!selectedOp.requiresMask || maskStrokeCount > 0) && promptSatisfied,
            onClick = onRunAi,
        ) {
            Text(if (isRunning) "Processing..." else "Run ${selectedOp.displayName}")
        }

        if (activeJob != null) {
            Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs)) {
                Text(
                    text = activeJob.statusMessage ?: activeJob.status.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (activeJob.status == AiRemoteJobStatus.FAILED) Color(0xFFFFB4AB) else Color(0xFFE8EDF4),
                )
                if (isRunning) {
                    LinearProgressIndicator(
                        progress = { (activeJob.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onCancelAi,
                    ) {
                        Text("Cancel job", color = Color(0xFFFFB4AB))
                    }
                }
            }
        }

        if (!submitError.isNullOrBlank()) {
            Text(
                text = submitError,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFB4AB),
            )
        }

        if (hasAiResult) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    onClick = onToggleShowingResult,
                ) {
                    Text(if (showingResult) "Show Original" else "Show AI Result", color = Color(0xFFE8EDF4))
                }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = canSaveAiCopy,
                    onClick = onSaveAiCopy,
                ) {
                    Text("Save AI copy")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CropControlsPanel(
    transform: PhotoTransformState,
    activePreset: CropAspectPreset,
    previewWidth: Int?,
    previewHeight: Int?,
    onTransformChange: (PhotoTransformState) -> Unit,
    onSelectPreset: (CropAspectPreset, CropRect) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg)) {
        Text(
            text = "Rotate & Flip",
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
        ) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { onTransformChange(transform.rotateLeft90()) },
            ) {
                Text("Rotate -90°", color = Color(0xFFE8EDF4))
            }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { onTransformChange(transform.rotateRight90()) },
            ) {
                Text("Rotate +90°", color = Color(0xFFE8EDF4))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
        ) {
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { onTransformChange(transform.toggleFlipHorizontal()) },
            ) {
                Text(
                    text = if (transform.flipHorizontal) "Flipped H" else "Flip H",
                    color = if (transform.flipHorizontal) MaterialTheme.colorScheme.primary else Color(0xFFE8EDF4),
                )
            }
            OutlinedButton(
                modifier = Modifier.weight(1f),
                onClick = { onTransformChange(transform.toggleFlipVertical()) },
            ) {
                Text(
                    text = if (transform.flipVertical) "Flipped V" else "Flip V",
                    color = if (transform.flipVertical) MaterialTheme.colorScheme.primary else Color(0xFFE8EDF4),
                )
            }
        }

        Text(
            text = "Crop Aspect Preset",
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
        ) {
            CropAspectPreset.entries.forEach { preset ->
                FilterChip(
                    selected = activePreset == preset,
                    onClick = {
                        val fitted = if (previewWidth != null && previewHeight != null) {
                            CropRect.centeredForAspectRatio(preset.ratio, previewWidth, previewHeight)
                        } else {
                            CropRect.FULL
                        }
                        onSelectPreset(preset, fitted)
                    },
                    label = { Text(preset.label) },
                )
            }
        }

        Text(
            text = "Fine-tune Crop Bounds",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        EditorSliderRow(
            label = "Left ${(transform.cropRect.left * 100).roundToInt()}%",
            value = transform.cropRect.left,
            range = 0f..1f,
            onValueChange = { v -> onTransformChange(transform.copy(cropRect = transform.cropRect.copy(left = v).normalized())) },
        )
        EditorSliderRow(
            label = "Right ${(transform.cropRect.right * 100).roundToInt()}%",
            value = transform.cropRect.right,
            range = 0f..1f,
            onValueChange = { v -> onTransformChange(transform.copy(cropRect = transform.cropRect.copy(right = v).normalized())) },
        )
        EditorSliderRow(
            label = "Top ${(transform.cropRect.top * 100).roundToInt()}%",
            value = transform.cropRect.top,
            range = 0f..1f,
            onValueChange = { v -> onTransformChange(transform.copy(cropRect = transform.cropRect.copy(top = v).normalized())) },
        )
        EditorSliderRow(
            label = "Bottom ${(transform.cropRect.bottom * 100).roundToInt()}%",
            value = transform.cropRect.bottom,
            range = 0f..1f,
            onValueChange = { v -> onTransformChange(transform.copy(cropRect = transform.cropRect.copy(bottom = v).normalized())) },
        )

        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = { onSelectPreset(CropAspectPreset.FREE, CropRect.FULL) },
        ) {
            Text("Reset crop", color = Color(0xFFE8EDF4))
        }
    }
}

@Composable
private fun AdjustmentsControlsPanel(
    adjustments: ColorAdjustments,
    onAdjustmentsChange: (ColorAdjustments) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md)) {
        Text(
            text = "Color Adjustments",
            style = MaterialTheme.typography.titleMedium,
        )
        EditorSliderRow(
            label = "Brightness ${formatSignedPercent(adjustments.brightness)}",
            value = adjustments.brightness,
            range = -1f..1f,
            onValueChange = { onAdjustmentsChange(adjustments.copy(brightness = it)) },
        )
        EditorSliderRow(
            label = "Contrast ${formatSignedPercent(adjustments.contrast)}",
            value = adjustments.contrast,
            range = -1f..1f,
            onValueChange = { onAdjustmentsChange(adjustments.copy(contrast = it)) },
        )
        EditorSliderRow(
            label = "Saturation ${formatSignedPercent(adjustments.saturation)}",
            value = adjustments.saturation,
            range = -1f..1f,
            onValueChange = { onAdjustmentsChange(adjustments.copy(saturation = it)) },
        )
        EditorSliderRow(
            label = "Warmth ${formatSignedPercent(adjustments.warmth)}",
            value = adjustments.warmth,
            range = -1f..1f,
            onValueChange = { onAdjustmentsChange(adjustments.copy(warmth = it)) },
        )
        Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = adjustments.hasAdjustments,
            onClick = { onAdjustmentsChange(ColorAdjustments()) },
        ) {
            Text("Reset adjustments", color = Color(0xFFE8EDF4))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersControlsPanel(
    activePreset: PhotoFilterPreset,
    thumbnails: Map<PhotoFilterPreset, ImageBitmap>,
    onSelectFilter: (PhotoFilterPreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md)) {
        Text(
            text = "Preset Filters",
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
        ) {
            PhotoFilterPreset.entries.forEach { preset ->
                val selected = preset == activePreset
                val shape = RoundedCornerShape(PhotoSyncRadiusTokens.THUMBNAIL.dp)
                Column(
                    modifier = Modifier
                        .width(120.dp)
                        .clip(shape)
                        .background(Color(0xFF1C2430))
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color(0x33FFFFFF),
                            shape = shape,
                        )
                        .clickable { onSelectFilter(preset) }
                        .padding(PhotoSyncSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val thumb = thumbnails[preset]
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF0A0E14)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb,
                                contentDescription = preset.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFFE8EDF4),
                    )
                }
            }
        }
    }
}

private fun formatSignedPercent(value: Float): String {
    val pct = (value * 100f).roundToInt()
    return if (pct > 0) "+$pct" else "$pct"
}

@Composable
private fun EditorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF93A0B1),
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
        )
    }
}

@Composable
private fun InteractiveCropPreview(
    bitmap: ImageBitmap,
    cropRect: CropRect,
    displayedOffset: Offset,
    displayedSize: Size,
    onCropRectChange: (CropRect) -> Unit,
) {
    var currentCrop by remember(cropRect) { mutableStateOf(cropRect) }
    var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            bitmap = bitmap,
            contentDescription = "Edit preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(displayedOffset, displayedSize) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val rectLeft = displayedOffset.x + currentCrop.left * displayedSize.width
                            val rectTop = displayedOffset.y + currentCrop.top * displayedSize.height
                            val rectRight = displayedOffset.x + currentCrop.right * displayedSize.width
                            val rectBottom = displayedOffset.y + currentCrop.bottom * displayedSize.height
                            val tol = 28f
                            activeHandle = when {
                                (start - Offset(rectLeft, rectTop)).getDistance() <= tol -> CropDragHandle.TOP_LEFT
                                (start - Offset(rectRight, rectTop)).getDistance() <= tol -> CropDragHandle.TOP_RIGHT
                                (start - Offset(rectLeft, rectBottom)).getDistance() <= tol -> CropDragHandle.BOTTOM_LEFT
                                (start - Offset(rectRight, rectBottom)).getDistance() <= tol -> CropDragHandle.BOTTOM_RIGHT
                                start.x in rectLeft..rectRight && start.y in rectTop..rectBottom -> CropDragHandle.MOVE
                                else -> CropDragHandle.NONE
                            }
                        },
                        onDragEnd = { activeHandle = CropDragHandle.NONE },
                        onDragCancel = { activeHandle = CropDragHandle.NONE },
                        onDrag = { change, dragAmount ->
                            if (displayedSize.width <= 1f || displayedSize.height <= 1f) return@detectDragGestures
                            change.consume()
                            val dx = dragAmount.x / displayedSize.width
                            val dy = dragAmount.y / displayedSize.height
                            val next = when (activeHandle) {
                                CropDragHandle.NONE -> currentCrop
                                CropDragHandle.MOVE -> {
                                    val w = currentCrop.width
                                    val h = currentCrop.height
                                    val nl = (currentCrop.left + dx).coerceIn(0f, 1f - w)
                                    val nt = (currentCrop.top + dy).coerceIn(0f, 1f - h)
                                    CropRect(nl, nt, nl + w, nt + h)
                                }
                                CropDragHandle.TOP_LEFT -> currentCrop.copy(
                                    left = currentCrop.left + dx,
                                    top = currentCrop.top + dy,
                                ).normalized()
                                CropDragHandle.TOP_RIGHT -> currentCrop.copy(
                                    right = currentCrop.right + dx,
                                    top = currentCrop.top + dy,
                                ).normalized()
                                CropDragHandle.BOTTOM_LEFT -> currentCrop.copy(
                                    left = currentCrop.left + dx,
                                    bottom = currentCrop.bottom + dy,
                                ).normalized()
                                CropDragHandle.BOTTOM_RIGHT -> currentCrop.copy(
                                    right = currentCrop.right + dx,
                                    bottom = currentCrop.bottom + dy,
                                ).normalized()
                            }
                            currentCrop = next
                            onCropRectChange(next)
                        },
                    )
                },
        ) {
            val l = displayedOffset.x + currentCrop.left * displayedSize.width
            val t = displayedOffset.y + currentCrop.top * displayedSize.height
            val r = displayedOffset.x + currentCrop.right * displayedSize.width
            val b = displayedOffset.y + currentCrop.bottom * displayedSize.height
            val scrim = Color.Black.copy(alpha = 0.55f)

            // Darken outside crop box
            drawRect(scrim, topLeft = displayedOffset, size = Size(displayedSize.width, (t - displayedOffset.y).coerceAtLeast(0f)))
            drawRect(scrim, topLeft = Offset(displayedOffset.x, b), size = Size(displayedSize.width, (displayedOffset.y + displayedSize.height - b).coerceAtLeast(0f)))
            drawRect(scrim, topLeft = Offset(displayedOffset.x, t), size = Size((l - displayedOffset.x).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))
            drawRect(scrim, topLeft = Offset(r, t), size = Size((displayedOffset.x + displayedSize.width - r).coerceAtLeast(0f), (b - t).coerceAtLeast(0f)))

            // Crop outline + rule-of-thirds guides + corner handles
            val cropW = (r - l).coerceAtLeast(1f)
            val cropH = (b - t).coerceAtLeast(1f)
            drawRect(Color.White, topLeft = Offset(l, t), size = Size(cropW, cropH), style = Stroke(width = 2f))
            for (k in 1..2) {
                val gx = l + cropW * (k / 3f)
                val gy = t + cropH * (k / 3f)
                drawLine(Color.White.copy(alpha = 0.4f), Offset(gx, t), Offset(gx, b), strokeWidth = 1f)
                drawLine(Color.White.copy(alpha = 0.4f), Offset(l, gy), Offset(r, gy), strokeWidth = 1f)
            }
            listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { corner ->
                drawCircle(Color.White, radius = 7f, center = corner)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarkupControlsPanel(
    markupMode: MarkupToolMode,
    onSelectMode: (MarkupToolMode) -> Unit,
    activeColorArgb: Int,
    onSelectColor: (Int) -> Unit,
    brushWidthFraction: Float,
    onBrushWidthChange: (Float) -> Unit,
    pendingText: String,
    onPendingTextChange: (String) -> Unit,
    textFontScale: Float,
    onTextFontScaleChange: (Float) -> Unit,
    activeStickerKind: StickerKind,
    onSelectStickerKind: (StickerKind) -> Unit,
    stickerSizeFraction: Float,
    onStickerSizeChange: (Float) -> Unit,
    onAddCenteredText: () -> Unit,
    onAddCenteredSticker: () -> Unit,
    hasMarkup: Boolean,
    onClearMarkup: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md)) {
        Text(text = "Markup Tools", style = MaterialTheme.typography.titleMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs)) {
            MarkupToolMode.entries.forEach { mode ->
                FilterChip(
                    selected = markupMode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.label) },
                )
            }
        }

        Text(text = "Color", style = MaterialTheme.typography.bodySmall, color = Color(0xFF93A0B1))
        Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
            MARKUP_COLOR_SWATCHES.forEach { (_, argb) ->
                val selected = activeColorArgb == argb
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color(0x55FFFFFF),
                            shape = CircleShape,
                        )
                        .clickable { onSelectColor(argb) },
                )
            }
        }

        when (markupMode) {
            MarkupToolMode.DRAW -> {
                Text(
                    text = "Drag on the photo to draw freehand strokes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF93A0B1),
                )
                EditorSliderRow(
                    label = "Brush thickness ${(brushWidthFraction * 1000).roundToInt()} px/k",
                    value = brushWidthFraction,
                    range = 0.004f..0.030f,
                    onValueChange = onBrushWidthChange,
                )
            }
            MarkupToolMode.TEXT -> {
                OutlinedTextField(
                    value = pendingText,
                    onValueChange = onPendingTextChange,
                    label = { Text("Label text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                EditorSliderRow(
                    label = "Text size ${(textFontScale * 100).roundToInt()}%",
                    value = textFontScale,
                    range = 0.5f..2.2f,
                    onValueChange = onTextFontScaleChange,
                )
                Text(
                    text = "Click on the photo to place text, or center it:",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF93A0B1),
                )
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = pendingText.trim().isNotEmpty(),
                    onClick = onAddCenteredText,
                ) {
                    Text("Place text centered", color = Color(0xFFE8EDF4))
                }
            }
            MarkupToolMode.STICKER -> {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                ) {
                    StickerKind.entries.forEach { kind ->
                        FilterChip(
                            selected = activeStickerKind == kind,
                            onClick = { onSelectStickerKind(kind) },
                            label = { Text(kind.label) },
                        )
                    }
                }
                EditorSliderRow(
                    label = "Sticker size ${(stickerSizeFraction * 100).roundToInt()}%",
                    value = stickerSizeFraction,
                    range = 0.06f..0.28f,
                    onValueChange = onStickerSizeChange,
                )
                Text(
                    text = "Click anywhere on the photo to stamp sticker:",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF93A0B1),
                )
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onAddCenteredSticker,
                ) {
                    Text("Stamp ${activeStickerKind.label} centered", color = Color(0xFFE8EDF4))
                }
            }
        }

        if (hasMarkup) {
            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = onClearMarkup,
            ) {
                Text("Clear all markup", color = Color(0xFFFFB4AB))
            }
        }
    }
}

@Composable
private fun InteractiveMarkupPreview(
    bitmap: ImageBitmap,
    displayedOffset: Offset,
    displayedSize: Size,
    markupMode: MarkupToolMode,
    activeColorArgb: Int,
    brushWidthFraction: Float,
    persistedStrokes: List<DrawStrokeLayer> = emptyList(),
    onCommitStroke: (List<NormalizedPoint>) -> Unit,
    onTapPlaceAnnotation: (NormalizedPoint) -> Unit,
) {
    var livePoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }

    val toNormalized: (Offset) -> NormalizedPoint? = { pos ->
        if (displayedSize.width <= 1f || displayedSize.height <= 1f) {
            null
        } else {
            val nx = ((pos.x - displayedOffset.x) / displayedSize.width).coerceIn(0f, 1f)
            val ny = ((pos.y - displayedOffset.y) / displayedSize.height).coerceIn(0f, 1f)
            NormalizedPoint(nx, ny)
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            bitmap = bitmap,
            contentDescription = "Markup preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(markupMode, displayedOffset, displayedSize) {
                    if (markupMode == MarkupToolMode.DRAW) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                livePoints = listOfNotNull(toNormalized(offset))
                            },
                            onDragEnd = {
                                if (livePoints.isNotEmpty()) {
                                    onCommitStroke(livePoints)
                                    livePoints = emptyList()
                                }
                            },
                            onDragCancel = { livePoints = emptyList() },
                            onDrag = { change, _ ->
                                change.consume()
                                val pt = toNormalized(change.position) ?: return@detectDragGestures
                                livePoints = livePoints + pt
                            },
                        )
                    } else {
                        detectTapGestures { offset ->
                            val pt = toNormalized(offset) ?: return@detectTapGestures
                            onTapPlaceAnnotation(pt)
                        }
                    }
                },
        ) {
            val renderStroke: (List<NormalizedPoint>, Color, Float) -> Unit = { pts, strokeColor, widthFrac ->
                if (pts.size >= 2) {
                    val strokePath = Path().apply {
                        val p0 = pts.first()
                        moveTo(
                            displayedOffset.x + p0.x * displayedSize.width,
                            displayedOffset.y + p0.y * displayedSize.height,
                        )
                        for (i in 1 until pts.size) {
                            val pi = pts[i]
                            lineTo(
                                displayedOffset.x + pi.x * displayedSize.width,
                                displayedOffset.y + pi.y * displayedSize.height,
                            )
                        }
                    }
                    val strokePx = (widthFrac * min(displayedSize.width, displayedSize.height)).coerceAtLeast(3f)
                    drawPath(
                        path = strokePath,
                        color = strokeColor,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
            persistedStrokes.forEach { layer ->
                renderStroke(layer.points, Color(layer.colorArgb), layer.widthFraction)
            }
            renderStroke(livePoints, Color(activeColorArgb), brushWidthFraction)
        }
    }
}
