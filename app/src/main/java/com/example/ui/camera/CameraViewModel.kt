package com.example.ui.camera

import android.app.Application
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.camera.CameraHardwareCapabilities
import com.example.data.MediaStorePhotoRepository
import com.example.data.PreferencesRepository
import com.example.model.AspectRatioOption
import com.example.model.FlashOption
import com.example.model.IosFilterPreset
import com.example.model.PerformanceProfile
import com.example.model.PhotographicStyle
import com.example.model.TimerOption
import com.example.processing.FilterMath
import com.example.processing.OffscreenGlPhotoRenderer
import com.example.processing.ShaderUniforms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CameraTrayMode {
    NONE,
    FILTERS,
    STYLES
}

data class CameraUiState(
    val lensFacing: Int = CameraSelector.LENS_FACING_BACK,
    val useUltrawide: Boolean = false,
    val zoomRatio: Float = 1f,
    val evNormalized: Float = 0f,
    val flashOption: FlashOption = FlashOption.AUTO,
    val timerOption: TimerOption = TimerOption.OFF,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_4_3,
    val showGrid: Boolean = true,
    val hapticFeedback: Boolean = true,
    val mirrorFrontCamera: Boolean = true,
    val performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val selectedFilter: IosFilterPreset = IosFilterPreset.ORIGINAL,
    val selectedStyle: PhotographicStyle = PhotographicStyle.STANDARD,
    val styleTone: Float = 0f,
    val styleWarmth: Float = 0f,
    val trayMode: CameraTrayMode = CameraTrayMode.FILTERS,
    val capabilities: CameraHardwareCapabilities = CameraHardwareCapabilities(),
    val countdownRemaining: Int = 0,
    val isCapturing: Boolean = false,
    val shutterFlashTick: Int = 0,
    val lastCapturedUri: Uri? = null,
    val statusMessage: String? = null,
    val isThermalThrottled: Boolean = false,
    val gpuFallbackActive: Boolean = false,
    val cameraError: String? = null,
    val showSettingsSheet: Boolean = false
) {
    val activeUniforms: ShaderUniforms
        get() = FilterMath.fromCameraState(
            filter = selectedFilter,
            style = selectedStyle,
            styleTone = styleTone,
            styleWarmth = styleWarmth
        )
}

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    private val photoRepo = MediaStorePhotoRepository(application)

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        showGrid = prefs.showGrid,
                        hapticFeedback = prefs.hapticFeedback,
                        mirrorFrontCamera = prefs.mirrorFrontCamera,
                        performanceProfile = prefs.performanceProfile,
                        aspectRatio = prefs.aspectRatio,
                        selectedStyle = prefs.selectedStyle,
                        styleTone = prefs.styleTone,
                        styleWarmth = prefs.styleWarmth,
                        selectedFilter = prefs.selectedFilter
                    )
                }
            }
        }
        viewModelScope.launch {
            val latest = photoRepo.findLatestAppPhoto()
            if (latest != null) {
                _uiState.update { it.copy(lastCapturedUri = latest) }
            }
        }
    }

    fun onCapabilitiesReady(capabilities: CameraHardwareCapabilities) {
        _uiState.update { it.copy(capabilities = capabilities, cameraError = null) }
    }

    fun onZoomObserved(zoom: Float) {
        _uiState.update { it.copy(zoomRatio = zoom) }
    }

    fun onThermalChanged(throttled: Boolean) {
        _uiState.update { it.copy(isThermalThrottled = throttled) }
    }

    fun onGpuFallbackNeeded() {
        _uiState.update { it.copy(gpuFallbackActive = true) }
    }

    fun onCameraError(message: String) {
        _uiState.update { it.copy(cameraError = message) }
    }

    fun toggleLensFacing() {
        _uiState.update { state ->
            val nextFacing = if (state.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            state.copy(
                lensFacing = nextFacing,
                useUltrawide = false,
                zoomRatio = 1f,
                evNormalized = 0f
            )
        }
    }

    fun selectZoomPreset(targetZoom: Float) {
        _uiState.update { state ->
            if (targetZoom < 0.8f && state.capabilities.hasWideBackLens &&
                state.lensFacing == CameraSelector.LENS_FACING_BACK
            ) {
                state.copy(useUltrawide = true, zoomRatio = 0.5f)
            } else {
                state.copy(useUltrawide = false, zoomRatio = targetZoom)
            }
        }
    }

    fun updateEvNormalized(ev: Float) {
        _uiState.update { it.copy(evNormalized = ev.coerceIn(-1f, 1f)) }
    }

    fun cycleFlash() {
        _uiState.update { state ->
            val next = when (state.flashOption) {
                FlashOption.AUTO -> FlashOption.ON
                FlashOption.ON -> FlashOption.OFF
                FlashOption.OFF -> FlashOption.AUTO
            }
            state.copy(flashOption = next)
        }
    }

    fun cycleTimer() {
        _uiState.update { state ->
            val next = when (state.timerOption) {
                TimerOption.OFF -> TimerOption.THREE_SEC
                TimerOption.THREE_SEC -> TimerOption.TEN_SEC
                TimerOption.TEN_SEC -> TimerOption.OFF
            }
            state.copy(timerOption = next)
        }
    }

    fun cycleAspectRatio() {
        val next = when (_uiState.value.aspectRatio) {
            AspectRatioOption.RATIO_4_3 -> AspectRatioOption.RATIO_16_9
            AspectRatioOption.RATIO_16_9 -> AspectRatioOption.RATIO_1_1
            AspectRatioOption.RATIO_1_1 -> AspectRatioOption.RATIO_4_3
        }
        _uiState.update { it.copy(aspectRatio = next) }
        viewModelScope.launch { prefsRepo.setAspectRatio(next) }
    }

    fun toggleGrid() {
        val next = !_uiState.value.showGrid
        _uiState.update { it.copy(showGrid = next) }
        viewModelScope.launch { prefsRepo.setShowGrid(next) }
    }

    fun setHapticFeedback(enabled: Boolean) {
        _uiState.update { it.copy(hapticFeedback = enabled) }
        viewModelScope.launch { prefsRepo.setHapticFeedback(enabled) }
    }

    fun setMirrorFrontCamera(enabled: Boolean) {
        _uiState.update { it.copy(mirrorFrontCamera = enabled) }
        viewModelScope.launch { prefsRepo.setMirrorFrontCamera(enabled) }
    }

    fun setPerformanceProfile(profile: PerformanceProfile) {
        _uiState.update { it.copy(performanceProfile = profile) }
        viewModelScope.launch { prefsRepo.setPerformanceProfile(profile) }
    }

    fun setSettingsSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showSettingsSheet = visible) }
    }

    fun toggleTrayMode(mode: CameraTrayMode) {
        _uiState.update { state ->
            val next = if (state.trayMode == mode) CameraTrayMode.NONE else mode
            state.copy(trayMode = next)
        }
    }

    fun selectFilter(filter: IosFilterPreset) {
        _uiState.update { it.copy(selectedFilter = filter) }
        viewModelScope.launch { prefsRepo.setFilterPreset(filter) }
    }

    fun selectPhotographicStyle(style: PhotographicStyle) {
        _uiState.update {
            it.copy(
                selectedStyle = style,
                styleTone = style.defaultTone,
                styleWarmth = style.defaultWarmth
            )
        }
        viewModelScope.launch {
            prefsRepo.setPhotographicStyle(style, style.defaultTone, style.defaultWarmth)
        }
    }

    fun updateStyleParams(tone: Float, warmth: Float) {
        val clampedTone = tone.coerceIn(-1f, 1f)
        val clampedWarmth = warmth.coerceIn(-1f, 1f)
        _uiState.update {
            it.copy(styleTone = clampedTone, styleWarmth = clampedWarmth)
        }
        viewModelScope.launch {
            prefsRepo.setPhotographicStyle(_uiState.value.selectedStyle, clampedTone, clampedWarmth)
        }
    }

    fun resetStyleParams() {
        val style = _uiState.value.selectedStyle
        updateStyleParams(style.defaultTone, style.defaultWarmth)
    }

    fun setLastCapturedUri(uri: Uri?) {
        _uiState.update { it.copy(lastCapturedUri = uri) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun triggerCapture(onExecuteCapture: () -> Unit) {
        val current = _uiState.value
        if (current.isCapturing) return

        if (current.countdownRemaining > 0) {
            countdownJob?.cancel()
            _uiState.update { it.copy(countdownRemaining = 0) }
            return
        }

        val delaySec = current.timerOption.seconds
        if (delaySec <= 0) {
            _uiState.update {
                it.copy(isCapturing = true, shutterFlashTick = it.shutterFlashTick + 1)
            }
            onExecuteCapture()
        } else {
            countdownJob = viewModelScope.launch {
                for (sec in delaySec downTo 1) {
                    _uiState.update { it.copy(countdownRemaining = sec) }
                    delay(1000L)
                }
                _uiState.update {
                    it.copy(
                        countdownRemaining = 0,
                        isCapturing = true,
                        shutterFlashTick = it.shutterFlashTick + 1
                    )
                }
                onExecuteCapture()
            }
        }
    }

    fun processCapturedBytes(jpegBytes: ByteArray, savedMsg: String, errorMsg: String) {
        val snapshot = _uiState.value
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val mirror = snapshot.lensFacing == CameraSelector.LENS_FACING_FRONT &&
                    snapshot.mirrorFrontCamera
                val maxDim = if (snapshot.isThermalThrottled) {
                    2560
                } else {
                    snapshot.performanceProfile.maxExportDimension
                }

                val decoded = photoRepo.decodeJpegBytesSafe(
                    jpegBytes = jpegBytes,
                    maxDimension = maxDim,
                    mirrorHorizontal = mirror
                )
                if (decoded == null) {
                    _uiState.update { it.copy(isCapturing = false, statusMessage = errorMsg) }
                    return@launch
                }

                val aspectCropped = photoRepo.cropToAspectRatio(decoded, snapshot.aspectRatio)
                if (aspectCropped !== decoded) decoded.recycle()

                val uniforms = snapshot.activeUniforms
                val graded = OffscreenGlPhotoRenderer.render(aspectCropped, uniforms)
                if (graded !== aspectCropped) aspectCropped.recycle()

                val uri = photoRepo.saveBitmapToGallery(graded, prefix = "LUMINA")
                graded.recycle()

                _uiState.update {
                    it.copy(
                        isCapturing = false,
                        lastCapturedUri = uri ?: it.lastCapturedUri,
                        statusMessage = if (uri != null) savedMsg else errorMsg
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isCapturing = false, statusMessage = errorMsg) }
            }
        }
    }

    fun onCaptureFailed(errorMsg: String) {
        _uiState.update { it.copy(isCapturing = false, statusMessage = errorMsg) }
    }
}
