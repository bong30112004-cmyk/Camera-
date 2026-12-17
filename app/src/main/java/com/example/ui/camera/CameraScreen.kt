package com.example.ui.camera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import android.graphics.ColorMatrixColorFilter
import android.os.Build
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.camera.CameraController
import com.example.model.AspectRatioOption
import com.example.model.FlashOption
import com.example.model.IosFilterPreset
import com.example.model.PerformanceProfile
import com.example.model.PhotographicStyle
import com.example.model.TimerOption
import com.example.processing.FilterMath
import com.example.ui.theme.ControlDeckSurface
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.ElevatedPillSurface
import com.example.ui.theme.IosAmber
import com.example.ui.theme.IosAmberContainer
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalEmerald
import com.example.ui.theme.SilverText
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.SubtleBorder
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    onOpenEditor: (Uri?) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onOpenEditor(uri)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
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

    val cameraController = remember {
        CameraController(
            context = context.applicationContext,
            onThermalThrottled = { throttled -> viewModel.onThermalChanged(throttled) },
            onGpuFallbackNeeded = { viewModel.onGpuFallbackNeeded() }
        )
    }

    DisposableEffect(Unit) {
        onDispose { cameraController.release() }
    }

    // Keep live shader uniforms synced in real time without rebinding CameraX
    LaunchedEffect(uiState.activeUniforms) {
        cameraController.updateLiveUniforms(uiState.activeUniforms)
    }

    LaunchedEffect(uiState.flashOption) {
        cameraController.setFlashOption(uiState.flashOption)
    }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    // Bind CameraX when permission granted or camera configuration changes
    LaunchedEffect(
        hasCameraPermission,
        uiState.lensFacing,
        uiState.useUltrawide,
        uiState.aspectRatio,
        uiState.performanceProfile,
        uiState.gpuFallbackActive
    ) {
        if (hasCameraPermission) {
            cameraController.bindCamera(
                lifecycleOwner = lifecycleOwner,
                previewView = previewView,
                lensFacing = uiState.lensFacing,
                useUltrawide = uiState.useUltrawide,
                aspectRatio = uiState.aspectRatio,
                flashOption = uiState.flashOption,
                performanceProfile = uiState.performanceProfile,
                onCapabilitiesReady = { caps -> viewModel.onCapabilitiesReady(caps) },
                onZoomChanged = { z -> viewModel.onZoomObserved(z) },
                onBindError = { err -> viewModel.onCameraError(err) }
            )
        }
    }

    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var showFocusReticle by remember { mutableStateOf(false) }

    LaunchedEffect(focusPoint, uiState.evNormalized) {
        if (focusPoint != null) {
            showFocusReticle = true
            delay(3200L)
            showFocusReticle = false
        }
    }

    val flashAlpha = remember { Animatable(0f) }
    LaunchedEffect(uiState.shutterFlashTick) {
        if (uiState.shutterFlashTick > 0) {
            flashAlpha.snapTo(0.85f)
            flashAlpha.animateTo(0f, animationSpec = tween(180))
        }
    }

    val savedMsg = stringResource(R.string.camera_saved_toast)
    val errorMsg = stringResource(R.string.camera_capture_error)

    fun performHaptic() {
        if (uiState.hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        if (!hasCameraPermission) {
            CameraPermissionGate(
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                },
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TopUtilityBar(
                    flashOption = uiState.flashOption,
                    timerOption = uiState.timerOption,
                    aspectRatio = uiState.aspectRatio,
                    showGrid = uiState.showGrid,
                    isThermalThrottled = uiState.isThermalThrottled,
                    onFlashClick = {
                        performHaptic()
                        viewModel.cycleFlash()
                    },
                    onTimerClick = {
                        performHaptic()
                        viewModel.cycleTimer()
                    },
                    onAspectClick = {
                        performHaptic()
                        viewModel.cycleAspectRatio()
                    },
                    onGridClick = {
                        performHaptic()
                        viewModel.toggleGrid()
                    },
                    onSettingsClick = {
                        performHaptic()
                        viewModel.setSettingsSheetVisible(true)
                    }
                )

                // Viewfinder Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.cameraError != null) {
                        CameraUnavailableCard(
                            onPickPhoto = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    } else {
                        val targetAspect = uiState.aspectRatio.ratio
                        val fallbackColorFilter = if (uiState.gpuFallbackActive) {
                            ColorFilter.colorMatrix(FilterMath.toComposeColorMatrix(uiState.activeUniforms))
                        } else null

                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            val containerRatio = if (maxHeight.value > 0f) {
                                maxWidth.value / maxHeight.value
                            } else targetAspect

                            val frameModifier = if (containerRatio > targetAspect) {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(targetAspect)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(targetAspect)
                            }

                            Box(
                                modifier = frameModifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ObsidianBlack)
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, _, zoom, _ ->
                                            if (zoom != 1f) {
                                                val newZoom = (uiState.zoomRatio * zoom).coerceIn(
                                                    uiState.capabilities.minZoom,
                                                    uiState.capabilities.maxZoom
                                                )
                                                cameraController.setZoomRatio(newZoom)
                                            }
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        detectTapGestures { offset ->
                                            performHaptic()
                                            focusPoint = offset
                                            cameraController.tapToFocus(previewView, offset.x, offset.y)
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        detectDragGestures { _, dragAmount ->
                                            if (showFocusReticle) {
                                                val delta = -dragAmount.y / 320f
                                                val nextEv = (uiState.evNormalized + delta).coerceIn(-1f, 1f)
                                                viewModel.updateEvNormalized(nextEv)
                                                cameraController.setExposureCompensationNormalized(nextEv)
                                            }
                                        }
                                    }
                            ) {
                                val fallbackMatrix = if (uiState.gpuFallbackActive) {
                                    FilterMath.toComposeColorMatrix(uiState.activeUniforms)
                                } else null

                                AndroidView(
                                    factory = { previewView },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (fallbackMatrix != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                Modifier.graphicsLayer {
                                                    renderEffect = android.graphics.RenderEffect
                                                        .createColorFilterEffect(
                                                            ColorMatrixColorFilter(fallbackMatrix.values)
                                                        )
                                                        .asComposeRenderEffect()
                                                }
                                            } else Modifier
                                        )
                                )

                                if (uiState.showGrid) {
                                    RuleOfThirdsGrid(modifier = Modifier.fillMaxSize())
                                }

                                // Focus reticle + vertical EV indicator
                                if (showFocusReticle && focusPoint != null) {
                                    FocusAndEvOverlay(
                                        point = focusPoint!!,
                                        evNormalized = uiState.evNormalized
                                    )
                                }

                                // Active Style/Filter pill indicator inside top of viewfinder
                                if (uiState.selectedStyle != PhotographicStyle.STANDARD ||
                                    uiState.selectedFilter != IosFilterPreset.ORIGINAL
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 10.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(ObsidianBlack.copy(alpha = 0.55f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (uiState.selectedStyle != PhotographicStyle.STANDARD) {
                                            Text(
                                                text = uiState.selectedStyle.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = IosAmber
                                            )
                                        }
                                        if (uiState.selectedFilter != IosFilterPreset.ORIGINAL) {
                                            Text(
                                                text = uiState.selectedFilter.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }

                                // Countdown Overlay
                                if (uiState.countdownRemaining > 0) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ObsidianBlack.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = uiState.countdownRemaining.toString(),
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontSize = 72.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = IosAmber
                                        )
                                    }
                                }

                                // Shutter flash feedback
                                if (flashAlpha.value > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(ObsidianBlack.copy(alpha = flashAlpha.value))
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Camera Control Deck
                CameraControlsDeck(
                    uiState = uiState,
                    onSelectZoom = { target ->
                        performHaptic()
                        viewModel.selectZoomPreset(target)
                        if (target >= 0.8f || !uiState.capabilities.hasWideBackLens) {
                            cameraController.setZoomRatio(target)
                        }
                    },
                    onToggleTray = { mode ->
                        performHaptic()
                        viewModel.toggleTrayMode(mode)
                    },
                    onSelectFilter = { preset ->
                        performHaptic()
                        viewModel.selectFilter(preset)
                    },
                    onSelectStyle = { style ->
                        performHaptic()
                        viewModel.selectPhotographicStyle(style)
                    },
                    onUpdateStyleParams = { tone, warmth ->
                        viewModel.updateStyleParams(tone, warmth)
                    },
                    onResetStyle = {
                        performHaptic()
                        viewModel.resetStyleParams()
                    },
                    onShutterClick = {
                        performHaptic()
                        viewModel.triggerCapture {
                            cameraController.capturePhotoBytes(
                                onCaptured = { bytes ->
                                    viewModel.processCapturedBytes(bytes, savedMsg, errorMsg)
                                },
                                onError = {
                                    viewModel.onCaptureFailed(errorMsg)
                                }
                            )
                        }
                    },
                    onOpenLastOrPicker = {
                        performHaptic()
                        val lastUri = uiState.lastCapturedUri
                        if (lastUri != null) {
                            onOpenEditor(lastUri)
                        } else {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    onPickFromGallery = {
                        performHaptic()
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSwitchLens = {
                        performHaptic()
                        viewModel.toggleLensFacing()
                    }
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

        if (uiState.showSettingsSheet) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.setSettingsSheetVisible(false) },
                containerColor = StudioCharcoal,
                contentColor = Color.White
            ) {
                A12PerformanceSettingsSheet(
                    uiState = uiState,
                    onSelectProfile = { profile ->
                        performHaptic()
                        viewModel.setPerformanceProfile(profile)
                    },
                    onToggleGrid = { viewModel.toggleGrid() },
                    onToggleHaptics = { viewModel.setHapticFeedback(it) },
                    onToggleMirror = { viewModel.setMirrorFrontCamera(it) },
                    onClose = { viewModel.setSettingsSheetVisible(false) }
                )
            }
        }
    }
}

@Composable
private fun TopUtilityBar(
    flashOption: FlashOption,
    timerOption: TimerOption,
    aspectRatio: AspectRatioOption,
    showGrid: Boolean,
    isThermalThrottled: Boolean,
    onFlashClick: () -> Unit,
    onTimerClick: () -> Unit,
    onAspectClick: () -> Unit,
    onGridClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onFlashClick,
            modifier = Modifier.testTag("flash_button")
        ) {
            Icon(
                imageVector = when (flashOption) {
                    FlashOption.AUTO -> Icons.Default.FlashAuto
                    FlashOption.ON -> Icons.Default.FlashOn
                    FlashOption.OFF -> Icons.Default.FlashOff
                },
                contentDescription = stringResource(R.string.camera_flash_desc),
                tint = if (flashOption == FlashOption.ON) IosAmber else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        Surface(
            onClick = onTimerClick,
            color = if (timerOption != TimerOption.OFF) IosAmberContainer else Color.Transparent,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("timer_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = stringResource(R.string.camera_timer_desc),
                    tint = if (timerOption != TimerOption.OFF) IosAmber else Color.White,
                    modifier = Modifier.size(18.dp)
                )
                if (timerOption != TimerOption.OFF) {
                    Text(
                        text = timerOption.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = IosAmber
                    )
                }
            }
        }

        Surface(
            onClick = onAspectClick,
            color = ElevatedPillSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("aspect_button")
        ) {
            Text(
                text = aspectRatio.label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }

        IconButton(
            onClick = onGridClick,
            modifier = Modifier.testTag("grid_button")
        ) {
            Icon(
                imageVector = if (showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                contentDescription = stringResource(R.string.camera_grid_desc),
                tint = if (showGrid) IosAmber else SilverText,
                modifier = Modifier.size(21.dp)
            )
        }

        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.testTag("settings_button")
        ) {
            Icon(
                imageVector = Icons.Default.Speed,
                contentDescription = stringResource(R.string.camera_settings_desc),
                tint = if (isThermalThrottled) CoralAlert else Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun RuleOfThirdsGrid(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val lineColor = Color.White.copy(alpha = 0.24f)
        val stroke = 1.dp.toPx()
        val thirdW = size.width / 3f
        val thirdH = size.height / 3f
        drawLine(lineColor, Offset(thirdW, 0f), Offset(thirdW, size.height), stroke)
        drawLine(lineColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), stroke)
        drawLine(lineColor, Offset(0f, thirdH), Offset(size.width, thirdH), stroke)
        drawLine(lineColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), stroke)
    }
}

@Composable
private fun FocusAndEvOverlay(point: Offset, evNormalized: Float) {
    val boxPx = with(LocalDensity.current) { 74.dp.toPx() }
    val scale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = 0.6f),
        label = "focus_scale"
    )
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (point.x - boxPx / 2f).roundToInt(),
                    (point.y - boxPx / 2f).roundToInt()
                )
            }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .border(1.5.dp, IosAmber, RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .background(ObsidianBlack.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.camera_ev_label, evNormalized * 2f),
                    style = MaterialTheme.typography.labelSmall,
                    color = IosAmber
                )
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(48.dp)
                        .background(SilverText.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                ) {
                    val thumbOffset = ((1f - (evNormalized + 1f) / 2f) * 38f).dp
                    Box(
                        modifier = Modifier
                            .offset(y = thumbOffset)
                            .size(10.dp)
                            .align(Alignment.TopCenter)
                            .background(IosAmber, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraControlsDeck(
    uiState: CameraUiState,
    onSelectZoom: (Float) -> Unit,
    onToggleTray: (CameraTrayMode) -> Unit,
    onSelectFilter: (IosFilterPreset) -> Unit,
    onSelectStyle: (PhotographicStyle) -> Unit,
    onUpdateStyleParams: (Float, Float) -> Unit,
    onResetStyle: () -> Unit,
    onShutterClick: () -> Unit,
    onOpenLastOrPicker: () -> Unit,
    onPickFromGallery: () -> Unit,
    onSwitchLens: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.92f), ObsidianBlack)
                )
            )
            .padding(top = 6.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Zoom & Mode Quick Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Zoom pills
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(ControlDeckSurface)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (uiState.lensFacing == CameraSelector.LENS_FACING_BACK &&
                    (uiState.capabilities.hasWideBackLens || uiState.capabilities.minZoom < 0.85f)
                ) {
                    ZoomPill(
                        label = "0.5",
                        selected = uiState.useUltrawide || uiState.zoomRatio < 0.85f,
                        onClick = { onSelectZoom(0.5f) },
                        testTag = "zoom_pill_0_5"
                    )
                }
                ZoomPill(
                    label = if (uiState.zoomRatio in 0.85f..1.8f && !uiState.useUltrawide) {
                        String.format("%.1fx", uiState.zoomRatio)
                    } else "1x",
                    selected = !uiState.useUltrawide && uiState.zoomRatio in 0.85f..1.8f,
                    onClick = { onSelectZoom(1f) },
                    testTag = "zoom_pill_1"
                )
                if (uiState.capabilities.maxZoom >= 2f) {
                    ZoomPill(
                        label = if (uiState.zoomRatio > 1.8f) {
                            String.format("%.1fx", uiState.zoomRatio)
                        } else "2x",
                        selected = !uiState.useUltrawide && uiState.zoomRatio > 1.8f,
                        onClick = { onSelectZoom(2f) },
                        testTag = "zoom_pill_2"
                    )
                }
            }

            // Photographic Styles & Filters Tray Switchers
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TrayToggleChip(
                    label = stringResource(R.string.camera_styles_toggle),
                    icon = Icons.Default.Tune,
                    active = uiState.trayMode == CameraTrayMode.STYLES,
                    highlighted = uiState.selectedStyle != PhotographicStyle.STANDARD,
                    onClick = { onToggleTray(CameraTrayMode.STYLES) },
                    testTag = "styles_toggle_button"
                )
                TrayToggleChip(
                    label = stringResource(R.string.camera_filters_toggle),
                    icon = Icons.Outlined.Palette,
                    active = uiState.trayMode == CameraTrayMode.FILTERS,
                    highlighted = uiState.selectedFilter != IosFilterPreset.ORIGINAL,
                    onClick = { onToggleTray(CameraTrayMode.FILTERS) },
                    testTag = "filters_toggle_button"
                )
            }
        }

        // Expandable Tray: Photographic Styles OR Live iPhone Filters
        AnimatedVisibility(
            visible = uiState.trayMode == CameraTrayMode.FILTERS,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(IosFilterPreset.entries, key = { it.id }) { preset ->
                    FilterPillCard(
                        preset = preset,
                        selected = uiState.selectedFilter == preset,
                        onClick = { onSelectFilter(preset) }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.trayMode == CameraTrayMode.STYLES,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            PhotographicStylesPanel(
                selectedStyle = uiState.selectedStyle,
                tone = uiState.styleTone,
                warmth = uiState.styleWarmth,
                onSelectStyle = onSelectStyle,
                onUpdateParams = onUpdateStyleParams,
                onReset = onResetStyle
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Main Shutter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Last Photo Thumbnail + Quick Picker button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ControlDeckSurface)
                        .border(1.5.dp, SubtleBorder, RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenLastOrPicker)
                        .testTag("gallery_thumb_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (uiState.lastCapturedUri != null) {
                        AsyncImage(
                            model = uiState.lastCapturedUri,
                            contentDescription = stringResource(R.string.camera_open_gallery_desc),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = stringResource(R.string.camera_open_gallery_desc),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier.testTag("camera_photo_picker_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = stringResource(R.string.camera_pick_photo_cta),
                        tint = SilverText,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Center: Iconic iOS Shutter Button
            val shutterInnerScale by animateFloatAsState(
                targetValue = if (uiState.isCapturing) 0.84f else 1f,
                animationSpec = spring(stiffness = 500f),
                label = "shutter_scale"
            )
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .clickable(enabled = !uiState.isCapturing, onClick = onShutterClick)
                    .testTag("shutter_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .graphicsLayer {
                            scaleX = shutterInnerScale
                            scaleY = shutterInnerScale
                        }
                        .clip(CircleShape)
                        .background(if (uiState.countdownRemaining > 0) IosAmber else Color.White)
                )
                if (uiState.isCapturing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(72.dp),
                        color = IosAmber,
                        strokeWidth = 3.dp
                    )
                }
            }

            // Right: Switch Front/Back Camera
            Box(
                modifier = Modifier.width(104.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Surface(
                    onClick = onSwitchLens,
                    shape = CircleShape,
                    color = ControlDeckSurface,
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("switch_lens_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Cameraswitch,
                            contentDescription = stringResource(R.string.camera_switch_lens_desc),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(if (selected) ElevatedPillSurface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) IosAmber else Color.White,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun TrayToggleChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        color = when {
            active -> IosAmber
            highlighted -> IosAmberContainer
            else -> ControlDeckSurface
        },
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .semantics(mergeDescendants = true) {}
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    active -> ObsidianBlack
                    highlighted -> IosAmber
                    else -> Color.White
                },
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    active -> ObsidianBlack
                    highlighted -> IosAmber
                    else -> Color.White
                }
            )
        }
    }
}

@Composable
private fun FilterPillCard(
    preset: IosFilterPreset,
    selected: Boolean,
    onClick: () -> Unit
) {
    val accent = Color(preset.accentHex)
    Column(
        modifier = Modifier
            .width(66.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("filter_item_${preset.id}")
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.linearGradient(
                        colors = if (preset.monochrome > 0.5f) {
                            listOf(Color(0xFFE5E5EA), Color(0xFF48484A), Color(0xFF1C1C1E))
                        } else {
                            listOf(
                                accent.copy(alpha = 0.85f),
                                Color(0xFF2C2C2E),
                                accent.copy(alpha = 0.35f)
                            )
                        }
                    )
                )
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) IosAmber else SubtleBorder,
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = preset.shortCode,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = preset.displayName,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) IosAmber else SilverText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PhotographicStylesPanel(
    selectedStyle: PhotographicStyle,
    tone: Float,
    warmth: Float,
    onSelectStyle: (PhotographicStyle) -> Unit,
    onUpdateParams: (Float, Float) -> Unit,
    onReset: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ControlDeckSurface)
            .padding(12.dp)
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(PhotographicStyle.entries, key = { it.id }) { style ->
                val isSelected = selectedStyle == style
                Surface(
                    onClick = { onSelectStyle(style) },
                    color = if (isSelected) IosAmber else ElevatedPillSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("style_item_${style.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = style.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) ObsidianBlack else Color.White
                        )
                        Text(
                            text = style.subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = if (isSelected) ObsidianBlack.copy(alpha = 0.75f) else SilverText
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.camera_tone_label),
                style = MaterialTheme.typography.bodySmall,
                color = SilverText,
                modifier = Modifier.width(64.dp)
            )
            Slider(
                value = tone,
                onValueChange = { onUpdateParams(it, warmth) },
                valueRange = -1f..1f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("style_tone_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = IosAmber,
                    activeTrackColor = IosAmber,
                    inactiveTrackColor = ElevatedPillSurface
                )
            )
            Text(
                text = "${(tone * 100).roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = IosAmber,
                modifier = Modifier.width(36.dp),
                textAlign = TextAlign.End
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.camera_warmth_label),
                style = MaterialTheme.typography.bodySmall,
                color = SilverText,
                modifier = Modifier.width(64.dp)
            )
            Slider(
                value = warmth,
                onValueChange = { onUpdateParams(tone, it) },
                valueRange = -1f..1f,
                modifier = Modifier
                    .weight(1f)
                    .testTag("style_warmth_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = IosAmber,
                    activeTrackColor = IosAmber,
                    inactiveTrackColor = ElevatedPillSurface
                )
            )
            IconButton(
                onClick = onReset,
                modifier = Modifier.testTag("style_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.editor_reset),
                    tint = SilverText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun A12PerformanceSettingsSheet(
    uiState: CameraUiState,
    onSelectProfile: (PerformanceProfile) -> Unit,
    onToggleGrid: () -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleMirror: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Text(
                    text = stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = SilverText
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.testTag("close_settings_button")) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.editor_back_desc),
                    tint = SilverText
                )
            }
        }

        if (uiState.isThermalThrottled) {
            Surface(
                color = CoralAlert.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.camera_thermal_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = CoralAlert,
                    modifier = Modifier.padding(12.dp)
                )
            }
        } else {
            Surface(
                color = OpticalEmerald.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (uiState.gpuFallbackActive) {
                        "Chế độ tương thích phần cứng đang bật"
                    } else {
                        "GPU Shader trực tiếp đang hoạt động ổn định"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = OpticalEmerald,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.settings_quality_title),
            style = MaterialTheme.typography.labelMedium,
            color = IosAmber
        )

        ProfileOptionCard(
            title = stringResource(R.string.settings_quality_balanced),
            description = stringResource(R.string.settings_quality_balanced_desc),
            selected = uiState.performanceProfile == PerformanceProfile.BALANCED,
            onClick = { onSelectProfile(PerformanceProfile.BALANCED) },
            testTag = "profile_balanced_button"
        )
        ProfileOptionCard(
            title = stringResource(R.string.settings_quality_speed),
            description = stringResource(R.string.settings_quality_speed_desc),
            selected = uiState.performanceProfile == PerformanceProfile.SPEED,
            onClick = { onSelectProfile(PerformanceProfile.SPEED) },
            testTag = "profile_speed_button"
        )

        HorizontalDivider(color = SubtleBorder)

        SettingsToggleRow(
            title = stringResource(R.string.settings_grid_title),
            checked = uiState.showGrid,
            onCheckedChange = { onToggleGrid() },
            testTag = "settings_grid_switch"
        )
        SettingsToggleRow(
            title = stringResource(R.string.settings_haptic_title),
            checked = uiState.hapticFeedback,
            onCheckedChange = onToggleHaptics,
            testTag = "settings_haptic_switch"
        )
        SettingsToggleRow(
            title = stringResource(R.string.settings_mirror_front_title),
            checked = uiState.mirrorFrontCamera,
            onCheckedChange = onToggleMirror,
            testTag = "settings_mirror_switch"
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ProfileOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        color = if (selected) IosAmberContainer else ElevatedPillSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) IosAmber else SubtleBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) IosAmber else Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = SilverText
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBlack,
                checkedTrackColor = IosAmber
            )
        )
    }
}

