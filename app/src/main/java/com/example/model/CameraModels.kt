package com.example.model

import androidx.annotation.StringRes
import com.example.R

enum class IosFilterPreset(
    val id: String,
    val displayName: String,
    val shortCode: String,
    val accentHex: Long,
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val brightness: Float = 0f,
    val saturation: Float = 0f,
    val vibrance: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val vignette: Float = 0f,
    val monochrome: Float = 0f
) {
    ORIGINAL(
        id = "original",
        displayName = "Gốc",
        shortCode = "ORIG",
        accentHex = 0xFFFFFFFF
    ),
    VIVID(
        id = "vivid",
        displayName = "Rực rỡ",
        shortCode = "VIVD",
        accentHex = 0xFFFF9F0A,
        contrast = 0.14f,
        brightness = 0.03f,
        saturation = 0.24f,
        vibrance = 0.28f,
        highlights = -0.06f,
        shadows = 0.10f
    ),
    VIVID_WARM(
        id = "vivid_warm",
        displayName = "Rực ấm",
        shortCode = "VWRM",
        accentHex = 0xFFFFB340,
        contrast = 0.12f,
        brightness = 0.03f,
        saturation = 0.22f,
        vibrance = 0.24f,
        warmth = 0.28f,
        tint = 0.04f,
        shadows = 0.08f
    ),
    VIVID_COOL(
        id = "vivid_cool",
        displayName = "Rực lạnh",
        shortCode = "VCOL",
        accentHex = 0xFF64D2FF,
        contrast = 0.14f,
        brightness = 0.02f,
        saturation = 0.20f,
        vibrance = 0.26f,
        warmth = -0.26f,
        tint = -0.04f,
        highlights = -0.05f
    ),
    DRAMATIC(
        id = "dramatic",
        displayName = "Kịch tính",
        shortCode = "DRAM",
        accentHex = 0xFFBF5AF2,
        exposure = -0.04f,
        contrast = 0.34f,
        saturation = -0.14f,
        vibrance = 0.12f,
        highlights = -0.18f,
        shadows = -0.24f,
        vignette = 0.26f
    ),
    DRAMATIC_WARM(
        id = "dramatic_warm",
        displayName = "Kịch ấm",
        shortCode = "DWRM",
        accentHex = 0xFFFF9F0A,
        exposure = -0.04f,
        contrast = 0.32f,
        saturation = -0.10f,
        vibrance = 0.10f,
        warmth = 0.26f,
        highlights = -0.16f,
        shadows = -0.22f,
        vignette = 0.28f
    ),
    DRAMATIC_COOL(
        id = "dramatic_cool",
        displayName = "Kịch lạnh",
        shortCode = "DCOL",
        accentHex = 0xFF5E5CE6,
        exposure = -0.05f,
        contrast = 0.34f,
        saturation = -0.18f,
        vibrance = 0.08f,
        warmth = -0.28f,
        highlights = -0.18f,
        shadows = -0.22f,
        vignette = 0.28f
    ),
    MONO(
        id = "mono",
        displayName = "Đơn sắc",
        shortCode = "MONO",
        accentHex = 0xFFE5E5EA,
        contrast = 0.12f,
        brightness = 0.02f,
        monochrome = 1.0f
    ),
    SILVERTONE(
        id = "silvertone",
        displayName = "Ánh bạc",
        shortCode = "SLVR",
        accentHex = 0xFFC7C7CC,
        contrast = 0.22f,
        warmth = -0.08f,
        highlights = 0.10f,
        shadows = -0.10f,
        vignette = 0.16f,
        monochrome = 1.0f
    ),
    NOIR(
        id = "noir",
        displayName = "Noir",
        shortCode = "NOIR",
        accentHex = 0xFF8E8E93,
        exposure = -0.06f,
        contrast = 0.44f,
        highlights = 0.08f,
        shadows = -0.34f,
        vignette = 0.42f,
        monochrome = 1.0f
    );

    companion object {
        fun fromId(id: String?): IosFilterPreset =
            entries.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

enum class PhotographicStyle(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val defaultTone: Float,
    val defaultWarmth: Float
) {
    STANDARD(
        id = "standard",
        displayName = "Tiêu chuẩn",
        subtitle = "Cân bằng tự nhiên",
        defaultTone = 0f,
        defaultWarmth = 0f
    ),
    RICH_CONTRAST(
        id = "rich_contrast",
        displayName = "Tương phản sâu",
        subtitle = "Vùng tối đậm, màu có khối",
        defaultTone = -0.45f,
        defaultWarmth = 0.0f
    ),
    VIBRANT(
        id = "vibrant",
        displayName = "Rực sáng",
        subtitle = "Sống động, tươi tắn",
        defaultTone = 0.35f,
        defaultWarmth = 0.08f
    ),
    WARM(
        id = "warm",
        displayName = "Ấm áp",
        subtitle = "Sắc vàng nắng nhẹ",
        defaultTone = 0.05f,
        defaultWarmth = 0.45f
    ),
    COOL(
        id = "cool",
        displayName = "Mát mẻ",
        subtitle = "Sắc xanh trong trẻo",
        defaultTone = 0.05f,
        defaultWarmth = -0.42f
    );

    companion object {
        fun fromId(id: String?): PhotographicStyle =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class AspectRatioOption(val id: String, val label: String, val ratio: Float) {
    RATIO_4_3("4:3", "4:3", 3f / 4f),
    RATIO_16_9("16:9", "16:9", 9f / 16f),
    RATIO_1_1("1:1", "1:1", 1f);

    companion object {
        fun fromId(id: String?): AspectRatioOption =
            entries.firstOrNull { it.id == id } ?: RATIO_4_3
    }
}

enum class FlashOption(val label: String) {
    AUTO("Tự động"),
    ON("Bật"),
    OFF("Tắt")
}

enum class TimerOption(val seconds: Int, val label: String) {
    OFF(0, "Tắt"),
    THREE_SEC(3, "3s"),
    TEN_SEC(10, "10s")
}

enum class PerformanceProfile(val id: String, val maxExportDimension: Int) {
    BALANCED("balanced", 4000),
    SPEED("speed", 2560);

    companion object {
        fun fromId(id: String?): PerformanceProfile =
            entries.firstOrNull { it.id == id } ?: BALANCED
    }
}

enum class CropAspectOption(val label: String, val ratio: Float?) {
    FREE("Tự do", null),
    ORIGINAL("Ảnh gốc", -1f),
    SQUARE("1:1", 1f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f)
}

enum class AdjustTool(val label: String) {
    EXPOSURE("Phơi sáng"),
    BRILLIANCE("Rực sáng"),
    HIGHLIGHTS("Vùng sáng"),
    SHADOWS("Vùng tối"),
    CONTRAST("Tương phản"),
    BRIGHTNESS("Độ sáng"),
    SATURATION("Bão hòa"),
    VIBRANCE("Sống động"),
    WARMTH("Độ ấm"),
    TINT("Sắc thái"),
    SHARPNESS("Độ nét"),
    VIGNETTE("Viền tối")
}

data class NormalizedRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val isFull: Boolean
        get() = left <= 0.002f && top <= 0.002f && right >= 0.998f && bottom >= 0.998f
}

data class EditAdjustmentState(
    val filterPreset: IosFilterPreset = IosFilterPreset.ORIGINAL,
    val filterIntensity: Float = 1.0f,
    val style: PhotographicStyle = PhotographicStyle.STANDARD,
    val styleTone: Float = 0f,
    val styleWarmth: Float = 0f,
    val exposure: Float = 0f,       // -1f..1f
    val brilliance: Float = 0f,     // -1f..1f
    val highlights: Float = 0f,     // -1f..1f
    val shadows: Float = 0f,        // -1f..1f
    val contrast: Float = 0f,       // -1f..1f
    val brightness: Float = 0f,     // -1f..1f
    val saturation: Float = 0f,     // -1f..1f
    val vibrance: Float = 0f,       // -1f..1f
    val warmth: Float = 0f,         // -1f..1f
    val tint: Float = 0f,           // -1f..1f
    val sharpness: Float = 0f,      // 0f..1f
    val vignette: Float = 0f,       // 0f..1f
    val rotation90Steps: Int = 0,   // 0..3
    val straightenDegrees: Float = 0f, // -45f..45f
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropAspect: CropAspectOption = CropAspectOption.FREE,
    val cropRect: NormalizedRect = NormalizedRect()
) {
    fun valueFor(tool: AdjustTool): Float = when (tool) {
        AdjustTool.EXPOSURE -> exposure
        AdjustTool.BRILLIANCE -> brilliance
        AdjustTool.HIGHLIGHTS -> highlights
        AdjustTool.SHADOWS -> shadows
        AdjustTool.CONTRAST -> contrast
        AdjustTool.BRIGHTNESS -> brightness
        AdjustTool.SATURATION -> saturation
        AdjustTool.VIBRANCE -> vibrance
        AdjustTool.WARMTH -> warmth
        AdjustTool.TINT -> tint
        AdjustTool.SHARPNESS -> sharpness
        AdjustTool.VIGNETTE -> vignette
    }

    fun withValue(tool: AdjustTool, value: Float): EditAdjustmentState {
        val clamped = if (tool == AdjustTool.SHARPNESS || tool == AdjustTool.VIGNETTE) {
            value.coerceIn(0f, 1f)
        } else {
            value.coerceIn(-1f, 1f)
        }
        return when (tool) {
            AdjustTool.EXPOSURE -> copy(exposure = clamped)
            AdjustTool.BRILLIANCE -> copy(brilliance = clamped)
            AdjustTool.HIGHLIGHTS -> copy(highlights = clamped)
            AdjustTool.SHADOWS -> copy(shadows = clamped)
            AdjustTool.CONTRAST -> copy(contrast = clamped)
            AdjustTool.BRIGHTNESS -> copy(brightness = clamped)
            AdjustTool.SATURATION -> copy(saturation = clamped)
            AdjustTool.VIBRANCE -> copy(vibrance = clamped)
            AdjustTool.WARMTH -> copy(warmth = clamped)
            AdjustTool.TINT -> copy(tint = clamped)
            AdjustTool.SHARPNESS -> copy(sharpness = clamped)
            AdjustTool.VIGNETTE -> copy(vignette = clamped)
        }
    }

    val hasAnyChanges: Boolean
        get() = filterPreset != IosFilterPreset.ORIGINAL ||
            style != PhotographicStyle.STANDARD ||
            styleTone != 0f || styleWarmth != 0f ||
            exposure != 0f || brilliance != 0f || highlights != 0f || shadows != 0f ||
            contrast != 0f || brightness != 0f || saturation != 0f || vibrance != 0f ||
            warmth != 0f || tint != 0f || sharpness != 0f || vignette != 0f ||
            rotation90Steps != 0 || straightenDegrees != 0f ||
            flipHorizontal || flipVertical || !cropRect.isFull
}
