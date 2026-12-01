package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.local.ImageEditParams
import com.example.data.local.WallpaperCategory
import com.example.data.local.WallpaperDao
import com.example.data.local.WallpaperEntity
import com.example.data.local.WallpaperTarget
import com.example.domain.CategorizationResult
import com.example.domain.ImageCategorizer
import com.example.domain.ImageProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class LocalStorageStats(
    val totalBytes: Long,
    val wallpaperCount: Int,
    val favoriteCount: Int
)

class WallpaperRepository(
    private val context: Context,
    private val dao: WallpaperDao
) {
    private val wallpapersDir: File
        get() = File(context.filesDir, "wallpapers").apply { mkdirs() }

    val allWallpapers: Flow<List<WallpaperEntity>> = dao.observeAll()
    val favoriteWallpapers: Flow<List<WallpaperEntity>> = dao.observeFavorites()

    suspend fun getById(id: Long): WallpaperEntity? = dao.getById(id)

    suspend fun importFromUri(
        uri: Uri,
        sourceType: String,
        targetWidth: Int,
        targetHeight: Int,
        defaultTitle: String
    ): WallpaperEntity? = withContext(Dispatchers.IO) {
        val idToken = UUID.randomUUID().toString().take(12)
        val sourceFile = File(wallpapersDir, "src_$idToken.jpg")
        val previewFile = File(wallpapersDir, "prv_$idToken.jpg")

        val copied = ImageProcessor.copyUriToPrivateFile(context, uri, sourceFile)
        if (!copied) return@withContext null

        val decoded = ImageProcessor.decodeSampledBitmapFromFile(
            filePath = sourceFile.absolutePath,
            reqWidth = targetWidth.coerceAtLeast(1080),
            reqHeight = targetHeight.coerceAtLeast(1920)
        )
        if (decoded == null) {
            sourceFile.delete()
            return@withContext null
        }

        val categorization = ImageCategorizer.categorizeBitmap(
            bitmap = decoded.bitmap,
            sourceType = sourceType
        )

        val initialEdit = ImageEditParams()
        val previewThumb = ImageProcessor.renderEditedWallpaper(
            source = decoded.bitmap,
            editParams = initialEdit,
            targetWidth = 540,
            targetHeight = (540f * targetHeight / targetWidth.coerceAtLeast(1)).toInt().coerceIn(540, 1200)
        )
        ImageProcessor.saveBitmapAsJpeg(previewThumb, previewFile, quality = 86)
        if (!previewThumb.isRecycled) previewThumb.recycle()
        if (!decoded.bitmap.isRecycled) decoded.bitmap.recycle()

        val smartTitle = if (!categorization.detectedLabel.isNullOrBlank()) {
            val shortStamp = defaultTitle.substringAfter("• ", defaultTitle)
            "${categorization.detectedLabel} • $shortStamp"
        } else {
            defaultTitle
        }

        val now = System.currentTimeMillis()
        val entity = WallpaperEntity(
            title = smartTitle,
            filePath = sourceFile.absolutePath,
            previewFilePath = previewFile.absolutePath,
            category = categorization.category.name,
            isFavorite = false,
            sourceType = sourceType,
            originalWidth = decoded.originalWidth,
            originalHeight = decoded.originalHeight,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            createdAt = now,
            lastUsedAt = now
        )
        val insertedId = dao.insert(entity)
        entity.copy(id = insertedId)
    }

    suspend fun autoDetectCategory(entity: WallpaperEntity): CategorizationResult? = withContext(Dispatchers.IO) {
        val decoded = ImageProcessor.decodeSampledBitmapFromFile(
            filePath = entity.filePath,
            reqWidth = 512,
            reqHeight = 512
        ) ?: return@withContext null
        val result = ImageCategorizer.categorizeBitmap(decoded.bitmap, entity.sourceType)
        if (!decoded.bitmap.isRecycled) decoded.bitmap.recycle()
        dao.updateDetails(entity.id, entity.title, result.category.name)
        result
    }

    suspend fun saveEditedState(
        entity: WallpaperEntity,
        title: String,
        category: WallpaperCategory,
        isFavorite: Boolean,
        editParams: ImageEditParams,
        renderedPreview: Bitmap?,
        appliedTarget: WallpaperTarget? = null
    ): WallpaperEntity = withContext(Dispatchers.IO) {
        var nextPreviewPath = entity.previewFilePath
        if (renderedPreview != null) {
            val newPreviewFile = File(wallpapersDir, "prv_${entity.id}_${System.currentTimeMillis()}.jpg")
            val thumbW = 540
            val thumbH = (540f * renderedPreview.height / renderedPreview.width.coerceAtLeast(1))
                .toInt().coerceIn(540, 1200)
            val scaledThumb = Bitmap.createScaledBitmap(renderedPreview, thumbW, thumbH, true)
            val saved = ImageProcessor.saveBitmapAsJpeg(scaledThumb, newPreviewFile, quality = 88)
            if (scaledThumb !== renderedPreview && !scaledThumb.isRecycled) {
                scaledThumb.recycle()
            }
            if (saved) {
                val oldFile = File(entity.previewFilePath)
                if (oldFile.exists() && oldFile.absolutePath != newPreviewFile.absolutePath) {
                    oldFile.delete()
                }
                nextPreviewPath = newPreviewFile.absolutePath
            }
        }

        val clampedCrop = editParams.cropRect.clamped()
        val updated = entity.copy(
            title = title.trim().ifEmpty { entity.title },
            previewFilePath = nextPreviewPath,
            category = category.name,
            isFavorite = isFavorite,
            rotationDegrees = ((editParams.rotationDegrees % 360) + 360) % 360,
            scale = editParams.scale,
            offsetXFraction = editParams.offsetXFraction,
            offsetYFraction = editParams.offsetYFraction,
            cropAspectMode = editParams.cropAspectMode.name,
            cropLeft = clampedCrop.left,
            cropTop = clampedCrop.top,
            cropRight = clampedCrop.right,
            cropBottom = clampedCrop.bottom,
            lastAppliedTarget = appliedTarget?.name ?: entity.lastAppliedTarget,
            lastUsedAt = System.currentTimeMillis()
        )
        dao.update(updated)
        updated
    }

    suspend fun setFavorite(id: Long, isFavorite: Boolean) {
        dao.setFavorite(id, isFavorite)
    }

    suspend fun updateDetails(id: Long, title: String, category: WallpaperCategory) {
        val cleanTitle = title.trim().ifEmpty { "Untitled Wallpaper" }
        dao.updateDetails(id, cleanTitle, category.name)
    }

    suspend fun deleteWallpaper(entity: WallpaperEntity) = withContext(Dispatchers.IO) {
        dao.deleteById(entity.id)
        File(entity.filePath).delete()
        File(entity.previewFilePath).delete()
    }

    suspend fun clearNonFavorites() = withContext(Dispatchers.IO) {
        val all = dao.getAllOnce()
        all.filter { !it.isFavorite }.forEach {
            File(it.filePath).delete()
            File(it.previewFilePath).delete()
        }
        dao.deleteNonFavorites()
    }

    suspend fun deleteAllData() = withContext(Dispatchers.IO) {
        dao.deleteAll()
        wallpapersDir.listFiles()?.forEach { it.delete() }
    }

    suspend fun getLocalStorageStats(): LocalStorageStats = withContext(Dispatchers.IO) {
        val all = dao.getAllOnce()
        val dirBytes = wallpapersDir.listFiles()?.sumOf { it.length() } ?: 0L
        LocalStorageStats(
            totalBytes = dirBytes,
            wallpaperCount = all.size,
            favoriteCount = all.count { it.isFavorite }
        )
    }
}
