package com.aethor1.squish

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun MoodTile(
    mood: Int?,
    label: String,
    calm: Boolean,
    skin: Skin,
    onSlide: (Int?) -> Unit,
    onMood: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val press = remember { Animatable(0f) }
    var finger by remember { mutableStateOf(0.5f) }
    var sliding by remember { mutableStateOf<Float?>(null) }
    val painter = remember(skin) { TilePainter(skin) }
    val slide by rememberUpdatedState(onSlide)
    val commit by rememberUpdatedState(onMood)

    val live = sliding
    val target = live ?: mood?.toFloat()
    val settledFace by animateColorAsState(Color(skin.face(target)), tween(180), label = "face")
    val settledSide by animateColorAsState(Color(skin.side(target)), tween(180), label = "side")
    val settledMood by animateFloatAsState(target ?: 3f, spring(0.5f, 420f), label = "mood")
    val face = if (live != null) Color(skin.face(live)) else settledFace
    val side = if (live != null) Color(skin.side(live)) else settledSide
    val asleep = mood == null && live == null
    val breath = if (asleep && !calm) {
        rememberInfiniteTransition(label = "breath").animateFloat(
            0f,
            0.13f,
            infiniteRepeatable(tween(1700), RepeatMode.Reverse),
            label = "breath",
        ).value
    } else {
        0f
    }

    Canvas(
        modifier
            .semantics {
                contentDescription = label
                stateDescription = mood?.let { Mood.entries[it].word } ?: "Not colored yet"
                progressBarRangeInfo = ProgressBarRangeInfo(mood?.toFloat() ?: 3f, 0f..6f, 5)
                setProgress {
                    commit(it.roundToInt().coerceIn(0, 6))
                    true
                }
            }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                val next = when (it.key) {
                    Key.DirectionLeft -> (mood ?: 4) - 1
                    Key.DirectionRight -> (mood ?: 2) + 1
                    else -> return@onKeyEvent false
                }
                commit(next.coerceIn(0, 6))
                true
            }
            .focusRing(skin)
            .focusable()
            .systemGestureExclusion()
            .pointerInput(Unit) {
                fun follow(x: Float) {
                    finger = (x / size.width).coerceIn(0f, 1f)
                    val value = (finger * 7f - 0.5f).coerceIn(0f, 6f)
                    if (sliding?.roundToInt() != value.roundToInt()) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        slide(value.roundToInt())
                    }
                    sliding = value
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    scope.launch { press.animateTo(1f, spring(0.55f, 900f)) }
                    follow(down.position.x)
                    var finished = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                finished = !change.isConsumed
                                break
                            }
                            follow(change.position.x)
                            change.consume()
                        }
                    } finally {
                        val value = sliding
                        sliding = null
                        slide(null)
                        if (finished && value != null) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            commit(value.roundToInt())
                        }
                        scope.launch { press.animateTo(0f, spring(0.24f, 340f)) }
                    }
                }
            },
    ) {
        val strip = 24.dp.toPx()
        jelly(size.width, size.height - strip, press.value + breath, finger, face, side, live ?: settledMood, asleep, if (asleep) Color(skin.quiet) else Color(INK))
        drawIntoCanvas { canvas ->
            val step = size.width / 7f
            val chosen = live?.roundToInt() ?: mood
            repeat(7) { i ->
                val big = i == chosen
                val w = if (big) 26.dp.toPx() else 16.dp.toPx()
                val h = if (big) 15.dp.toPx() else 10.dp.toPx()
                painter.tile(canvas.nativeCanvas, step * (i + 0.5f) - w / 2, size.height - strip * 0.36f - h / 2, w, h, i)
            }
        }
    }
}

@Composable
fun Face(mood: Float, squash: Float, skin: Skin, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        jelly(size.width, size.height, squash, 0.5f, Color(skin.face(mood)), Color(skin.side(mood)), mood, false, Color(INK))
    }
}

