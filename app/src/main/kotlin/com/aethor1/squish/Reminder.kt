package com.aethor1.squish

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.edit
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object Reminder {
    val DEFAULT: LocalTime = LocalTime.of(22, 0)
    const val NOTIFICATION = 1
    private const val KEY = "reminder_minute"
    private const val ASKED = "asked_to_notify"
    private const val OFF = -1
    private const val CHANNEL = "nightly"
    private const val TEN_MINUTES = 10 * 60 * 1000L
    private val tiles = intArrayOf(R.id.mood0, R.id.mood1, R.id.mood2, R.id.mood3, R.id.mood4, R.id.mood5, R.id.mood6)

    private fun settings(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun time(context: Context): LocalTime? =
        settings(context).getInt(KEY, DEFAULT.toSecondOfDay() / 60).takeIf { it != OFF }?.let { LocalTime.of(it / 60, it % 60) }

    fun set(context: Context, time: LocalTime?) {
        settings(context).edit { putInt(KEY, time?.let { it.toSecondOfDay() / 60 } ?: OFF) }
        arm(context)
    }

    fun canNotify(context: Context) = manager(context).areNotificationsEnabled()

    fun shouldAsk(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 33 || time(context) == null || canNotify(context) || settings(context).getBoolean(ASKED, false)) return false
        settings(context).edit { putBoolean(ASKED, true) }
        return true
    }

    fun arm(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val rings = List(2) { PendingIntent.getBroadcast(context, it, intent(context, ReminderReceiver.RING), PendingIntent.FLAG_IMMUTABLE) }
        val time = time(context)
        if (time == null) {
            rings.forEach(alarms::cancel)
            return
        }
        val at = nextReminder(LocalDateTime.now(), time).atZone(ZoneId.systemDefault()).withLaterOffsetAtOverlap().toInstant().toEpochMilli()
        alarms.setWindow(AlarmManager.RTC_WAKEUP, at, TEN_MINUTES, rings[0])
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, rings[1])
    }

    private fun intent(context: Context, action: String, date: LocalDate? = null, mood: Int? = null) =
        Intent(context, ReminderReceiver::class.java).setAction(action).setData(date?.let { Uri.parse("squish:$it/${mood ?: ""}") })

    fun show(context: Context, date: LocalDate, quiet: Boolean = false) {
        if (!canNotify(context)) return
        val store = DayStore.get(context)
        val day = store.days.value[date]
        val note = day?.note ?: store.draft(date).orEmpty()
        val title = when {
            day != null -> Mood.entries[day.mood].word
            note.isNotEmpty() -> "Got your note"
            else -> "How was today?"
        }
        val text = when {
            day != null && note.isNotBlank() -> "Saved. See you tomorrow night."
            day != null -> "Add a few words so you remember why."
            note.isNotEmpty() -> "Now pick a color to save it."
            else -> "Pick a color and add a few words."
        }
        val finished = day != null && note.isNotBlank()
        manager(context).createNotificationChannel(NotificationChannel(CHANNEL, "Nightly reminder", NotificationManager.IMPORTANCE_DEFAULT))
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .setSilent(quiet)
        if (finished) builder.setTimeoutAfter(4000)
        if (day == null) builder.setStyle(NotificationCompat.DecoratedCustomViewStyle()).setCustomBigContentView(moods(context, date, title, text))
        if (note.isBlank()) builder.addAction(reply(context, date))
        manager(context).notify(NOTIFICATION, builder.build())
    }

    private fun moods(context: Context, date: LocalDate, title: String, text: String): RemoteViews {
        val density = context.resources.displayMetrics.density
        val painter = TilePainter(Skin.of(context))
        return RemoteViews(context.packageName, R.layout.reminder_moods).apply {
            setTextViewText(R.id.title, title)
            setTextViewText(R.id.text, text)
            tiles.forEachIndexed { mood, id ->
                val bitmap = Bitmap.createBitmap((40 * density).toInt(), (32 * density).toInt(), Bitmap.Config.ARGB_8888)
                painter.tile(Canvas(bitmap), density, density, 38 * density, 30 * density, mood)
                setImageViewBitmap(id, bitmap)
                setContentDescription(id, Mood.entries[mood].word)
                setOnClickPendingIntent(
                    id,
                    PendingIntent.getBroadcast(context, 0, intent(context, ReminderReceiver.MOOD, date, mood), PendingIntent.FLAG_IMMUTABLE),
                )
            }
        }
    }

    private fun reply(context: Context, date: LocalDate): NotificationCompat.Action {
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val send = PendingIntent.getBroadcast(context, 0, intent(context, ReminderReceiver.NOTE, date), mutable or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Action.Builder(0, "Add a note", send)
            .addRemoteInput(RemoteInput.Builder(ReminderReceiver.NOTE).setLabel("A few words about why").build())
            .build()
    }
}

fun nextReminder(now: LocalDateTime, time: LocalTime): LocalDateTime =
    now.toLocalDate().atTime(time).let { if (it > now) it else it.plusDays(1) }

fun needsReminder(day: Day?): Boolean = day == null || day.note.isBlank()

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = DayStore.get(context)
        val (date, mood) = intent.data?.schemeSpecificPart?.split("/").orEmpty().let { it.getOrNull(0) to it.getOrNull(1) }
        when (intent.action) {
            RING -> {
                val today = squishDay(LocalDateTime.now())
                if (needsReminder(store.days.value[today])) Reminder.show(context, today)
                Reminder.arm(context)
            }
            MOOD -> {
                store.setMood(LocalDate.parse(date), mood!!.toInt())
                Reminder.show(context, LocalDate.parse(date), quiet = true)
            }
            NOTE -> {
                val note = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(NOTE)?.toString()?.trim().orEmpty()
                if (note.isNotEmpty()) store.setNote(LocalDate.parse(date), note.take(NOTE_LIMIT))
                Reminder.show(context, LocalDate.parse(date), quiet = true)
            }
            else -> Reminder.arm(context)
        }
        val pending = goAsync()
        store.afterSaving { pending.finish() }
    }

    companion object {
        const val RING = "com.aethor1.squish.RING"
        const val MOOD = "com.aethor1.squish.MOOD"
        const val NOTE = "com.aethor1.squish.NOTE"
    }
}
