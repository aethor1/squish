package com.aethor1.squish

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object Reminder {
    private const val KEY = "reminder_minute"
    private const val CHANNEL = "nightly"
    const val NOTIFICATION = 1

    private fun settings(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun time(context: Context): LocalTime? =
        settings(context).getInt(KEY, -1).takeIf { it >= 0 }?.let { LocalTime.of(it / 60, it % 60) }

    fun set(context: Context, time: LocalTime?) {
        settings(context).edit { if (time == null) remove(KEY) else putInt(KEY, time.hour * 60 + time.minute) }
        arm(context)
    }

    fun arm(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.RING),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val time = time(context)
        if (time == null) {
            alarms.cancel(ring)
            return
        }
        val at = nextReminder(LocalDateTime.now(), time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring)
    }

    fun canNotify(context: Context) = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(context: Context) {
        if (!canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Nightly reminder", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        manager.notify(
            NOTIFICATION,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("How was today?")
                .setContentText("Today's tile is still blank.")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }
}

fun nextReminder(now: LocalDateTime, time: LocalTime): LocalDateTime =
    now.toLocalDate().atTime(time).let { if (it > now) it else it.plusDays(1) }

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == RING) {
            val today = squishDay(LocalDateTime.now())
            if (today !in DayStore.get(context).days.value) Reminder.show(context)
        }
        Reminder.arm(context)
    }

    companion object {
        const val RING = "com.aethor1.squish.RING"
    }
}
