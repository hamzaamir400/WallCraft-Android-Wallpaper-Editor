package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "wallpapers")
data class WallpaperEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val filePath: String,
    val previewFilePath: String,
    val category: String = WallpaperCategory.CUSTOM.name,
    val isFavorite: Boolean = false,
    val sourceType: String = "PICKER",
    val originalWidth: Int = 0,
    val originalHeight: Int = 0,
    val targetWidth: Int = 1080,
    val targetHeight: Int = 2400,
    val rotationDegrees: Int = 0,
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
    val cropAspectMode: String = CropAspectMode.FILL_SCREEN.name,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val lastAppliedTarget: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = System.currentTimeMillis()
) {
    fun toEditParams(): ImageEditParams = ImageEditParams(
        rotationDegrees = rotationDegrees,
        scale = scale,
        offsetXFraction = offsetXFraction,
        offsetYFraction = offsetYFraction,
        cropAspectMode = CropAspectMode.fromStorage(cropAspectMode),
        cropRect = NormalizedCropRect(
            left = cropLeft,
            top = cropTop,
            right = cropRight,
            bottom = cropBottom
        ).clamped()
    )
}
