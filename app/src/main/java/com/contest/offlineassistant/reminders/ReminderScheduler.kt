package com.contest.offlineassistant.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.contest.offlineassistant.utils.AppLogger

object ReminderScheduler {
    private const val TAG = "ReminderScheduler"
    private const val EXTRA_REMINDER_ID = "reminder_id"

    fun schedule(context: Context, reminder: Reminder): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return try {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                reminder.triggerAtMillis,
                pendingIntent(context, reminder.id)
            )
            true
        } catch (e: SecurityException) {
            AppLogger.e(TAG, "Failed to schedule reminder ${reminder.id}", e)
            false
        }
    }

    fun cancel(context: Context, reminderId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent(context, reminderId))
    }

    fun restore(context: Context) {
        val now = System.currentTimeMillis()
        ReminderStore.load(context).forEach { reminder ->
            if (reminder.triggerAtMillis > now) {
                schedule(context, reminder)
            } else if (ReminderNotifications.show(context, reminder)) {
                ReminderStore.remove(context, reminder.id)
            }
        }
    }

    fun deliver(context: Context, reminderId: String) {
        val reminder = ReminderStore.load(context).firstOrNull { it.id == reminderId } ?: return
        if (ReminderNotifications.show(context, reminder)) {
            ReminderStore.remove(context, reminderId)
        }
    }

    private fun pendingIntent(context: Context, reminderId: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .putExtra(EXTRA_REMINDER_ID, reminderId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, reminderId.hashCode(), intent, flags)
    }

    fun reminderIdFrom(intent: Intent): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getStringExtra(EXTRA_REMINDER_ID)
        } else {
            intent.getStringExtra(EXTRA_REMINDER_ID)
        }
}
