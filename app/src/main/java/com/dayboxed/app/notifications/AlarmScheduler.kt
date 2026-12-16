package com.dayboxed.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dayboxed.app.data.local.AppPreferences
import java.util.Calendar

object AlarmScheduler {

    const val ACTION_NIGHT_REMINDER = "com.dayboxed.app.ACTION_NIGHT_REMINDER"
    const val ACTION_MEMORY_ALERT = "com.dayboxed.app.ACTION_MEMORY_ALERT"
    const val ACTION_MORNING_FALLBACK = "com.dayboxed.app.ACTION_MORNING_FALLBACK"

    private const val REQ_NIGHT_REMINDER = 2001
    private const val REQ_MEMORY_ALERT = 2002
    private const val REQ_MORNING_FALLBACK = 2003

    // Daily schedule constants
    const val MEMORY_HOUR = 3
    const val MEMORY_MINUTE = 0

    fun scheduleAllDailyAlarms(context: Context) {
        val preferences = AppPreferences(context)
        scheduleDailyExactAlarm(
            context,
            ACTION_NIGHT_REMINDER,
            REQ_NIGHT_REMINDER,
            preferences.nightReminderHour,
            preferences.nightReminderMinute
        )
        scheduleDailyExactAlarm(context, ACTION_MEMORY_ALERT, REQ_MEMORY_ALERT, MEMORY_HOUR, MEMORY_MINUTE)
        scheduleDailyExactAlarm(
            context,
            ACTION_MORNING_FALLBACK,
            REQ_MORNING_FALLBACK,
            preferences.morningReminderHour,
            preferences.morningReminderMinute
        )
    }

    fun scheduleNextForAction(context: Context, action: String) {
        val preferences = AppPreferences(context)
        when (action) {
            ACTION_NIGHT_REMINDER -> scheduleDailyExactAlarm(
                context, action, REQ_NIGHT_REMINDER,
                preferences.nightReminderHour, preferences.nightReminderMinute
            )
            ACTION_MEMORY_ALERT -> scheduleDailyExactAlarm(context, action, REQ_MEMORY_ALERT, MEMORY_HOUR, MEMORY_MINUTE)
            ACTION_MORNING_FALLBACK -> scheduleDailyExactAlarm(
                context, action, REQ_MORNING_FALLBACK,
                preferences.morningReminderHour, preferences.morningReminderMinute
            )
        }
    }

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    private fun scheduleDailyExactAlarm(
        context: Context,
        action: String,
        requestCode: Int,
        hourOfDay: Int,
        minute: Int
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = action
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val now = Calendar.getInstance()
        val trigger = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (!after(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        if (canScheduleExactAlarms(context)) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                trigger.timeInMillis,
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                trigger.timeInMillis,
                pendingIntent
            )
        }
    }
}