private fun DrawScope.jelly(
    width: Float,
    height: Float,
    press: Float,
    finger: Float,
    face: Color,
    side: Color,
    mood: Float,
    asleep: Boolean,
    ink: Color,
) {
    val depth = height * 0.15f
    val room = width * 0.03f
    val left = room * (1f - press)
    val right = width - left
    val top = height * (0.03f + 0.26f * press)
    val bottom = height - depth * (1f - 0.35f * press)
    val dent = height * 0.13f * press
    val radius = height * 0.36f

    fun shape(shift: Float) = Path().apply {
        val t = top + shift
        val b = bottom + shift
        val r = radius.coerceAtMost((b - t) * 0.48f)
        val x = (left + (right - left) * finger).coerceIn(left + r * 2.6f, right - r * 2.6f)
        val bulge = (width * 0.016f * press).coerceAtMost((b - t - r * 2) * 0.4f)
        moveTo(left + r, t)
        cubicTo((left + r + x) / 2, t, (left + r + x) / 2, t + dent, x, t + dent)
        cubicTo((right - r + x) / 2, t + dent, (right - r + x) / 2, t, right - r, t)
        cubicTo(right - r * 0.3f, t, right, t + r * 0.3f, right, t + r)
        quadraticTo(right + bulge, (t + b) / 2, right, b - r)
        cubicTo(right, b - r * 0.3f, right - r * 0.3f, b, right - r, b)
        lineTo(left + r, b)
        cubicTo(left + r * 0.3f, b, left, b - r * 0.3f, left, b - r)
        quadraticTo(left - bulge, (t + b) / 2, left, t + r)
        cubicTo(left, t + r * 0.3f, left + r * 0.3f, t, left + r, t)
        close()
    }

    drawPath(shape(height - bottom), side)
    drawPath(shape(0f), face)
    drawRoundRect(
        Color.White.copy(alpha = 0.42f),
        Offset(left + radius * 0.75f, top + height * 0.09f),
        Size(width * 0.12f, height * 0.055f),
        CornerRadius(height * 0.03f),
    )

    val squash = 1f - 0.35f * press
    val cx = width / 2 + (finger - 0.5f) * width * 0.16f * press
    val cy = (top + bottom) / 2 + dent * 0.35f
    val apart = height * 0.21f
    val eye = height * 0.062f
    val line = Stroke(height * 0.052f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val smile = (mood - 3f) / 3f

    for (direction in listOf(-1f, 1f)) {
        val ex = cx + apart * direction
        val ey = cy - height * 0.08f * squash
        if (asleep) {
            drawPath(
                Path().apply {
                    moveTo(ex - eye * 1.3f, ey)
                    quadraticTo(ex, ey + eye * 1.7f, ex + eye * 1.3f, ey)
                },
                ink,
                style = line,
            )
        } else {
            drawOval(ink, Offset(ex - eye, ey - eye * 1.3f * squash), Size(eye * 2, eye * 2.6f * squash))
            val worry = (-smile - 0.45f).coerceIn(0f, 1f)
            if (worry > 0f) {
                drawLine(
                    ink,
                    Offset(ex - eye * 1.4f * direction, ey - height * (0.13f + 0.1f * worry) * squash),
                    Offset(ex + eye * 1.6f * direction, ey - height * 0.13f * squash),
                    height * 0.044f,
                    StrokeCap.Round,
                )
            }
        }
    }

    val my = cy + height * 0.13f * squash
    val half = height * if (asleep) 0.05f else 0.13f
    val curve = if (asleep) 0f else smile * height * 0.17f * squash
    val mouth = Path().apply {
        moveTo(cx - half, my - curve * 0.35f)
        quadraticTo(cx, my + curve, cx + half, my - curve * 0.35f)
        if (smile > 0.8f && !asleep) close()
    }
    drawPath(mouth, ink, style = line)
    if (smile > 0.8f && !asleep) drawPath(mouth, ink)
}
