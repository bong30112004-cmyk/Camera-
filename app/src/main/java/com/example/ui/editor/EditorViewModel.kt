package com.example.ui.editor

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MediaStorePhotoRepository
import com.example.data.PreferencesRepository
import com.example.model.AdjustTool
import com.example.model.CropAspectOption
import com.example.model.EditAdjustmentState
import com.example.model.IosFilterPreset
import com.example.model.NormalizedRect
import com.example.model.PerformanceProfile
import com.example.processing.FilterMath
import com.example.processing.OffscreenGlPhotoRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

enum class EditorTab {
    FILTERS,
    ADJUST,
    CROP
}

data class EditorUiState(
    val sourceUri: Uri? = null,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val originalPreviewBitmap: Bitmap? = null,
    val uncroppedGradedBitmap: Bitmap? = null,
    val displayPreviewBitmap: Bitmap? = null,
    val filterThumbBitmap: Bitmap? = null,
    val activeTab: EditorTab = EditorTab.FILTERS,
    val selectedAdjustTool: AdjustTool = AdjustTool.EXPOSURE,
    val adjustment: EditAdjustmentState = EditAdjustmentState(),
    val isComparingOriginal: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val hapticFeedback: Boolean = true,
    val performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val savedUri: Uri? = null,
    val statusMessage: String? = null
)

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val photoRepo = MediaStorePhotoRepository(application)
    private val prefsRepo = PreferencesRepository(application)

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<EditAdjustmentState>()
    private val redoStack = ArrayDeque<EditAdjustmentState>()
    private var snapshotBeforeDrag: EditAdjustmentState? = null
    private var renderJob: Job? = null

    init {
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            _uiState.update {
                it.copy(
                    hapticFeedback = prefs.hapticFeedback,
                    performanceProfile = prefs.performanceProfile
                )
            }
        }
    }

    fun loadPhoto(uri: Uri?) {
        if (uri == null) return
        if (_uiState.value.sourceUri == uri && _uiState.value.originalPreviewBitmap != null) return

        viewModelScope.launch {
            _uiState.update { it.copy(sourceUri = uri, isLoading = true) }
            val preview = photoRepo.decodeBitmapSafe(uri, maxDimension = 1440)
            if (preview == null) {
                _uiState.update { it.copy(isLoading = false) }
                return@launch
            }
            val thumbRatio = 140f / max(preview.width, preview.height).toFloat()
            val thumbW = max(1, (preview.width * thumbRatio).roundToInt())
            val thumbH = max(1, (preview.height * thumbRatio).roundToInt())
            val thumb = Bitmap.createScaledBitmap(preview, thumbW, thumbH, true)

            undoStack.clear()
            redoStack.clear()
            snapshotBeforeDrag = null

            _uiState.update {
                it.copy(
                    sourceUri = uri,
                    isLoading = false,
                    originalPreviewBitmap = preview,
                    uncroppedGradedBitmap = preview,
                    displayPreviewBitmap = preview,
                    filterThumbBitmap = thumb,
                    adjustment = EditAdjustmentState(),
                    canUndo = false,
                    canRedo = false,
                    isComparingOriginal = false
                )
            }
        }
    }

    fun setActiveTab(tab: EditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
        schedulePreviewRender()
    }

    fun selectAdjustTool(tool: AdjustTool) {
        _uiState.update { it.copy(selectedAdjustTool = tool) }
    }

    fun setComparingOriginal(comparing: Boolean) {
        _uiState.update { it.copy(isComparingOriginal = comparing) }
    }

    fun selectFilter(preset: IosFilterPreset) {
        commitDiscreteChange { current ->
            current.copy(
                filterPreset = preset,
                filterIntensity = if (preset == IosFilterPreset.ORIGINAL) 1f else current.filterIntensity
            )
        }
    }

    fun beginContinuousEdit() {
        if (snapshotBeforeDrag == null) {
            snapshotBeforeDrag = _uiState.value.adjustment
        }
    }

    fun updateFilterIntensity(intensity: Float) {
        beginContinuousEdit()
        applyLiveAdjustment(_uiState.value.adjustment.copy(filterIntensity = intensity.coerceIn(0f, 1f)))
    }

    fun updateActiveAdjustValue(value: Float) {
        beginContinuousEdit()
        val tool = _uiState.value.selectedAdjustTool
        applyLiveAdjustment(_uiState.value.adjustment.withValue(tool, value))
    }

    fun updateStraightenDegrees(degrees: Float) {
        beginContinuousEdit()
        applyLiveAdjustment(
            _uiState.value.adjustment.copy(straightenDegrees = degrees.coerceIn(-45f, 45f))
        )
    }

    fun endContinuousEdit() {
        val before = snapshotBeforeDrag ?: return
        snapshotBeforeDrag = null
        val after = _uiState.value.adjustment
        if (before != after) {
            pushUndo(before)
        }
    }

    fun rotateLeft90() {
        commitDiscreteChange { current ->
            val nextRot = (current.rotation90Steps + 3) % 4
            current.copy(rotation90Steps = nextRot, cropRect = NormalizedRect())
        }
    }

    fun toggleFlipHorizontal() {
        commitDiscreteChange { current ->
            current.copy(flipHorizontal = !current.flipHorizontal)
        }
    }

    fun toggleFlipVertical() {
        commitDiscreteChange { current ->
            current.copy(flipVertical = !current.flipVertical)
        }
    }

    fun selectCropAspect(option: CropAspectOption) {
        commitDiscreteChange { current ->
            val base = _uiState.value.originalPreviewBitmap
            val baseRatio = if (base != null && base.height > 0) {
                val orientedSwap = current.rotation90Steps % 2 == 1
                if (orientedSwap) base.height.toFloat() / base.width.toFloat()
                else base.width.toFloat() / base.height.toFloat()
            } else 1f

            val targetRatio = when (option.ratio) {
                null -> null
                -1f -> baseRatio
                else -> option.ratio
            }

            val newRect = if (targetRatio == null) {
                current.cropRect
            } else {
                fitCenteredAspectRect(baseRatio, targetRatio)
            }
            current.copy(cropAspect = option, cropRect = newRect)
        }
    }

    fun updateCropRect(rect: NormalizedRect) {
        val clamped = NormalizedRect(
            left = rect.left.coerceIn(0f, 0.85f),
            top = rect.top.coerceIn(0f, 0.85f),
            right = rect.right.coerceIn((rect.left + 0.15f).coerceAtMost(1f), 1f),
            bottom = rect.bottom.coerceIn((rect.top + 0.15f).coerceAtMost(1f), 1f)
        )
        applyLiveAdjustment(_uiState.value.adjustment.copy(cropRect = clamped))
    }

    fun commitCropRect(before: EditAdjustmentState) {
        val after = _uiState.value.adjustment
        if (before != after) pushUndo(before)
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_uiState.value.adjustment)
        _uiState.update {
            it.copy(
                adjustment = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_uiState.value.adjustment)
        _uiState.update {
            it.copy(
                adjustment = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender()
    }

    fun resetAll() {
        val current = _uiState.value.adjustment
        if (!current.hasAnyChanges) return
        pushUndo(current)
        _uiState.update {
            it.copy(
                adjustment = EditAdjustmentState(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        schedulePreviewRender()
    }

    fun saveEditedPhoto(savedMsg: String, errorMsg: String, onSaved: (Uri) -> Unit) {
        val sourceUri = _uiState.value.sourceUri ?: return
        if (_uiState.value.isSaving) return
        val adjustment = _uiState.value.adjustment
        val maxDim = _uiState.value.performanceProfile.maxExportDimension

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val resultUri = photoRepo.renderAndSaveEditedPhoto(sourceUri, adjustment, maxDim)
            _uiState.update {
                it.copy(
                    isSaving = false,
                    savedUri = resultUri,
                    statusMessage = if (resultUri != null) savedMsg else errorMsg
                )
            }
            if (resultUri != null) {
                onSaved(resultUri)
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun commitDiscreteChange(transform: (EditAdjustmentState) -> EditAdjustmentState) {
        val before = _uiState.value.adjustment
        val after = transform(before)
        if (before != after) {
            pushUndo(before)
            applyLiveAdjustment(after)
        }
    }

    private fun pushUndo(snapshot: EditAdjustmentState) {
        undoStack.addLast(snapshot)
        while (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        _uiState.update {
            it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false)
        }
    }

    private fun applyLiveAdjustment(newState: EditAdjustmentState) {
        _uiState.update { it.copy(adjustment = newState) }
        schedulePreviewRender()
    }

    private fun schedulePreviewRender() {
        val base = _uiState.value.originalPreviewBitmap ?: return
        val state = _uiState.value.adjustment
        val isCropTab = _uiState.value.activeTab == EditorTab.CROP

        renderJob?.cancel()
        renderJob = viewModelScope.launch(Dispatchers.Default) {
            // Render uncropped oriented+straightened+graded preview so Crop overlay works over the real framing
            val withoutCrop = state.copy(cropRect = NormalizedRect())
            val oriented = photoRepo.applyGeometryTransforms(base, withoutCrop)
            val uniforms = FilterMath.fromEditorState(state)
            val gradedUncropped = OffscreenGlPhotoRenderer.render(oriented, uniforms)
            if (oriented !== base) oriented.recycle()

            val finalPreview = if (!isCropTab && !state.cropRect.isFull) {
                val croppedState = EditAdjustmentState(cropRect = state.cropRect)
                photoRepo.applyGeometryTransforms(gradedUncropped, croppedState)
            } else {
                gradedUncropped
            }

            _uiState.update {
                it.copy(
                    uncroppedGradedBitmap = gradedUncropped,
                    displayPreviewBitmap = finalPreview
                )
            }
        }
    }

    private fun fitCenteredAspectRect(imageRatio: Float, targetAspect: Float): NormalizedRect {
        val rel = targetAspect / imageRatio
        return if (rel >= 1f) {
            // Target is wider than image -> full width, reduce height
            val normH = (1f / rel).coerceIn(0.15f, 1f)
            val margin = (1f - normH) / 2f
            NormalizedRect(0f, margin, 1f, 1f - margin)
        } else {
            // Target is taller than image -> full height, reduce width
            val normW = rel.coerceIn(0.15f, 1f)
            val margin = (1f - normW) / 2f
            NormalizedRect(margin, 0f, 1f - margin, 1f)
        }
    }
}
