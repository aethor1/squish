package com.aethor1.squish

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.widget.RemoteViews
import java.time.LocalDateTime
import kotlin.math.sqrt

class YearWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { draw(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        draw(context, manager, id)
    }

    companion object {
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            manager.getAppWidgetIds(ComponentName(context, YearWidget::class.java)).forEach { draw(context, manager, it) }
        }

        private fun draw(context: Context, manager: AppWidgetManager, id: Int) {
            val options = manager.getAppWidgetOptions(id)
            fun size(key: String, fallback: Int) = (options.getInt(key).takeIf { it > 0 } ?: fallback).toFloat()
            val narrow = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
            val wide = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300)
            val short = size(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)
            val tall = size(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160)
            val screen = context.resources.displayMetrics
            val room = screen.widthPixels.toFloat() * screen.heightPixels
            val density = minOf(screen.density, sqrt(room / (wide * short + narrow * tall)))
            manager.updateAppWidget(
                id,
                RemoteViews(views(context, wide, short, density), views(context, narrow, tall, density)),
            )
        }

        private fun views(context: Context, width: Float, height: Float, density: Float): RemoteViews {
            val today = squishDay(LocalDateTime.now())
            val days = DayStore.get(context).days.value
            val skin = Skin.of(context)
            val bitmap = Bitmap.createBitmap((width * density).toInt(), (height * density).toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val mat = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = skin.mat }
            val corner = 24 * density
            canvas.drawRoundRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), corner, corner, mat)
            val padding = 14 * density
            canvas.translate(padding, padding)
            val layout = BoardLayout(bitmap.width - padding * 2, bitmap.height - padding * 2, 2 * density)
            TilePainter(skin).board(canvas, layout, today.year, days, today)

            val mood = days[today]?.let { "Today is ${Mood.entries[it.mood].word}" } ?: "Today isn't colored yet"
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            return RemoteViews(context.packageName, R.layout.year_widget).apply {
                setImageViewBitmap(R.id.board, bitmap)
                setContentDescription(R.id.board, "Squish ${today.year} board. $mood. Open Squish.")
                setOnClickPendingIntent(R.id.board, open)
            }
        }
    }
}
