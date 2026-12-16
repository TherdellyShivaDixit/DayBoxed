package com.dayboxed.app.data.local

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("dayboxed_prefs", Context.MODE_PRIVATE)

    var autoSyncEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SYNC, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SYNC, value).apply()

    var lastSyncTimestamp: Long
        get() = prefs.getLong(KEY_LAST_SYNC, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC, value).apply()

    var remindersEnabled: Boolean
        get() = prefs.getBoolean(KEY_REMINDERS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_REMINDERS_ENABLED, value).apply()

    var activeProfileId: String
        get() = prefs.getString(KEY_ACTIVE_PROFILE_ID, ProfileEntity.ID_PERSONAL) ?: ProfileEntity.ID_PERSONAL
        set(value) = prefs.edit().putString(KEY_ACTIVE_PROFILE_ID, value).apply()

    var nightReminderHour: Int
        get() = prefs.getInt(KEY_NIGHT_REMINDER_HOUR, 23)
        set(value) = prefs.edit().putInt(KEY_NIGHT_REMINDER_HOUR, value).apply()

    var nightReminderMinute: Int
        get() = prefs.getInt(KEY_NIGHT_REMINDER_MINUTE, 0)
        set(value) = prefs.edit().putInt(KEY_NIGHT_REMINDER_MINUTE, value).apply()

    var morningReminderHour: Int
        get() = prefs.getInt(KEY_MORNING_REMINDER_HOUR, 5)
        set(value) = prefs.edit().putInt(KEY_MORNING_REMINDER_HOUR, value).apply()

    var morningReminderMinute: Int
        get() = prefs.getInt(KEY_MORNING_REMINDER_MINUTE, 0)
        set(value) = prefs.edit().putInt(KEY_MORNING_REMINDER_MINUTE, value).apply()

    var connectedEmail: String?
        get() = prefs.getString(KEY_CONNECTED_EMAIL, null)
        set(value) = prefs.edit().putString(KEY_CONNECTED_EMAIL, value).apply()

    companion object {
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_LAST_SYNC = "last_sync_timestamp"
        private const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        private const val KEY_CONNECTED_EMAIL = "connected_email"
        private const val KEY_ACTIVE_PROFILE_ID = "active_profile_id"
        private const val KEY_NIGHT_REMINDER_HOUR = "night_reminder_hour"
        private const val KEY_NIGHT_REMINDER_MINUTE = "night_reminder_minute"
        private const val KEY_MORNING_REMINDER_HOUR = "morning_reminder_hour"
        private const val KEY_MORNING_REMINDER_MINUTE = "morning_reminder_minute"
    }
}
