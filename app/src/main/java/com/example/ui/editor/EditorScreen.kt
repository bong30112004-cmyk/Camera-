package com.example.ui.editor

import android.graphics.Bitmap
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AdjustTool
import com.example.model.CropAspectOption
import com.example.model.EditAdjustmentState
import com.example.model.IosFilterPreset
import com.example.model.NormalizedRect
import com.example.processing.FilterMath
import com.example.ui.theme.ControlDeckSurface
import com.example.ui.theme.ElevatedPillSurface
import com.example.ui.theme.IosAmber
import com.example.ui.theme.IosAmberContainer
import com.example.ui.theme.MutedGray
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SilverText
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.SubtleBorder
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    initialUri: Uri?,
    viewModel: EditorViewModel,
    onNavigateBack: () -> Unit,
    onPhotoSaved: (Uri) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val view = LocalView.current

    LaunchedEffect(initialUri) {
        if (initialUri != null) {
            viewModel.loadPhoto(initialUri)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadPhoto(uri)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val savedMsg = stringResource(R.string.editor_saved_toast)
    val errorMsg = stringResource(R.string.editor_save_error)

    fun haptic() {
        if (uiState.hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Editor Action Bar
            EditorTopBar(
                hasPhoto = uiState.sourceUri != null,
                canUndo = uiState.canUndo,
                canRedo = uiState.canRedo,
                hasChanges = uiState.adjustment.hasAnyChanges,
                isSaving = uiState.isSaving,
                isComparing = uiState.isComparingOriginal,
                onBack = onNavigateBack,
                onUndo = {
                    haptic()
                    viewModel.undo()
                },
                onRedo = {
                    haptic()
                    viewModel.redo()
                },
                onToggleCompare = {
                    haptic()
                    viewModel.setComparingOriginal(!uiState.isComparingOriginal)
                },
                onReset = {
                    haptic()
                    viewModel.resetAll()
                },
                onPickAnother = {
                    haptic()
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onSave = {
                    haptic()
                    viewModel.saveEditedPhoto(savedMsg, errorMsg, onPhotoSaved)
                }
            )

            // Center Photo Stage
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                when {
                    uiState.isLoading -> {
                        CircularProgressIndicator(color = IosAmber)
                    }
                    uiState.sourceUri == null || uiState.originalPreviewBitmap == null -> {
                        EditorEmptyState(
                            onPickPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    }
                    else -> {
                        EditorPreviewStage(
                            uiState = uiState,
                            onCompareChanged = { viewModel.setComparingOriginal(it) },
                            onCropRectChanging = { rect -> viewModel.updateCropRect(rect) },
                            onCropRectCommitted = { before -> viewModel.commitCropRect(before) }
                        )
                    }
                }
            }

            // Bottom Studio Controls Deck
            if (uiState.sourceUri != null && uiState.originalPreviewBitmap != null) {
                EditorStudioDeck(
                    uiState = uiState,
                    onSelectTab = { tab ->
                        haptic()
                        viewModel.setActiveTab(tab)
                    },
                    onSelectFilter = { preset ->
                        haptic()
                        viewModel.selectFilter(preset)
                    },
                    onIntensityChange = { value -> viewModel.updateFilterIntensity(value) },
                    onSelectAdjustTool = { tool ->
                        haptic()
                        viewModel.selectAdjustTool(tool)
                    },
                    onAdjustValueChange = { value -> viewModel.updateActiveAdjustValue(value) },
                    onSliderFinished = { viewModel.endContinuousEdit() },
                    onRotateLeft = {
                        haptic()
                        viewModel.rotateLeft90()
                    },
                    onFlipH = {
                        haptic()
                        viewModel.toggleFlipHorizontal()
                    },
                    onFlipV = {
                        haptic()
                        viewModel.toggleFlipVertical()
                    },
                    onSelectCropAspect = { aspect ->
                        haptic()
                        viewModel.selectCropAspect(aspect)
                    },
                    onStraightenChange = { deg -> viewModel.updateStraightenDegrees(deg) }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 56.dp)
        )
    }
}

@Composable
private fun EditorTopBar(
    hasPhoto: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    hasChanges: Boolean,
    isSaving: Boolean,
    isComparing: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleCompare: () -> Unit,
    onReset: () -> Unit,
    onPickAnother: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.editor_back_desc),
                    tint = Color.White
                )
            }
            if (hasPhoto) {
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.editor_undo_desc),
                        tint = if (canUndo) Color.White else MutedGray
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.editor_redo_desc),
                        tint = if (canRedo) Color.White else MutedGray
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasPhoto) {
                IconButton(
                    onClick = onToggleCompare,
                    modifier = Modifier.testTag("editor_compare_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Compare,
                        contentDescription = stringResource(R.string.editor_compare_hold),
                        tint = if (isComparing) IosAmber else Color.White
                    )
                }
                IconButton(
                    onClick = onPickAnother,
                    modifier = Modifier.testTag("editor_pick_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = stringResource(R.string.editor_pick_another),
                        tint = SilverText
                    )
                }
                if (hasChanges) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("editor_reset_button")
                    ) {
                        Text(
                            text = stringResource(R.string.editor_reset),
                            color = SilverText,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Button(
                    onClick = onSave,
                    enabled = !isSaving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = IosAmber,
                        contentColor = ObsidianBlack
                    ),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(40.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("editor_save_button")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = ObsidianBlack,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.editor_save),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorPreviewStage(
    uiState: EditorUiState,
    onCompareChanged: (Boolean) -> Unit,
    onCropRectChanging: (NormalizedRect) -> Unit,
    onCropRectCommitted: (EditAdjustmentState) -> Unit
) {
    val bitmapToShow = when {
        uiState.isComparingOriginal -> uiState.originalPreviewBitmap
        uiState.activeTab == EditorTab.CROP -> uiState.uncroppedGradedBitmap ?: uiState.originalPreviewBitmap
        else -> uiState.displayPreviewBitmap ?: uiState.originalPreviewBitmap
    } ?: return

    var zoomScale by remember(uiState.sourceUri, uiState.activeTab) { mutableFloatStateOf(1f) }
    var panOffset by remember(uiState.sourceUri, uiState.activeTab) { mutableStateOf(Offset.Zero) }

    val imageRatio = bitmapToShow.width.toFloat() / bitmapToShow.height.toFloat().coerceAtLeast(1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (uiState.activeTab != EditorTab.CROP) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    onCompareChanged(true)
                                    tryAwaitRelease()
                                    onCompareChanged(false)
                                },
                                onDoubleTap = {
                                    zoomScale = if (zoomScale > 1.2f) 1f else 2f
                                    if (zoomScale == 1f) panOffset = Offset.Zero
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                zoomScale = newScale
                                panOffset = if (newScale > 1.02f) {
                                    panOffset + pan
                                } else {
                                    Offset.Zero
                                }
                            }
                        }
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .aspectRatio(imageRatio)
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            ) {
                Image(
                    bitmap = bitmapToShow.asImageBitmap(),
                    contentDescription = stringResource(R.string.editor_title),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )

                if (uiState.activeTab == EditorTab.CROP && !uiState.isComparingOriginal) {
                    InteractiveCropOverlay(
                        cropRect = uiState.adjustment.cropRect,
                        currentState = uiState.adjustment,
                        onRectChanged = onCropRectChanging,
                        onDragFinished = onCropRectCommitted
                    )
                }
            }
        }

        // Before / After badge
        if (uiState.isComparingOriginal) {
            Surface(
                color = IosAmber,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.editor_original_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianBlack,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        } else if (uiState.activeTab != EditorTab.CROP && uiState.adjustment.hasAnyChanges) {
            Surface(
                color = ObsidianBlack.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.editor_compare_hold),
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverText,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private enum class CropHandle {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE
}

@Composable
private fun InteractiveCropOverlay(
    cropRect: NormalizedRect,
    currentState: EditAdjustmentState,
    onRectChanged: (NormalizedRect) -> Unit,
    onDragFinished: (EditAdjustmentState) -> Unit
) {
    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }
    var dragStartSnapshot by remember { mutableStateOf<EditAdjustmentState?>(null) }
    var latestRect by remember(cropRect) { mutableStateOf(cropRect) }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(currentState.cropAspect) {
                detectDragGestures(
                    onDragStart = { start ->
                        dragStartSnapshot = currentState
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val l = latestRect.left * w
                        val t = latestRect.top * h
                        val r = latestRect.right * w
                        val b = latestRect.bottom * h
                        val hitRadius = 48.dp.toPx()

                        activeHandle = when {
                            (start - Offset(l, t)).getDistance() < hitRadius -> CropHandle.TOP_LEFT
                            (start - Offset(r, t)).getDistance() < hitRadius -> CropHandle.TOP_RIGHT
                            (start - Offset(l, b)).getDistance() < hitRadius -> CropHandle.BOTTOM_LEFT
                            (start - Offset(r, b)).getDistance() < hitRadius -> CropHandle.BOTTOM_RIGHT
                            start.x in l..r && start.y in t..b -> CropHandle.MOVE
                            else -> null
                        }
                    },
                    onDrag = { change, dragAmount ->
                        val handle = activeHandle ?: return@detectDragGestures
                        change.consume()
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val dx = dragAmount.x / w
                        val dy = dragAmount.y / h
                        val minSize = 0.18f

                        val updated = when (handle) {
                            CropHandle.MOVE -> {
                                val rw = latestRect.right - latestRect.left
                                val rh = latestRect.bottom - latestRect.top
                                val nl = (latestRect.left + dx).coerceIn(0f, 1f - rw)
                                val nt = (latestRect.top + dy).coerceIn(0f, 1f - rh)
                                NormalizedRect(nl, nt, nl + rw, nt + rh)
                            }
                            CropHandle.TOP_LEFT -> latestRect.copy(
                                left = (latestRect.left + dx).coerceIn(0f, latestRect.right - minSize),
                                top = (latestRect.top + dy).coerceIn(0f, latestRect.bottom - minSize)
                            )
                            CropHandle.TOP_RIGHT -> latestRect.copy(
                                right = (latestRect.right + dx).coerceIn(latestRect.left + minSize, 1f),
                                top = (latestRect.top + dy).coerceIn(0f, latestRect.bottom - minSize)
                            )
                            CropHandle.BOTTOM_LEFT -> latestRect.copy(
                                left = (latestRect.left + dx).coerceIn(0f, latestRect.right - minSize),
                                bottom = (latestRect.bottom + dy).coerceIn(latestRect.top + minSize, 1f)
                            )
                            CropHandle.BOTTOM_RIGHT -> latestRect.copy(
                                right = (latestRect.right + dx).coerceIn(latestRect.left + minSize, 1f),
                                bottom = (latestRect.bottom + dy).coerceIn(latestRect.top + minSize, 1f)
                            )
                        }
                        latestRect = updated
                        onRectChanged(updated)
                    },
                    onDragEnd = {
                        dragStartSnapshot?.let { onDragFinished(it) }
                        dragStartSnapshot = null
                        activeHandle = null
                    },
                    onDragCancel = {
                        dragStartSnapshot = null
                        activeHandle = null
                    }
                )
            }
    ) {
        val l = cropRect.left * size.width
        val t = cropRect.top * size.height
        val r = cropRect.right * size.width
        val b = cropRect.bottom * size.height
        val cw = r - l
        val ch = b - t

        // Dim outside crop region
        val scrim = ObsidianBlack.copy(alpha = 0.62f)
        drawRect(scrim, Offset.Zero, Size(size.width, t))
        drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(scrim, Offset(0f, t), Size(l, ch))
        drawRect(scrim, Offset(r, t), Size(size.width - r, ch))

        // Crop border
        drawRect(
            color = Color.White,
            topLeft = Offset(l, t),
            size = Size(cw, ch),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Rule of thirds inside crop
        val gridColor = Color.White.copy(alpha = 0.35f)
        val gridStroke = 1.dp.toPx()
        drawLine(gridColor, Offset(l + cw / 3f, t), Offset(l + cw / 3f, b), gridStroke)
        drawLine(gridColor, Offset(l + cw * 2f / 3f, t), Offset(l + cw * 2f / 3f, b), gridStroke)
        drawLine(gridColor, Offset(l, t + ch / 3f), Offset(r, t + ch / 3f), gridStroke)
        drawLine(gridColor, Offset(l, t + ch * 2f / 3f), Offset(r, t + ch * 2f / 3f), gridStroke)

        // Corner Amber L-brackets
        val cornerLen = 18.dp.toPx()
        val cornerStroke = 3.dp.toPx()
        drawLine(IosAmber, Offset(l, t), Offset(l + cornerLen, t), cornerStroke)
        drawLine(IosAmber, Offset(l, t), Offset(l, t + cornerLen), cornerStroke)

        drawLine(IosAmber, Offset(r, t), Offset(r - cornerLen, t), cornerStroke)
        drawLine(IosAmber, Offset(r, t), Offset(r, t + cornerLen), cornerStroke)

        drawLine(IosAmber, Offset(l, b), Offset(l + cornerLen, b), cornerStroke)
        drawLine(IosAmber, Offset(l, b), Offset(l, b - cornerLen), cornerStroke)

        drawLine(IosAmber, Offset(r, b), Offset(r - cornerLen, b), cornerStroke)
        drawLine(IosAmber, Offset(r, b), Offset(r, b - cornerLen), cornerStroke)
    }
}

@Composable
private fun EditorStudioDeck(
    uiState: EditorUiState,
    onSelectTab: (EditorTab) -> Unit,
    onSelectFilter: (IosFilterPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onSelectAdjustTool: (AdjustTool) -> Unit,
    onAdjustValueChange: (Float) -> Unit,
    onSliderFinished: () -> Unit,
    onRotateLeft: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSelectCropAspect: (CropAspectOption) -> Unit,
    onStraightenChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(StudioCharcoal)
            .padding(top = 10.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (uiState.activeTab) {
            EditorTab.FILTERS -> {
                EditorFiltersDeck(
                    thumbBitmap = uiState.filterThumbBitmap,
                    selectedFilter = uiState.adjustment.filterPreset,
                    intensity = uiState.adjustment.filterIntensity,
                    onSelectFilter = onSelectFilter,
                    onIntensityChange = onIntensityChange,
                    onSliderFinished = onSliderFinished
                )
            }
            EditorTab.ADJUST -> {
                EditorAdjustDeck(
                    adjustment = uiState.adjustment,
                    selectedTool = uiState.selectedAdjustTool,
                    onSelectTool = onSelectAdjustTool,
                    onValueChange = onAdjustValueChange,
                    onSliderFinished = onSliderFinished
                )
            }
            EditorTab.CROP -> {
                EditorCropDeck(
                    adjustment = uiState.adjustment,
                    onRotateLeft = onRotateLeft,
                    onFlipH = onFlipH,
                    onFlipV = onFlipV,
                    onSelectAspect = onSelectCropAspect,
                    onStraightenChange = onStraightenChange,
                    onSliderFinished = onSliderFinished
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Studio Tab Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StudioTabItem(
                label = stringResource(R.string.editor_tab_filters),
                icon = Icons.Outlined.Palette,
                selected = uiState.activeTab == EditorTab.FILTERS,
                onClick = { onSelectTab(EditorTab.FILTERS) },
                testTag = "editor_tab_filters"
            )
            StudioTabItem(
                label = stringResource(R.string.editor_tab_adjust),
                icon = Icons.Default.Tune,
                selected = uiState.activeTab == EditorTab.ADJUST,
                onClick = { onSelectTab(EditorTab.ADJUST) },
                testTag = "editor_tab_adjust"
            )
            StudioTabItem(
                label = stringResource(R.string.editor_tab_crop),
                icon = Icons.Default.Crop,
                selected = uiState.activeTab == EditorTab.CROP,
                onClick = { onSelectTab(EditorTab.CROP) },
                testTag = "editor_tab_crop"
            )
        }
    }
}

@Composable
private fun EditorFiltersDeck(
    thumbBitmap: Bitmap?,
    selectedFilter: IosFilterPreset,
    intensity: Float,
    onSelectFilter: (IosFilterPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onSliderFinished: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(IosFilterPreset.entries, key = { it.id }) { preset ->
                val isSelected = selectedFilter == preset
                val uniforms = remember(preset) {
                    FilterMath.fromCameraState(preset, com.example.model.PhotographicStyle.STANDARD, 0f, 0f)
                }
                val matrixFilter = remember(preset) {
                    ColorFilter.colorMatrix(FilterMath.toComposeColorMatrix(uniforms))
                }
                Column(
                    modifier = Modifier
                        .width(70.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectFilter(preset) }
                        .testTag("editor_filter_${preset.id}")
                        .semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ControlDeckSurface)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) IosAmber else SubtleBorder,
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (thumbBitmap != null) {
                            Image(
                                bitmap = thumbBitmap.asImageBitmap(),
                                contentDescription = preset.displayName,
                                contentScale = ContentScale.Crop,
                                colorFilter = if (preset == IosFilterPreset.ORIGINAL) null else matrixFilter,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = preset.shortCode,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = preset.displayName,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSelected) IosAmber else SilverText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (selectedFilter != IosFilterPreset.ORIGINAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.editor_filter_intensity),
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverText,
                    modifier = Modifier.width(76.dp)
                )
                Slider(
                    value = intensity,
                    onValueChange = onIntensityChange,
                    onValueChangeFinished = onSliderFinished,
                    valueRange = 0f..1f,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("editor_filter_intensity_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = IosAmber,
                        activeTrackColor = IosAmber,
                        inactiveTrackColor = ElevatedPillSurface
                    )
                )
                Text(
                    text = "${(intensity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = IosAmber,
                    modifier = Modifier.width(42.dp),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

@Composable
private fun EditorAdjustDeck(
    adjustment: EditAdjustmentState,
    selectedTool: AdjustTool,
    onSelectTool: (AdjustTool) -> Unit,
    onValueChange: (Float) -> Unit,
    onSliderFinished: () -> Unit
) {
    val value = adjustment.valueFor(selectedTool)
    val isPositiveOnly = selectedTool == AdjustTool.SHARPNESS || selectedTool == AdjustTool.VIGNETTE
    val range = if (isPositiveOnly) 0f..1f else -1f..1f

    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(AdjustTool.entries, key = { it.name }) { tool ->
                val isSelected = selectedTool == tool
                val toolVal = adjustment.valueFor(tool)
                val isActive = abs(toolVal) > 0.01f
                Column(
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTool(tool) }
                        .testTag("adjust_tool_${tool.name.lowercase()}")
                        .semantics(mergeDescendants = true) {},
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) IosAmberContainer else ControlDeckSurface)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = when {
                                    isSelected -> IosAmber
                                    isActive -> IosAmber.copy(alpha = 0.65f)
                                    else -> SubtleBorder
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val displayInt = (toolVal * 100f).roundToInt()
                        Text(
                            text = if (isActive) {
                                if (displayInt > 0 && tool != AdjustTool.SHARPNESS && tool != AdjustTool.VIGNETTE) {
                                    "+$displayInt"
                                } else "$displayInt"
                            } else "0",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected || isActive) IosAmber else SilverText
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tool.label,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = if (isSelected) IosAmber else SilverText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedTool.label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.width(86.dp)
            )
            Slider(
                value = value,
                onValueChange = { raw ->
                    // Gentle center magnetic snap at 0 for bipolar sliders
                    val snapped = if (!isPositiveOnly && abs(raw) < 0.03f) 0f else raw
                    onValueChange(snapped)
                },
                onValueChangeFinished = onSliderFinished,
                valueRange = range,
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor_adjust_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = IosAmber,
                    activeTrackColor = IosAmber,
                    inactiveTrackColor = ElevatedPillSurface
                )
            )
            Text(
                text = "${(value * 100).roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = IosAmber,
                modifier = Modifier.width(42.dp),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun EditorCropDeck(
    adjustment: EditAdjustmentState,
    onRotateLeft: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onSelectAspect: (CropAspectOption) -> Unit,
    onStraightenChange: (Float) -> Unit,
    onSliderFinished: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Aspect Ratio Pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CropAspectOption.entries, key = { it.name }) { option ->
                val selected = adjustment.cropAspect == option
                Surface(
                    onClick = { onSelectAspect(option) },
                    color = if (selected) IosAmber else ControlDeckSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("crop_aspect_${option.name.lowercase()}")
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) ObsidianBlack else Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Rotate / Flip + Straighten Slider
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onRotateLeft,
                modifier = Modifier.testTag("crop_rotate_left_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                    contentDescription = stringResource(R.string.editor_rotate_left_desc),
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onFlipH,
                modifier = Modifier.testTag("crop_flip_h_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Flip,
                    contentDescription = stringResource(R.string.editor_flip_h_desc),
                    tint = if (adjustment.flipHorizontal) IosAmber else Color.White
                )
            }
            IconButton(
                onClick = onFlipV,
                modifier = Modifier.testTag("crop_flip_v_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Flip,
                    contentDescription = stringResource(R.string.editor_flip_v_desc),
                    tint = if (adjustment.flipVertical) IosAmber else Color.White,
                    modifier = Modifier.graphicsLayer { rotationZ = 90f }
                )
            }

            Slider(
                value = adjustment.straightenDegrees,
                onValueChange = { raw ->
                    val snapped = if (abs(raw) < 1.2f) 0f else raw
                    onStraightenChange(snapped)
                },
                onValueChangeFinished = onSliderFinished,
                valueRange = -45f..45f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("crop_straighten_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = IosAmber,
                    activeTrackColor = IosAmber,
                    inactiveTrackColor = ElevatedPillSurface
                )
            )
            Text(
                text = "${adjustment.straightenDegrees.roundToInt()}°",
                style = MaterialTheme.typography.labelSmall,
                color = if (abs(adjustment.straightenDegrees) > 0.5f) IosAmber else SilverText,
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun StudioTabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        color = if (selected) IosAmberContainer else Color.Transparent,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .semantics(mergeDescendants = true) {}
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) IosAmber else SilverText,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) IosAmber else SilverText
            )
        }
    }
}

@Composable
private fun EditorEmptyState(onPickPhoto: () -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 360.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(StudioCharcoal)
            .border(1.dp, SubtleBorder, RoundedCornerShape(24.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.PhotoLibrary,
            contentDescription = null,
            tint = IosAmber,
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = stringResource(R.string.editor_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.editor_empty_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = SilverText,
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onPickPhoto,
            colors = ButtonDefaults.buttonColors(containerColor = IosAmber, contentColor = ObsidianBlack),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("editor_empty_pick_button")
        ) {
            Text(text = stringResource(R.string.camera_pick_photo_cta))
        }
    }
}
