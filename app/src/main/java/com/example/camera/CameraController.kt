package com.example.camera

import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.os.Build
import android.os.PowerManager
import android.util.Log
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.example.model.AspectRatioOption
import com.example.model.FlashOption
import com.example.model.PerformanceProfile
import com.example.processing.CameraGlSurfaceProcessor
import com.example.processing.ShaderUniforms
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class CameraHardwareCapabilities(
    val hasBackCamera: Boolean = true,
    val hasFrontCamera: Boolean = true,
    val hasWideBackLens: Boolean = false,
    val minZoom: Float = 1f,
    val maxZoom: Float = 4f,
    val evMinIndex: Int = -6,
    val evMaxIndex: Int = 6,
    val evStep: Float = 0.33f
)

class CameraController(
    private val context: Context,
    private val onThermalThrottled: (Boolean) -> Unit,
    private val onGpuFallbackNeeded: () -> Unit
) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var glProcessor: CameraGlSurfaceProcessor? = null
    private var glFallbackTriggered = false
    private val captureExecutor = Executors.newSingleThreadExecutor()

    private var thermalListener: Any? = null

    init {
        registerThermalObserver()
    }

    private fun registerThermalObserver() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val listener = PowerManager.OnThermalStatusChangedListener { status ->
                val throttled = status >= PowerManager.THERMAL_STATUS_MODERATE
                onThermalThrottled(throttled)
            }
            pm.addThermalStatusListener(listener)
            thermalListener = listener
        }
    }

    fun updateLiveUniforms(uniforms: ShaderUniforms) {
        glProcessor?.updateUniforms(uniforms)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        useUltrawide: Boolean,
        aspectRatio: AspectRatioOption,
        flashOption: FlashOption,
        performanceProfile: PerformanceProfile,
        onCapabilitiesReady: (CameraHardwareCapabilities) -> Unit,
        onZoomChanged: (Float) -> Unit,
        onBindError: (String) -> Unit
    ) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider

                val hasBack = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)

                val ultrawideSelector = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                    findUltrawideBackSelector(provider)
                } else null

                val targetSelector = when {
                    useUltrawide && ultrawideSelector != null -> ultrawideSelector
                    lensFacing == CameraSelector.LENS_FACING_FRONT && hasFront ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                    hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        onBindError("No camera available")
                        return@addListener
                    }
                }

                val cameraXAspect = when (aspectRatio) {
                    AspectRatioOption.RATIO_16_9 -> AspectRatio.RATIO_16_9
                    AspectRatioOption.RATIO_4_3, AspectRatioOption.RATIO_1_1 -> AspectRatio.RATIO_4_3
                }

                // Align preview & capture aspect ratios so the Exynos 850 ISP avoids double scaling work
                val previewResSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        AspectRatioStrategy(cameraXAspect, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                    )
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 960),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val captureMaxSize = if (performanceProfile == PerformanceProfile.BALANCED) {
                    Size(4000, 3000)
                } else {
                    Size(2560, 1920)
                }

                val captureResSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(
                        AspectRatioStrategy(cameraXAspect, AspectRatioStrategy.FALLBACK_RULE_AUTO)
                    )
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            captureMaxSize,
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                        )
                    )
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(previewResSelector)
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(mapFlashMode(flashOption))
                    .setResolutionSelector(captureResSelector)
                    .setJpegQuality(94)
                    .build()

                imageCapture = capture

                val useCaseGroupBuilder = UseCaseGroup.Builder()
                    .addUseCase(preview)
                    .addUseCase(capture)

                if (!glFallbackTriggered) {
                    glProcessor?.release()
                    val processor = CameraGlSurfaceProcessor {
                        glFallbackTriggered = true
                        onGpuFallbackNeeded()
                    }
                    glProcessor = processor
                    val effect = object : CameraEffect(
                        PREVIEW,
                        processor.executor,
                        processor,
                        { throwable ->
                            Log.w("LuminaCam", "CameraEffect error", throwable)
                            glFallbackTriggered = true
                            onGpuFallbackNeeded()
                        }
                    ) {}
                    useCaseGroupBuilder.addEffect(effect)
                }

                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    targetSelector,
                    useCaseGroupBuilder.build()
                )
                boundCamera = camera

                val zoomState = camera.cameraInfo.zoomState.value
                val evState = camera.cameraInfo.exposureState
                val capabilities = CameraHardwareCapabilities(
                    hasBackCamera = hasBack,
                    hasFrontCamera = hasFront,
                    hasWideBackLens = ultrawideSelector != null,
                    minZoom = zoomState?.minZoomRatio ?: 1f,
                    maxZoom = (zoomState?.maxZoomRatio ?: 4f).coerceAtMost(8f),
                    evMinIndex = evState.exposureCompensationRange.lower,
                    evMaxIndex = evState.exposureCompensationRange.upper,
                    evStep = evState.exposureCompensationStep.toFloat()
                )
                onCapabilitiesReady(capabilities)

                camera.cameraInfo.zoomState.observe(lifecycleOwner) { state ->
                    if (state != null) onZoomChanged(state.zoomRatio)
                }
            } catch (t: Throwable) {
                Log.e("LuminaCam", "Camera bind error", t)
                onBindError(t.localizedMessage ?: "Camera error")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun findUltrawideBackSelector(provider: ProcessCameraProvider): CameraSelector? {
        val backCameras = provider.availableCameraInfos.filter {
            it.lensFacing == CameraSelector.LENS_FACING_BACK
        }
        if (backCameras.size <= 1) return null
        val sortedByFocal = backCameras.mapNotNull { info ->
            val focalLengths = Camera2CameraInfo.from(info)
                .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            val minFocal = focalLengths?.minOrNull() ?: return@mapNotNull null
            info to minFocal
        }.sortedBy { it.second }

        if (sortedByFocal.size < 2) return null
        val widest = sortedByFocal.first()
        val standard = sortedByFocal[1]
        return if (widest.second < standard.second * 0.8f) {
            CameraSelector.Builder()
                .addCameraFilter { infos -> infos.filter { it == widest.first } }
                .build()
        } else null
    }

    fun setFlashOption(option: FlashOption) {
        imageCapture?.flashMode = mapFlashMode(option)
    }

    fun setZoomRatio(ratio: Float) {
        val camera = boundCamera ?: return
        val state = camera.cameraInfo.zoomState.value ?: return
        val clamped = ratio.coerceIn(state.minZoomRatio, state.maxZoomRatio.coerceAtMost(8f))
        camera.cameraControl.setZoomRatio(clamped)
    }

    fun setExposureCompensationNormalized(normalized: Float) {
        val camera = boundCamera ?: return
        val range = camera.cameraInfo.exposureState.exposureCompensationRange
        if (range.lower == 0 && range.upper == 0) return
        val index = if (normalized >= 0f) {
            (normalized * range.upper).roundToInt()
        } else {
            (-normalized * range.lower).roundToInt()
        }.coerceIn(range.lower, range.upper)
        camera.cameraControl.setExposureCompensationIndex(index)
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val camera = boundCamera ?: return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point,
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        camera.cameraControl.startFocusAndMetering(action)
    }

    fun capturePhotoBytes(
        onCaptured: (ByteArray) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        val capture = imageCapture ?: run {
            onError(IllegalStateException("Camera not ready"))
            return
        }
        capture.takePicture(
            captureExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val buffer = image.planes[0].buffer
                        val bytes = ByteArray(buffer.remaining())
                        buffer.get(bytes)
                        onCaptured(bytes)
                    } catch (t: Throwable) {
                        onError(t)
                    } finally {
                        image.close()
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    onError(exception)
                }
            }
        )
    }

    private fun mapFlashMode(option: FlashOption): Int = when (option) {
        FlashOption.AUTO -> ImageCapture.FLASH_MODE_AUTO
        FlashOption.ON -> ImageCapture.FLASH_MODE_ON
        FlashOption.OFF -> ImageCapture.FLASH_MODE_OFF
    }

    fun release() {
        glProcessor?.release()
        glProcessor = null
        captureExecutor.shutdown()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val listener = thermalListener as? PowerManager.OnThermalStatusChangedListener
            if (pm != null && listener != null) {
                pm.removeThermalStatusListener(listener)
            }
        }
    }
}
