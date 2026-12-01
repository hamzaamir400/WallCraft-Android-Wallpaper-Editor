package com.example.ui.components

import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.hypot
import kotlin.math.min

/**
 * Restrained, touch- and motion-responsive ambient studio backdrop.
 * Adapts cleanly to both Normal (Light) and Dark modes while keeping
 * LocalContentColor synchronized with MaterialTheme.colorScheme.onBackground.
 */
@Composable
fun StudioAmbientBackground(
    focusShift: Float = 0f,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val isDark = bg.luminance() < 0.5f
    val primaryAccent = MaterialTheme.colorScheme.primary
    val tertiaryAccent = MaterialTheme.colorScheme.tertiary
    val inkColor = MaterialTheme.colorScheme.onBackground

    val topGradientColor = if (isDark) Color(0xFF141926) else Color(0xFFF6F8FC)
    val bottomGradientColor = if (isDark) Color(0xFF1F273B) else Color(0xFFE2E8F4)

    val infiniteTransition = rememberInfiniteTransition(label = "studio_ambient")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 10000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ambient_drift"
    )

    var touchNormalized by remember { mutableStateOf(Offset(0.35f, 0.24f)) }
    var isPressed by remember { mutableStateOf(false) }

    val smoothTouch by animateOffsetAsState(
        targetValue = touchNormalized,
        animationSpec = spring(stiffness = 90f, dampingRatio = 0.82f),
        label = "touch_follow"
    )
    val pressIntensity by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spring(stiffness = 160f, dampingRatio = 0.78f),
        label = "press_intensity"
    )

    CompositionLocalProvider(LocalContentColor provides inkColor) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        isPressed = true
                        touchNormalized = Offset(
                            x = (down.position.x / w).coerceIn(0.05f, 0.95f),
                            y = (down.position.y / h).coerceIn(0.05f, 0.95f)
                        )
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull()
                            if (change != null && change.pressed) {
                                touchNormalized = Offset(
                                    x = (change.position.x / w).coerceIn(0.05f, 0.95f),
                                    y = (change.position.y / h).coerceIn(0.05f, 0.95f)
                                )
                            }
                        } while (event.changes.any { it.pressed })
                        isPressed = false
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val minDim = min(w, h)

                // 1. Tonal gradient canvas base
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(topGradientColor, bottomGradientColor)
                    )
                )

                // 2. Primary responsive spotlight following touch & drift
                val spotlightCenter = Offset(
                    x = w * (smoothTouch.x + (drift - 0.5f) * 0.14f + focusShift * 0.12f),
                    y = h * (smoothTouch.y + (0.5f - drift) * 0.08f)
                )
                val spotlightAlpha = if (isDark) 0.22f + pressIntensity * 0.12f else 0.18f + pressIntensity * 0.10f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryAccent.copy(alpha = spotlightAlpha),
                            primaryAccent.copy(alpha = spotlightAlpha * 0.35f),
                            Color.Transparent
                        ),
                        center = spotlightCenter,
                        radius = minDim * 0.82f
                    ),
                    radius = minDim * 0.82f,
                    center = spotlightCenter
                )

                // 3. Cool slate/teal counterweight glow
                val mistCenter = Offset(
                    x = w * (0.84f - drift * 0.18f - focusShift * 0.1f),
                    y = h * (0.76f - drift * 0.10f)
                )
                val mistAlpha = if (isDark) 0.18f else 0.15f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            tertiaryAccent.copy(alpha = mistAlpha),
                            tertiaryAccent.copy(alpha = mistAlpha * 0.3f),
                            Color.Transparent
                        ),
                        center = mistCenter,
                        radius = minDim * 0.80f
                    ),
                    radius = minDim * 0.80f,
                    center = mistCenter
                )

                // 4. Touch ripple ring when interacting
                if (pressIntensity > 0.02f) {
                    val ringCenter = Offset(w * smoothTouch.x, h * smoothTouch.y)
                    drawCircle(
                        color = primaryAccent.copy(alpha = 0.24f * pressIntensity),
                        radius = minDim * (0.14f + 0.12f * pressIntensity),
                        center = ringCenter,
                        style = Stroke(width = 2.4f)
                    )
                }

                // 5. Undulating studio contour waves bending subtly with drift & touch
                for (i in 0 until 3) {
                    val baseY = h * (0.28f + i * 0.24f)
                    val bend = (smoothTouch.y - 0.5f) * 90f + (drift - 0.5f) * (50f + i * 18f)
                    val path = Path().apply {
                        moveTo(0f, baseY + bend * 0.3f)
                        cubicTo(
                            w * 0.32f,
                            baseY - 70f + bend,
                            w * 0.68f,
                            baseY + 80f - bend * 0.6f,
                            w,
                            baseY - 25f + bend * 0.4f
                        )
                    }
                    val ribbonColor = if (i == 1) primaryAccent else inkColor
                    val ribbonAlpha = if (isDark) 0.10f - i * 0.015f else 0.09f - i * 0.015f
                    drawPath(
                        path = path,
                        color = ribbonColor.copy(alpha = ribbonAlpha.coerceAtLeast(0.035f)),
                        style = Stroke(width = 1.6f)
                    )
                }

                // 6. Responsive dot-matrix texture illuminated near the pointer spotlight
                val spacing = (minDim / 11f).coerceIn(48f, 76f)
                val spotlightRadius = minDim * 0.55f
                val baseDotAlpha = if (isDark) 0.08f else 0.09f
                var gx = spacing * 0.5f
                while (gx < w) {
                    var gy = spacing * 0.5f
                    while (gy < h) {
                        val dist = hypot(gx - spotlightCenter.x, gy - spotlightCenter.y)
                        val proximity = (1f - (dist / spotlightRadius)).coerceIn(0f, 1f)
                        val dotAlpha = baseDotAlpha + proximity * (0.26f + pressIntensity * 0.14f)
                        val dotRadius = 1.5f + proximity * 1.4f
                        val dotColor = if (proximity > 0.35f) primaryAccent else inkColor
                        drawCircle(
                            color = dotColor.copy(alpha = dotAlpha),
                            radius = dotRadius,
                            center = Offset(gx, gy)
                        )
                        gy += spacing
                    }
                    gx += spacing
                }
            }

            content()
        }
    }
}
