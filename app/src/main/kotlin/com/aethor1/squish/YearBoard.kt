package com.aethor1.squish

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

class Splash(val date: LocalDate, val strength: Float = 1f)

private class BoardMotion {
    val press = FloatArray(TILES)
    val pressSpeed = FloatArray(TILES)
    val grow = FloatArray(TILES)
    val growSpeed = FloatArray(TILES)
    var finger: LocalDate? = null
    var wave: Splash? = null
    var waveAge = 0f
    var awake by mutableStateOf(false)
    var frame by mutableLongStateOf(0L)

    fun step(dt: Float, layout: BoardLayout, year: Int) {
        val before = waveAge
        waveAge += dt
        var moving = false
        val source = wave
        for (month in 1..12) for (day in 1..YearMonth.of(year, month).lengthOfMonth()) {
            val i = slot(month, day)
            val target = finger?.let { (1f - distance(layout, it, month, day) / 2.4f).coerceAtLeast(0f) } ?: 0f
            if (source != null) {
                val away = distance(layout, source.date, month, day)
                val arrives = away * 0.03f
                if (arrives >= before && arrives < waveAge) pressSpeed[i] += 15f * source.strength * exp(-away / 9f)
            }
            pressSpeed[i] += ((target - press[i]) * 460f - pressSpeed[i] * 15f) * dt
            press[i] += pressSpeed[i] * dt
            growSpeed[i] += (-grow[i] * 380f - growSpeed[i] * 14f) * dt
            grow[i] += growSpeed[i] * dt
            if (abs(target - press[i]) + abs(grow[i]) > 0.004f || abs(pressSpeed[i]) + abs(growSpeed[i]) > 0.04f) moving = true
        }
        if (source != null && waveAge > 1.6f) wave = null
        if (!moving && wave == null) awake = false
        frame++
    }

    private fun distance(layout: BoardLayout, from: LocalDate, month: Int, day: Int): Float {
        val dx = layout.left(from.monthValue, from.dayOfMonth) - layout.left(month, day)
        val dy = layout.top(from.monthValue, from.dayOfMonth) - layout.top(month, day)
        return hypot(dx, dy) / maxOf(layout.tileWidth, layout.tileHeight)
    }

    companion object {
        const val TILES = 12 * 31
        fun slot(month: Int, day: Int) = (month - 1) * 31 + day - 1
    }
}

fun Modifier.focusRing(skin: Skin) = composed {
    var focused by remember { mutableStateOf(false) }
    onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(3.dp, Color(skin.text), RoundedCornerShape(14.dp)) else Modifier)
}

