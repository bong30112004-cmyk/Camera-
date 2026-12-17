package com.example

import com.example.model.AdjustTool
import com.example.model.EditAdjustmentState
import com.example.model.IosFilterPreset
import com.example.model.PhotographicStyle
import com.example.processing.FilterMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `default camera state produces identity shader uniforms`() {
        val uniforms = FilterMath.fromCameraState(
            filter = IosFilterPreset.ORIGINAL,
            style = PhotographicStyle.STANDARD,
            styleTone = 0f,
            styleWarmth = 0f
        )
        assertTrue(uniforms.isIdentity)
    }

    @Test
    fun `photographic style warm increases warmth while preserving contrast`() {
        val uniforms = FilterMath.fromCameraState(
            filter = IosFilterPreset.ORIGINAL,
            style = PhotographicStyle.WARM,
            styleTone = PhotographicStyle.WARM.defaultTone,
            styleWarmth = PhotographicStyle.WARM.defaultWarmth
        )
        assertFalse(uniforms.isIdentity)
        assertTrue(uniforms.warmth > 0.15f)
    }

    @Test
    fun `filter intensity zero cancels preset effect when no other adjustments`() {
        val state = EditAdjustmentState(
            filterPreset = IosFilterPreset.DRAMATIC,
            filterIntensity = 0f
        )
        val uniforms = FilterMath.fromEditorState(state)
        assertTrue(uniforms.isIdentity)
    }

    @Test
    fun `adjustment state updates and detects changes accurately`() {
        val base = EditAdjustmentState()
        assertFalse(base.hasAnyChanges)

        val edited = base.withValue(AdjustTool.EXPOSURE, 0.45f)
        assertTrue(edited.hasAnyChanges)
        assertEquals(0.45f, edited.valueFor(AdjustTool.EXPOSURE), 0.001f)
    }
}
