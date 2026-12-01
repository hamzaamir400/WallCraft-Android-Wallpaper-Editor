package com.example.data.local

import kotlin.math.abs

enum class WallpaperCategory(val displayName: String) {
    ALL("All"),
    NATURE("Nature"),
    MINIMAL("Minimal"),
    ABSTRACT("Abstract"),
    ARCHITECTURE("Architecture"),
    PORTRAIT("Portrait"),
    CAPTURED("Captured"),
    CUSTOM("Custom");

    companion object {
        val assignableCategories: List<WallpaperCategory>
            get() = entries.filter { it != ALL }

        fun fromStorage(raw: String): WallpaperCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CUSTOM
    }
}

enum class WallpaperTarget(val displayName: String) {
    HOME("Home"),
    LOCK("Lock"),
    BOTH("Both");

    companion object {
        fun fromStorage(raw: String?): WallpaperTarget? =
            raw?.let { value -> entries.firstOrNull { it.name.equals(value, ignoreCase = true) } }
    }
}

enum class CropAspectMode(val displayName: String) {
    FILL_SCREEN("Fit Screen"),
    TALL_9_16("9:16"),
    PORTRAIT_4_5("4:5"),
    SQUARE_1_1("1:1"),
    FREE("Free");

    fun targetRatio(screenWidth: Int, screenHeight: Int): Float? {
        val safeW = screenWidth.coerceAtLeast(1).toFloat()
        val safeH = screenHeight.coerceAtLeast(1).toFloat()
        return when (this) {
            FILL_SCREEN -> safeW / safeH
            TALL_9_16 -> 9f / 16f
            PORTRAIT_4_5 -> 4f / 5f
            SQUARE_1_1 -> 1f
            FREE -> null
        }
    }

    companion object {
        fun fromStorage(raw: String): CropAspectMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FILL_SCREEN
    }
}

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)

    val isFullImage: Boolean
        get() = left <= 0.01f && top <= 0.01f && right >= 0.99f && bottom >= 0.99f

    fun clamped(): NormalizedCropRect {
        val l = left.coerceIn(0f, 0.9f)
        val t = top.coerceIn(0f, 0.9f)
        val r = right.coerceIn(l + 0.1f, 1f)
        val b = bottom.coerceIn(t + 0.1f, 1f)
        return NormalizedCropRect(l, t, r, b)
    }
}

data class ImageEditParams(
    val rotationDegrees: Int = 0,
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val cropAspectMode: CropAspectMode = CropAspectMode.FILL_SCREEN,
    val cropRect: NormalizedCropRect = NormalizedCropRect()
) {
    val isModified: Boolean
        get() = rotationDegrees % 360 != 0 ||
            scale > 1.01f ||
            abs(offsetXFraction) > 0.01f ||
            abs(offsetYFraction) > 0.01f ||
            cropAspectMode != CropAspectMode.FILL_SCREEN ||
            !cropRect.isFullImage
}