@Composable
fun YearBoard(
    year: Int,
    days: Map<LocalDate, Day>,
    today: LocalDate,
    selected: LocalDate,
    shownUntil: LocalDate?,
    splash: Splash?,
    calm: Boolean,
    skin: Skin,
    onSelect: (LocalDate) -> Unit,
    onTooEarly: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val painter = remember(skin) { TilePainter(skin) }
    val letters = remember(skin) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = skin.quiet
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 11.dp.toPx() }
            typeface = ResourcesCompat.getFont(context, R.font.bricolage) ?: Typeface.DEFAULT_BOLD
        }
    }
    val margin = with(density) { 18.dp.toPx() }
    val gap = with(density) { 3.dp.toPx() }
    val motion = remember { BoardMotion() }
    var layout by remember { mutableStateOf<BoardLayout?>(null) }
    var corner by remember { mutableStateOf(Offset.Zero) }
    val currentSelected by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    val tooEarly by rememberUpdatedState(onTooEarly)

    LaunchedEffect(splash) {
        if (splash == null || splash.date.year != year || calm) return@LaunchedEffect
        val i = BoardMotion.slot(splash.date.monthValue, splash.date.dayOfMonth)
        motion.grow[i] = 1.3f * splash.strength
        motion.growSpeed[i] = 0f
        motion.wave = splash
        motion.waveAge = 0f
        motion.awake = true
    }

    LaunchedEffect(shownUntil) {
        if (shownUntil == null || calm || shownUntil !in days) return@LaunchedEffect
        motion.grow[BoardMotion.slot(shownUntil.monthValue, shownUntil.dayOfMonth)] = 0.7f
        motion.awake = true
    }

    LaunchedEffect(motion.awake, year, layout) {
        val board = layout ?: return@LaunchedEffect
        var last = 0L
        while (motion.awake) withFrameNanos { now ->
            val dt = if (last == 0L) 0.008f else ((now - last) / 1e9f).coerceIn(0f, 0.032f)
            last = now
            motion.step(dt / 2, board, year)
            motion.step(dt / 2, board, year)
        }
    }

    val colored = days.keys.count { it.year == year }
    Canvas(
        modifier
            .semantics {
                contentDescription = "$year board, $colored days colored. ${describe(selected, days[selected])}"
                customActions = listOf(
                    CustomAccessibilityAction("Previous day") {
                        select(currentSelected.minusDays(1))
                        true
                    },
                    CustomAccessibilityAction("Next day") {
                        if (currentSelected < today) select(currentSelected.plusDays(1)) else tooEarly()
                        true
                    },
                )
            }
            .onGloballyPositioned { corner = it.positionInRoot() }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                val across = layout?.sideways == true
                val next = when (it.key) {
                    Key.DirectionUp -> if (across) selected.minusMonths(1) else selected.minusDays(1)
                    Key.DirectionDown -> if (across) selected.plusMonths(1) else selected.plusDays(1)
                    Key.DirectionLeft -> if (across) selected.minusDays(1) else selected.minusMonths(1)
                    Key.DirectionRight -> if (across) selected.plusDays(1) else selected.plusMonths(1)
                    else -> return@onKeyEvent false
                }
                if (next > today) tooEarly() else select(next)
                true
            }
            .focusRing(skin)
            .focusable()
            .pointerInput(year, today) {
                fun touch(at: Offset, first: Boolean) {
                    val board = layout ?: return
                    val date = board.dateAt(year, at.x - (size.width - board.width), at.y - (size.height - board.height))
                    if (date == motion.finger) return
                    motion.finger = date
                    motion.awake = true
                    if (date > today) {
                        if (first) tooEarly()
                    } else {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        select(date)
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = corner
                    touch(down.position, true)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            touch(change.position + corner - start, false)
                            change.consume()
                        }
                    } finally {
                        motion.finger = null
                        motion.awake = true
                    }
                }
            },
    ) {
        motion.frame
        val sideways = size.width > size.height
        val left = if (sideways) margin else 0f
        val top = if (sideways) 0f else margin
        val board = layout?.takeIf { it.width == size.width - left && it.height == size.height - top && it.sideways == sideways }
            ?: BoardLayout(size.width - left, size.height - top, gap, sideways).also { layout = it }
        drawIntoCanvas { target ->
            val canvas = target.nativeCanvas
            for (month in 1..12) {
                val name = "JFMAMJJASOND".substring(month - 1, month)
                if (sideways) {
                    val middle = board.top(month, 1) + board.tileHeight / 2 + letters.textSize * 0.35f
                    canvas.drawText(name, margin * 0.4f, middle, letters)
                } else {
                    canvas.drawText(name, board.left(month, 1) + board.tileWidth / 2, letters.textSize, letters)
                }
            }
            canvas.save()
            canvas.translate(left, top)
            var growing: MutableList<LocalDate>? = null
            fun tile(date: LocalDate) {
                val i = BoardMotion.slot(date.monthValue, date.dayOfMonth)
                painter.tile(
                    canvas,
                    board.left(date.monthValue, date.dayOfMonth),
                    board.top(date.monthValue, date.dayOfMonth),
                    board.tileWidth,
                    board.tileHeight,
                    if (shownUntil != null && date > shownUntil) null else days[date]?.mood,
                    motion.press[i],
                    1f + motion.grow[i],
                    date == selected && shownUntil == null,
                )
            }
            for (month in 1..12) for (day in 1..YearMonth.of(year, month).lengthOfMonth()) {
                val date = LocalDate.of(year, month, day)
                if (date == selected || motion.grow[BoardMotion.slot(month, day)] > 0.02f) {
                    growing = (growing ?: mutableListOf()).apply { add(date) }
                } else {
                    tile(date)
                }
            }
            growing?.forEach(::tile)
            canvas.restore()
        }
    }
}
