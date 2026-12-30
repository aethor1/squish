package com.aethor1.squish

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.widget.RemoteViews
import java.time.LocalDateTime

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
            val portrait = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
            val widthKey = if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH
            val heightKey = if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT
            val density = context.resources.displayMetrics.density.coerceAtMost(3f)
            val padding = 14 * density
            val width = (options.getInt(widthKey).takeIf { it > 0 } ?: 300) * density
            val height = (options.getInt(heightKey).takeIf { it > 0 } ?: 160) * density
            val today = squishDay(LocalDateTime.now())
            val days = DayStore.get(context).days.value
            val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(padding, padding)
            val layout = BoardLayout(width - padding * 2, height - padding * 2, 2 * density)
            TilePainter(Skin.of(context)).board(canvas, layout, today.year, days, today)

            val views = RemoteViews(context.packageName, R.layout.year_widget)
            views.setImageViewBitmap(R.id.board, bitmap)
            val mood = days[today]?.let { "Today is ${Mood.entries[it.mood].word}" } ?: "Today isn't colored yet"
            views.setContentDescription(R.id.board, "Squish ${today.year} board. $mood. Open Squish.")
            val open = Intent(context, MainActivity::class.java)
            views.setOnClickPendingIntent(
                R.id.board,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            manager.updateAppWidget(id, views)
        }
    }
}
