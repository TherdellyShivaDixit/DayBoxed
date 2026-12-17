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

    var memoryAlertEnabled: Boolean
        get() = prefs.getBoolean(KEY_MEMORY_ALERT_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_MEMORY_ALERT_ENABLED, value).apply()

    var connectedEmail: String?
        get() = prefs.getString(KEY_CONNECTED_EMAIL, null)
        set(value) = prefs.edit().putString(KEY_CONNECTED_EMAIL, value).apply()

    var backupEnabled: Boolean
        get() = prefs.getBoolean(KEY_BACKUP_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BACKUP_ENABLED, value).apply()

    var selectedProfileId: String
        get() = prefs.getString(KEY_SELECTED_PROFILE_ID, "personal") ?: "personal"
        set(value) {
            prefs.edit().putString(KEY_SELECTED_PROFILE_ID, value).apply()
            _selectedProfileIdFlow.value = value
        }

    var appLanguageTag: String
        get() = prefs.getString(KEY_APP_LANGUAGE, "en") ?: "en"
        set(value) = prefs.edit().putString(KEY_APP_LANGUAGE, value).apply()

    private val _selectedProfileIdFlow = kotlinx.coroutines.flow.MutableStateFlow(selectedProfileId)
    fun selectedProfileIdFlow(): kotlinx.coroutines.flow.Flow<String> = _selectedProfileIdFlow

    companion object {
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_LAST_SYNC = "last_sync_timestamp"
        private const val KEY_REMINDERS_ENABLED = "reminders_enabled"
        private const val KEY_MEMORY_ALERT_ENABLED = "memory_alert_enabled"
        private const val KEY_CONNECTED_EMAIL = "connected_email"
        private const val KEY_BACKUP_ENABLED = "backup_enabled"
        private const val KEY_SELECTED_PROFILE_ID = "selected_profile_id"
        private const val KEY_APP_LANGUAGE = "app_language"
    }
}