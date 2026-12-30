package com.aethor1.squish

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import java.time.LocalDate
import java.time.YearMonth

private val moodColors = intArrayOf(
    0xFFE8476A.toInt(),
    0xFFF9804B.toInt(),
    0xFFFFB534.toInt(),
    0xFFE3DC52.toInt(),
    0xFF74CF6C.toInt(),
    0xFF33C1B5.toInt(),
    0xFF5695FA.toInt(),
)
const val INK = 0xFF2A1F4A.toInt()

class Skin(val mat: Int, val blank: Int, val blankSide: Int, val text: Int, val quiet: Int) {
    fun face(mood: Float?): Int {
        if (mood == null) return blank
        val low = mood.toInt().coerceIn(moodColors.indices)
        val high = (low + 1).coerceAtMost(moodColors.lastIndex)
        return ColorUtils.blendARGB(moodColors[low], moodColors[high], (mood - low).coerceIn(0f, 1f))
    }

    fun side(mood: Float?): Int = if (mood == null) blankSide else ColorUtils.blendARGB(face(mood), 0xFF35206B.toInt(), 0.34f)

    companion object {
        val Day = Skin(0xFFDCE3F7.toInt(), 0xFFF5F7FF.toInt(), 0xFFB7C1E2.toInt(), 0xFF232859.toInt(), 0xFF50588C.toInt())
        val Night = Skin(0xFF262A54.toInt(), 0xFF3D437D.toInt(), 0xFF1A1D3F.toInt(), 0xFFEFF1FF.toInt(), 0xFFB0B7E6.toInt())

        fun of(context: Context): Skin {
            val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (mode == Configuration.UI_MODE_NIGHT_YES) Night else Day
        }
    }
}

class TilePainter(private val skin: Skin) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun tile(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        height: Float,
        mood: Int?,
        press: Float = 0f,
        scale: Float = 1f,
        marked: Boolean = false,
    ) {
        val grow = scale * (1f + press * 0.06f)
        val w = width * grow
        val h = height * scale
        val x = left - (w - width) / 2
        val y = top - (h - height) / 2
        val depth = h * 0.2f
        val sink = depth * press.coerceIn(-0.6f, 0.92f)
        val corner = minOf(w, h) * 0.36f
        val value = mood?.toFloat()
        fill.color = skin.side(value)
        canvas.drawRoundRect(x, y + depth * 0.9f + sink * 0.5f, x + w, y + h, corner, corner, fill)
        fill.color = skin.face(value)
        canvas.drawRoundRect(x, y + sink, x + w, y + h - depth + sink, corner, corner, fill)
        fill.color = ColorUtils.setAlphaComponent(0xFFFFFFFF.toInt(), if (mood == null) 36 else 92)
        canvas.drawRoundRect(x + w * 0.16f, y + h * 0.1f + sink, x + w * 0.62f, y + h * 0.22f + sink, h * 0.06f, h * 0.06f, fill)
        if (marked) {
            ring.color = skin.text
            val out = minOf(w, h) * 0.1f
            ring.strokeWidth = out * 1.1f
            canvas.drawRoundRect(x - out, y - out + sink, x + w + out, y + h + out, corner + out, corner + out, ring)
        }
    }

    fun board(canvas: Canvas, layout: BoardLayout, year: Int, days: Map<LocalDate, Day>, marked: LocalDate?) {
        for (month in 1..12) for (day in 1..YearMonth.of(year, month).lengthOfMonth()) {
            val date = LocalDate.of(year, month, day)
            tile(
                canvas,
                layout.left(month, day),
                layout.top(month, day),
                layout.tileWidth,
                layout.tileHeight,
                days[date]?.mood,
                marked = date == marked,
            )
        }
    }
}