@Composable
private fun CameraPermissionGate(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickPhoto: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(StudioCharcoal)
                .border(1.dp, SubtleBorder, RoundedCornerShape(24.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(IosAmberContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = IosAmber,
                    modifier = Modifier.size(32.dp)
                )
            }
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.camera_permission_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = SilverText,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = IosAmber,
                    contentColor = ObsidianBlack
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("request_camera_permission_button")
            ) {
                Text(
                    text = stringResource(R.string.camera_permission_grant),
                    style = MaterialTheme.typography.titleSmall
                )
            }
            OutlinedButton(
                onClick = onPickPhoto,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("pick_photo_fallback_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = IosAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.camera_pick_photo_cta),
                    color = Color.White
                )
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_app_settings_button")
            ) {
                Text(
                    text = stringResource(R.string.camera_permission_open_settings),
                    color = SilverText
                )
            }
        }
    }
}

@Composable
private fun CameraUnavailableCard(onPickPhoto: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(24.dp)
            .widthIn(max = 380.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(StudioCharcoal)
            .border(1.dp, SubtleBorder, RoundedCornerShape(20.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CameraAlt,
            contentDescription = null,
            tint = IosAmber,
            modifier = Modifier.size(36.dp)
        )
        Text(
            text = stringResource(R.string.camera_unavailable),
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
                .testTag("unavailable_pick_photo_button")
        ) {
            Text(text = stringResource(R.string.camera_pick_photo_cta))
        }
    }
}
