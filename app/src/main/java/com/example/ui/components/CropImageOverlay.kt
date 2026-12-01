package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.CropAspectMode
import com.example.data.local.NormalizedCropRect
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private enum class CropDragHandle {
    NONE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    MOVE
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CropImageOverlay(
    sourceBitmap: Bitmap,
    rotationDegrees: Int,
    initialCropRect: NormalizedCropRect,
    initialAspectMode: CropAspectMode,
    targetWidth: Int,
    targetHeight: Int,
    onApplyCrop: (NormalizedCropRect, CropAspectMode) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rotatedPreview = remember(sourceBitmap, rotationDegrees) {
        val norm = ((rotationDegrees % 360) + 360) % 360
        if (norm == 0) {
            sourceBitmap
        } else {
            val matrix = Matrix().apply { postRotate(norm.toFloat()) }
            Bitmap.createBitmap(sourceBitmap, 0, 0, sourceBitmap.width, sourceBitmap.height, matrix, true)
        }
    }

    DisposableEffect(rotatedPreview) {
        onDispose {
            if (rotatedPreview !== sourceBitmap && !rotatedPreview.isRecycled) {
                rotatedPreview.recycle()
            }
        }
    }

    var cropRect by remember(initialCropRect) { mutableStateOf(initialCropRect.clamped()) }
    var selectedAspect by remember(initialAspectMode) { mutableStateOf(initialAspectMode) }

    val imgWidth = rotatedPreview.width.toFloat().coerceAtLeast(1f)
    val imgHeight = rotatedPreview.height.toFloat().coerceAtLeast(1f)
    val imgAspect = imgWidth / imgHeight

    fun snapCropToAspect(mode: CropAspectMode) {
        selectedAspect = mode
        val desiredRatio = mode.targetRatio(targetWidth, targetHeight) ?: return
        // Convert pixel aspect ratio into normalized image coordinates:
        // (normW * imgWidth) / (normH * imgHeight) = desiredRatio
        // => normW / normH = desiredRatio / imgAspect
        val normRatio = desiredRatio / imgAspect
        val newNormW: Float
        val newNormH: Float
        if (normRatio >= 1f) {
            newNormW = 0.88f
            newNormH = (newNormW / normRatio).coerceIn(0.15f, 0.88f)
        } else {
            newNormH = 0.88f
            newNormW = (newNormH * normRatio).coerceIn(0.15f, 0.88f)
        }
        val cx = (cropRect.left + cropRect.right) / 2f
        val cy = (cropRect.top + cropRect.bottom) / 2f
        val left = (cx - newNormW / 2f).coerceIn(0f, 1f - newNormW)
        val top = (cy - newNormH / 2f).coerceIn(0f, 1f - newNormH)
        cropRect = NormalizedCropRect(
            left = left,
            top = top,
            right = left + newNormW,
            bottom = top + newNormH
        ).clamped()
    }

    val handleHitRadiusPx = with(LocalDensity.current) { 36.dp.toPx() }
    val accentColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Drag corners to resize or drag inside to reposition crop area.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0E1118))
                .testTag("crop_stage"),
            contentAlignment = Alignment.Center
        ) {
            val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val boxAspect = boxW / boxH

            val drawnW: Float
            val drawnH: Float
            if (imgAspect > boxAspect) {
                drawnW = boxW
                drawnH = boxW / imgAspect
            } else {
                drawnH = boxH
                drawnW = boxH * imgAspect
            }
            val imgLeft = (boxW - drawnW) / 2f
            val imgTop = (boxH - drawnH) / 2f

            Image(
                bitmap = rotatedPreview.asImageBitmap(),
                contentDescription = "Image to crop",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(selectedAspect, imgLeft, imgTop, drawnW, drawnH) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val rLeft = imgLeft + cropRect.left * drawnW
                                val rTop = imgTop + cropRect.top * drawnH
                                val rRight = imgLeft + cropRect.right * drawnW
                                val rBottom = imgTop + cropRect.bottom * drawnH

                                val dTL = hypot(start.x - rLeft, start.y - rTop)
                                val dTR = hypot(start.x - rRight, start.y - rTop)
                                val dBL = hypot(start.x - rLeft, start.y - rBottom)
                                val dBR = hypot(start.x - rRight, start.y - rBottom)

                                val minDist = min(min(dTL, dTR), min(dBL, dBR))
                                activeHandle = when {
                                    minDist <= handleHitRadiusPx -> when (minDist) {
                                        dTL -> CropDragHandle.TOP_LEFT
                                        dTR -> CropDragHandle.TOP_RIGHT
                                        dBL -> CropDragHandle.BOTTOM_LEFT
                                        else -> CropDragHandle.BOTTOM_RIGHT
                                    }
                                    start.x in rLeft..rRight && start.y in rTop..rBottom -> CropDragHandle.MOVE
                                    else -> CropDragHandle.NONE
                                }
                            },
                            onDragEnd = { activeHandle = CropDragHandle.NONE },
                            onDragCancel = { activeHandle = CropDragHandle.NONE },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / drawnW.coerceAtLeast(1f)
                                val dy = dragAmount.y / drawnH.coerceAtLeast(1f)
                                val minSize = 0.14f

                                val current = cropRect
                                val lockedRatio = selectedAspect.targetRatio(targetWidth, targetHeight)

                                cropRect = when (activeHandle) {
                                    CropDragHandle.MOVE -> {
                                        val w = current.width
                                        val h = current.height
                                        val nextL = (current.left + dx).coerceIn(0f, 1f - w)
                                        val nextT = (current.top + dy).coerceIn(0f, 1f - h)
                                        NormalizedCropRect(nextL, nextT, nextL + w, nextT + h)
                                    }
                                    CropDragHandle.TOP_LEFT -> {
                                        val nextL = (current.left + dx).coerceIn(0f, current.right - minSize)
                                        val nextT = if (lockedRatio == null) {
                                            (current.top + dy).coerceIn(0f, current.bottom - minSize)
                                        } else {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetH = ((current.right - nextL) / normRatio).coerceAtLeast(minSize)
                                            (current.bottom - targetH).coerceIn(0f, current.bottom - minSize)
                                        }
                                        val adjustedL = if (lockedRatio != null) {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetW = (current.bottom - nextT) * normRatio
                                            (current.right - targetW).coerceIn(0f, current.right - minSize)
                                        } else nextL
                                        NormalizedCropRect(adjustedL, nextT, current.right, current.bottom).clamped()
                                    }
                                    CropDragHandle.TOP_RIGHT -> {
                                        val nextR = (current.right + dx).coerceIn(current.left + minSize, 1f)
                                        val nextT = if (lockedRatio == null) {
                                            (current.top + dy).coerceIn(0f, current.bottom - minSize)
                                        } else {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetH = ((nextR - current.left) / normRatio).coerceAtLeast(minSize)
                                            (current.bottom - targetH).coerceIn(0f, current.bottom - minSize)
                                        }
                                        val adjustedR = if (lockedRatio != null) {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetW = (current.bottom - nextT) * normRatio
                                            (current.left + targetW).coerceIn(current.left + minSize, 1f)
                                        } else nextR
                                        NormalizedCropRect(current.left, nextT, adjustedR, current.bottom).clamped()
                                    }
                                    CropDragHandle.BOTTOM_LEFT -> {
                                        val nextL = (current.left + dx).coerceIn(0f, current.right - minSize)
                                        val nextB = if (lockedRatio == null) {
                                            (current.bottom + dy).coerceIn(current.top + minSize, 1f)
                                        } else {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetH = ((current.right - nextL) / normRatio).coerceAtLeast(minSize)
                                            (current.top + targetH).coerceIn(current.top + minSize, 1f)
                                        }
                                        val adjustedL = if (lockedRatio != null) {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetW = (nextB - current.top) * normRatio
                                            (current.right - targetW).coerceIn(0f, current.right - minSize)
                                        } else nextL
                                        NormalizedCropRect(adjustedL, current.top, current.right, nextB).clamped()
                                    }
                                    CropDragHandle.BOTTOM_RIGHT -> {
                                        val nextR = (current.right + dx).coerceIn(current.left + minSize, 1f)
                                        val nextB = if (lockedRatio == null) {
                                            (current.bottom + dy).coerceIn(current.top + minSize, 1f)
                                        } else {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetH = ((nextR - current.left) / normRatio).coerceAtLeast(minSize)
                                            (current.top + targetH).coerceIn(current.top + minSize, 1f)
                                        }
                                        val adjustedR = if (lockedRatio != null) {
                                            val normRatio = lockedRatio / imgAspect
                                            val targetW = (nextB - current.top) * normRatio
                                            (current.left + targetW).coerceIn(current.left + minSize, 1f)
                                        } else nextR
                                        NormalizedCropRect(current.left, current.top, adjustedR, nextB).clamped()
                                    }
                                    CropDragHandle.NONE -> current
                                }
                            }
                        )
                    }
            ) {
                val cLeft = imgLeft + cropRect.left * drawnW
                val cTop = imgTop + cropRect.top * drawnH
                val cRight = imgLeft + cropRect.right * drawnW
                val cBottom = imgTop + cropRect.bottom * drawnH
                val cWidth = max(1f, cRight - cLeft)
                val cHeight = max(1f, cBottom - cTop)

                val cropPath = Path().apply {
                    addRect(Rect(cLeft, cTop, cRight, cBottom))
                }

                // Dim outside crop rectangle
                clipPath(cropPath, clipOp = ClipOp.Difference) {
                    drawRect(
                        color = Color.Black.copy(alpha = 0.62f),
                        topLeft = Offset(imgLeft, imgTop),
                        size = Size(drawnW, drawnH)
                    )
                }

                // Rule of thirds lines inside crop rect
                for (step in 1..2) {
                    val x = cLeft + cWidth * (step / 3f)
                    val y = cTop + cHeight * (step / 3f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.42f),
                        start = Offset(x, cTop),
                        end = Offset(x, cBottom),
                        strokeWidth = 1.2f
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.42f),
                        start = Offset(cLeft, y),
                        end = Offset(cRight, y),
                        strokeWidth = 1.2f
                    )
                }

                // Outer crisp border
                drawRect(
                    color = Color.White,
                    topLeft = Offset(cLeft, cTop),
                    size = Size(cWidth, cHeight),
                    style = Stroke(width = 2.4f)
                )

                // Bold corner L-handles
                val arm = min(28f, min(cWidth, cHeight) * 0.28f)
                val strokeW = 6f
                // Top-left
                drawLine(accentColor, Offset(cLeft, cTop), Offset(cLeft + arm, cTop), strokeW)
                drawLine(accentColor, Offset(cLeft, cTop), Offset(cLeft, cTop + arm), strokeW)
                // Top-right
                drawLine(accentColor, Offset(cRight - arm, cTop), Offset(cRight, cTop), strokeW)
                drawLine(accentColor, Offset(cRight, cTop), Offset(cRight, cTop + arm), strokeW)
                // Bottom-left
                drawLine(accentColor, Offset(cLeft, cBottom), Offset(cLeft + arm, cBottom), strokeW)
                drawLine(accentColor, Offset(cLeft, cBottom - arm), Offset(cLeft, cBottom), strokeW)
                // Bottom-right
                drawLine(accentColor, Offset(cRight - arm, cBottom), Offset(cRight, cBottom), strokeW)
                drawLine(accentColor, Offset(cRight, cBottom - arm), Offset(cRight, cBottom), strokeW)
            }
        }

        // Aspect Ratio options
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                CropAspectMode.FREE,
                CropAspectMode.FILL_SCREEN,
                CropAspectMode.TALL_9_16,
                CropAspectMode.PORTRAIT_4_5,
                CropAspectMode.SQUARE_1_1
            ).forEach { mode ->
                FilterChip(
                    selected = selectedAspect == mode,
                    onClick = {
                        if (mode == CropAspectMode.FREE) {
                            selectedAspect = CropAspectMode.FREE
                        } else {
                            snapCropToAspect(mode)
                        }
                    },
                    label = { Text(mode.displayName) },
                    modifier = Modifier.testTag("crop_aspect_${mode.name.lowercase()}")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    selectedAspect = CropAspectMode.FREE
                    cropRect = NormalizedCropRect()
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("crop_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Reset")
            }

            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("crop_cancel_button")
            ) {
                Text("Cancel")
            }

            Button(
                onClick = { onApplyCrop(cropRect.clamped(), selectedAspect) },
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp)
                    .testTag("crop_apply_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Apply Crop")
            }
        }
    }
}
