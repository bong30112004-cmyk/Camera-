package com.example.processing

import android.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import com.example.model.EditAdjustmentState
import com.example.model.IosFilterPreset
import com.example.model.PhotographicStyle
import kotlin.math.pow

data class ShaderUniforms(
    val exposure: Float = 0f,
    val contrast: Float = 1f,
    val brightness: Float = 0f,
    val saturation: Float = 1f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val brilliance: Float = 0f,
    val vignette: Float = 0f,
    val monochrome: Float = 0f,
    val sharpness: Float = 0f
) {
    val isIdentity: Boolean
        get() = exposure == 0f &&
            contrast == 1f &&
            brightness == 0f &&
            saturation == 1f &&
            vibrance == 0f &&
            warmth == 0f &&
            tint == 0f &&
            highlights == 0f &&
            shadows == 0f &&
            brilliance == 0f &&
            vignette == 0f &&
            monochrome == 0f &&
            sharpness == 0f
}

object FilterMath {

    fun fromCameraState(
        filter: IosFilterPreset,
        style: PhotographicStyle,
        styleTone: Float,
        styleWarmth: Float
    ): ShaderUniforms {
        // Photographic Styles modulate contrast/shadows/vibrance smoothly while keeping skin natural
        val toneDelta = styleTone.coerceIn(-1f, 1f)
        val warmthDelta = styleWarmth.coerceIn(-1f, 1f)

        val styleContrast = if (toneDelta < 0f) -toneDelta * 0.22f else toneDelta * 0.08f
        val styleShadows = toneDelta * 0.24f
        val styleVibrance = when (style) {
            PhotographicStyle.VIBRANT -> 0.22f
            PhotographicStyle.RICH_CONTRAST -> 0.10f
            else -> 0f
        }

        return ShaderUniforms(
            exposure = filter.exposure,
            contrast = (1f + filter.contrast + styleContrast).coerceIn(0.4f, 1.85f),
            brightness = filter.brightness + (if (toneDelta > 0f) toneDelta * 0.04f else 0f),
            saturation = (1f + filter.saturation).coerceIn(0f, 2f),
            vibrance = (filter.vibrance + styleVibrance).coerceIn(-0.8f, 1f),
            warmth = (filter.warmth + warmthDelta * 0.45f).coerceIn(-1f, 1f),
            tint = filter.tint,
            highlights = filter.highlights,
            shadows = (filter.shadows + styleShadows).coerceIn(-0.7f, 0.7f),
            brilliance = if (toneDelta > 0f) toneDelta * 0.12f else 0f,
            vignette = filter.vignette,
            monochrome = filter.monochrome,
            sharpness = 0f
        )
    }

    fun fromEditorState(state: EditAdjustmentState): ShaderUniforms {
        val base = fromCameraState(
            filter = state.filterPreset,
            style = state.style,
            styleTone = state.styleTone,
            styleWarmth = state.styleWarmth
        )
        val k = state.filterIntensity.coerceIn(0f, 1f)

        val filterExposure = base.exposure * k
        val filterContrastDelta = (base.contrast - 1f) * k
        val filterBrightness = base.brightness * k
        val filterSatDelta = (base.saturation - 1f) * k
        val filterVibrance = base.vibrance * k
        val filterWarmth = base.warmth * k
        val filterTint = base.tint * k
        val filterHighlights = base.highlights * k
        val filterShadows = base.shadows * k
        val filterBrilliance = base.brilliance * k
        val filterVignette = base.vignette * k
        val filterMono = base.monochrome * k

        return ShaderUniforms(
            exposure = (filterExposure + state.exposure * 0.75f).coerceIn(-1.2f, 1.2f),
            contrast = (1f + filterContrastDelta + state.contrast * 0.55f).coerceIn(0.35f, 1.9f),
            brightness = (filterBrightness + state.brightness * 0.35f).coerceIn(-0.6f, 0.6f),
            saturation = (1f + filterSatDelta + state.saturation * 0.85f).coerceIn(0f, 2f),
            vibrance = (filterVibrance + state.vibrance * 0.7f).coerceIn(-0.9f, 1f),
            warmth = (filterWarmth + state.warmth * 0.65f).coerceIn(-1f, 1f),
            tint = (filterTint + state.tint * 0.5f).coerceIn(-0.8f, 0.8f),
            highlights = (filterHighlights + state.highlights * 0.6f).coerceIn(-0.8f, 0.8f),
            shadows = (filterShadows + state.shadows * 0.65f).coerceIn(-0.8f, 0.8f),
            brilliance = (filterBrilliance + state.brilliance * 0.55f).coerceIn(-0.8f, 0.8f),
            vignette = (filterVignette + state.vignette * 0.75f).coerceIn(0f, 1f),
            monochrome = filterMono.coerceIn(0f, 1f),
            sharpness = state.sharpness.coerceIn(0f, 1f)
        )
    }

    /**
     * Lightweight ColorMatrix approximation used for thumbnail previews & Compose hardware fallback.
     */
    fun toComposeColorMatrix(uniforms: ShaderUniforms): ComposeColorMatrix {
        val m = ColorMatrix()

        // Exposure + Brightness
        val expScale = 2f.pow(uniforms.exposure * 0.9f)
        val brShift = (uniforms.brightness + uniforms.brilliance * 0.14f) * 255f
        val expMatrix = ColorMatrix(
            floatArrayOf(
                expScale, 0f, 0f, 0f, brShift,
                0f, expScale, 0f, 0f, brShift,
                0f, 0f, expScale, 0f, brShift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        m.postConcat(expMatrix)

        // Contrast
        val c = uniforms.contrast
        val t = (1f - c) * 127.5f
        m.postConcat(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )

        // Warmth & Tint
        val rGain = 1f + uniforms.warmth * 0.14f + uniforms.tint * 0.05f
        val gGain = 1f - uniforms.tint * 0.08f
        val bGain = 1f - uniforms.warmth * 0.14f + uniforms.tint * 0.05f
        m.postConcat(
            ColorMatrix(
                floatArrayOf(
                    rGain, 0f, 0f, 0f, 0f,
                    0f, gGain, 0f, 0f, 0f,
                    0f, 0f, bGain, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )

        // Saturation + Vibrance approximation + Monochrome blend
        val effectiveSat = (uniforms.saturation + uniforms.vibrance * 0.35f)
            .coerceIn(0f, 2f) * (1f - uniforms.monochrome)
        val satMatrix = ColorMatrix()
        satMatrix.setSaturation(effectiveSat)
        m.postConcat(satMatrix)

        return ComposeColorMatrix(m.array)
    }
}
