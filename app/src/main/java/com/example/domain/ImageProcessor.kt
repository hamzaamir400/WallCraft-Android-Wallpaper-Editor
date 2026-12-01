package com.example.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import com.example.data.local.CropAspectMode
import com.example.data.local.ImageEditParams
import com.example.data.local.NormalizedCropRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DecodedImageResult(
    val bitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int
)

object ImageProcessor {

    private const val MAX_DECODED_PIXELS = 4_500_000L

    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        reqWidth: Int,
        reqHeight: Int,
        maxPixels: Long = MAX_DECODED_PIXELS
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0) return 1
        val targetW = reqWidth.coerceAtLeast(1)
        val targetH = reqHeight.coerceAtLeast(1)

        var inSampleSize = 1
        if (rawHeight > targetH || rawWidth > targetW) {
            val halfHeight = rawHeight / 2
            val halfWidth = rawWidth / 2
            while ((halfHeight / inSampleSize) >= targetH && (halfWidth / inSampleSize) >= targetW) {
                inSampleSize *= 2
            }
        }

        // Additional memory guard for ultra-high-resolution or panoramic sensors
        while ((rawWidth.toLong() / inSampleSize) * (rawHeight.toLong() / inSampleSize) > maxPixels) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    suspend fun copyUriToPrivateFile(
        context: Context,
        uri: Uri,
        destFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            destFile.parentFile?.mkdirs()
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return@withContext false
            destFile.exists() && destFile.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    suspend fun decodeSampledBitmapFromFile(
        filePath: String,
        reqWidth: Int,
        reqHeight: Int
    ): DecodedImageResult? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext null

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(filePath, boundsOptions)
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            return@withContext null
        }

        val exifOrientation = readExifOrientation(filePath)
        val swapsDimensions = exifOrientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            exifOrientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            exifOrientation == ExifInterface.ORIENTATION_TRANSVERSE

        val orientedWidth = if (swapsDimensions) boundsOptions.outHeight else boundsOptions.outWidth
        val orientedHeight = if (swapsDimensions) boundsOptions.outWidth else boundsOptions.outHeight

        val sampleSize = calculateInSampleSize(
            rawWidth = boundsOptions.outWidth,
            rawHeight = boundsOptions.outHeight,
            reqWidth = if (swapsDimensions) reqHeight else reqWidth,
            reqHeight = if (swapsDimensions) reqWidth else reqHeight
        )

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        coroutineContext.ensureActive()
        val rawBitmap = try {
            BitmapFactory.decodeFile(filePath, decodeOptions)
        } catch (_: OutOfMemoryError) {
            val fallbackOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize * 2
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(filePath, fallbackOptions)
        } ?: return@withContext null

        val normalized = applyExifOrientation(rawBitmap, exifOrientation)
        DecodedImageResult(
            bitmap = normalized,
            originalWidth = orientedWidth,
            originalHeight = orientedHeight
        )
    }

    suspend fun renderEditedWallpaper(
        source: Bitmap,
        editParams: ImageEditParams,
        targetWidth: Int,
        targetHeight: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        coroutineContext.ensureActive()
        val outW = targetWidth.coerceAtLeast(1)
        val outH = targetHeight.coerceAtLeast(1)

        val normalizedRotation = ((editParams.rotationDegrees % 360) + 360) % 360
        val rotatedBitmap = if (normalizedRotation != 0) {
            val matrix = Matrix().apply { postRotate(normalizedRotation.toFloat()) }
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val crop = editParams.cropRect.clamped()
        val workingBitmap = if (!crop.isFullImage) {
            val sliced = cropBitmapRegion(rotatedBitmap, crop)
            if (rotatedBitmap !== source && !rotatedBitmap.isRecycled) {
                rotatedBitmap.recycle()
            }
            sliced
        } else {
            rotatedBitmap
        }

        val cropRatio = editParams.cropAspectMode.targetRatio(outW, outH)
            ?: (workingBitmap.width.toFloat() / workingBitmap.height.coerceAtLeast(1).toFloat())
        val screenRatio = outW.toFloat() / outH.toFloat()

        val cropW: Int
        val cropH: Int
        if (editParams.cropAspectMode == CropAspectMode.FILL_SCREEN) {
            cropW = outW
            cropH = outH
        } else if (screenRatio > cropRatio) {
            cropH = outH
            cropW = (outH * cropRatio).roundToInt().coerceIn(1, outW)
        } else {
            cropW = outW
            cropH = (outW / cropRatio).roundToInt().coerceIn(1, outH)
        }

        val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.rgb(14, 16, 23))

        val cropLeft = (outW - cropW) / 2
        val cropTop = (outH - cropH) / 2
        val cropRect = Rect(cropLeft, cropTop, cropLeft + cropW, cropTop + cropH)

        canvas.save()
        canvas.clipRect(cropRect)

        val srcW = workingBitmap.width.toFloat().coerceAtLeast(1f)
        val srcH = workingBitmap.height.toFloat().coerceAtLeast(1f)
        val baseFillScale = max(cropW / srcW, cropH / srcH)
        val clampedUserScale = editParams.scale.coerceIn(1f, 4f)
        val totalScale = baseFillScale * clampedUserScale

        val drawnW = srcW * totalScale
        val drawnH = srcH * totalScale
        val maxPanX = max(0f, (drawnW - cropW) / 2f)
        val maxPanY = max(0f, (drawnH - cropH) / 2f)

        val panX = editParams.offsetXFraction.coerceIn(-1f, 1f) * maxPanX
        val panY = editParams.offsetYFraction.coerceIn(-1f, 1f) * maxPanY

        val matrix = Matrix().apply {
            postScale(totalScale, totalScale)
            postTranslate(
                (outW - drawnW) / 2f + panX,
                (outH - drawnH) / 2f + panY
            )
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(workingBitmap, matrix, paint)
        canvas.restore()

        if (workingBitmap !== source && !workingBitmap.isRecycled) {
            workingBitmap.recycle()
        }

        output
    }

    fun cropBitmapRegion(
        source: Bitmap,
        cropRect: NormalizedCropRect
    ): Bitmap {
        val crop = cropRect.clamped()
        val pxLeft = (crop.left * source.width).roundToInt().coerceIn(0, source.width - 1)
        val pxTop = (crop.top * source.height).roundToInt().coerceIn(0, source.height - 1)
        val pxW = ((crop.right - crop.left) * source.width).roundToInt().coerceIn(1, source.width - pxLeft)
        val pxH = ((crop.bottom - crop.top) * source.height).roundToInt().coerceIn(1, source.height - pxTop)
        return Bitmap.createBitmap(source, pxLeft, pxTop, pxW, pxH)
    }

    suspend fun saveBitmapAsJpeg(
        bitmap: Bitmap,
        destFile: File,
        quality: Int = 92
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(50, 100), out)
                out.flush()
            }
            destFile.exists() && destFile.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    private fun readExifOrientation(filePath: String): Int {
        return try {
            ExifInterface(filePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }

        val transformed = Bitmap.createBitmap(
            bitmap,
            0,
            0,
            bitmap.width,
            bitmap.height,
            matrix,
            true
        )
        if (transformed !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        return transformed
    }

    fun computeFitPreviewMetrics(
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        scale: Float
    ): Pair<Float, Float> {
        val safeSrcW = sourceWidth.coerceAtLeast(1).toFloat()
        val safeSrcH = sourceHeight.coerceAtLeast(1).toFloat()
        val safeViewW = viewportWidth.coerceAtLeast(1).toFloat()
        val safeViewH = viewportHeight.coerceAtLeast(1).toFloat()
        val fillScale = max(safeViewW / safeSrcW, safeViewH / safeSrcH) * scale.coerceIn(1f, 4f)
        val maxPanX = max(0f, (safeSrcW * fillScale - safeViewW) / 2f)
        val maxPanY = max(0f, (safeSrcH * fillScale - safeViewH) / 2f)
        return min(maxPanX, maxPanX) to maxPanY
    }
}
