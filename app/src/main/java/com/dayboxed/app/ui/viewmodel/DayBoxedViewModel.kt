package com.dayboxed.app.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dayboxed.app.data.local.AppPreferences
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.data.remote.DriveSyncResult
import com.dayboxed.app.data.repository.DiaryRepository
import com.dayboxed.app.domain.MemoryEngine
import com.dayboxed.app.domain.OnThisDayMemory
import com.dayboxed.app.notifications.AlarmScheduler
import com.dayboxed.app.notifications.NotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SettingsUiState(
    val connectedEmail: String? = null,
    val autoSyncEnabled: Boolean = true,
    val remindersEnabled: Boolean = true,
    val lastSyncTimestamp: Long = 0L,
    val nightReminderHour: Int = 23,
    val nightReminderMinute: Int = 0,
    val morningReminderHour: Int = 5,
    val morningReminderMinute: Int = 0,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val signInErrorCode: Int? = null,
    val pendingAuthRecoveryIntent: Intent? = null
)

class DayBoxedViewModel(
    private val repository: DiaryRepository,
    private val preferences: AppPreferences,
    private val appContext: Context
) : ViewModel() {

    val profiles: StateFlow<List<ProfileEntity>> = repository.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileEntity.DEFAULTS)

    val activeProfileId: StateFlow<String> = repository.activeProfileId
    val allEntries: StateFlow<List<DiaryEntry>> = repository.allEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val activeProfileEntries: StateFlow<List<DiaryEntry>> = repository.activeProfileEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val onThisDayMemory: StateFlow<OnThisDayMemory?> = activeProfileEntries
        .map { entries ->
            val today = LocalDate.now()
            val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
            val pastMatches = entries.filter {
                it.date.length == 10 &&
                    it.date.substring(5, 10) == monthDay &&
                    it.date.substring(0, 4) < today.year.toString()
            }
            val todayEntry = entries.firstOrNull { it.date == today.toString() }
            MemoryEngine.computeOnThisDayMemory(pastMatches, todayEntry)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _settingsState = MutableStateFlow(loadSettingsState())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private fun loadSettingsState(): SettingsUiState {
        val account = repository.driveSyncManager.getLastSignedInAccount()
        if (account == null && preferences.connectedEmail != null) {
            preferences.connectedEmail = null
        }
        return SettingsUiState(
            connectedEmail = account?.email,
            autoSyncEnabled = preferences.autoSyncEnabled,
            remindersEnabled = preferences.remindersEnabled,
            lastSyncTimestamp = preferences.lastSyncTimestamp,
            nightReminderHour = preferences.nightReminderHour,
            nightReminderMinute = preferences.nightReminderMinute,
            morningReminderHour = preferences.morningReminderHour,
            morningReminderMinute = preferences.morningReminderMinute
        )
    }

    fun getGoogleSignInIntent(): Intent = repository.driveSyncManager.getSignInClient().signInIntent

    fun onGoogleSignInSuccess(email: String?) {
        preferences.connectedEmail = email
        _settingsState.value = _settingsState.value.copy(
            connectedEmail = email,
            signInErrorCode = null,
            statusMessage = "Connected $email. Checking My Diaries for existing backup..."
        )
        viewModelScope.launch {
            _settingsState.value = _settingsState.value.copy(isSyncing = true)
            val restoreResult = repository.restoreFromDrive()
            when (restoreResult) {
                is DriveSyncResult.Success,
                is DriveSyncResult.NoBackup -> {
                    when (val uploadResult = repository.syncToDrive()) {
                        is DriveSyncResult.Success -> _settingsState.value = _settingsState.value.copy(
                            isSyncing = false,
                            lastSyncTimestamp = preferences.lastSyncTimestamp,
                            statusMessage = if (restoreResult is DriveSyncResult.NoBackup) {
                                "Connected $email. Backed up your existing diaries to My Diaries."
                            } else {
                                "Connected $email. Restored and synced your diaries to My Diaries."
                            }
                        )
                        is DriveSyncResult.AuthNeeded -> _settingsState.value = _settingsState.value.copy(
                            isSyncing = false,
                            pendingAuthRecoveryIntent = uploadResult.recoveryIntent
                        )
                        is DriveSyncResult.Error -> _settingsState.value = _settingsState.value.copy(
                            isSyncing = false,
                            statusMessage = uploadResult.message
                        )
                        is DriveSyncResult.NoBackup -> _settingsState.value = _settingsState.value.copy(
                            isSyncing = false,
                            statusMessage = uploadResult.message
                        )
                    }
                }
                is DriveSyncResult.AuthNeeded -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        pendingAuthRecoveryIntent = restoreResult.recoveryIntent
                    )
                }
                is DriveSyncResult.Error -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    statusMessage = "Connected $email, but backup restore failed: ${restoreResult.message}"
                )
            }
        }
    }

    fun onGoogleSignInFailed(message: String, errorCode: Int? = null) {
        _settingsState.value = _settingsState.value.copy(
            statusMessage = message,
            signInErrorCode = errorCode
        )
    }

    fun signOutGoogle() {
        repository.driveSyncManager.getSignInClient().signOut().addOnCompleteListener {
            preferences.connectedEmail = null
            _settingsState.value = _settingsState.value.copy(
                connectedEmail = null,
                statusMessage = "Disconnected from Google Drive."
            )
        }
    }

    fun saveEntry(profileId: String, date: String, note: String, rating: Float) {
        viewModelScope.launch {
            repository.saveEntry(profileId, date, note, rating)
            val unloggedProfiles = repository.getUnloggedProfiles(date)
            if (unloggedProfiles.isEmpty()) {
                val dateValue = LocalDate.parse(date)
                if (dateValue == LocalDate.now()) {
                    NotificationManagerCompat.from(appContext).cancel(NotificationHelper.NOTIF_ID_NIGHT)
                } else if (dateValue == LocalDate.now().minusDays(1)) {
                    NotificationManagerCompat.from(appContext).cancel(NotificationHelper.NOTIF_ID_MORNING)
                }
            }
            if (preferences.autoSyncEnabled && repository.driveSyncManager.getLastSignedInAccount() != null) {
                val res = repository.syncToDrive()
                if (res is DriveSyncResult.Success) {
                    _settingsState.value = _settingsState.value.copy(lastSyncTimestamp = preferences.lastSyncTimestamp)
                }
            }
        }
    }

    fun deleteEntry(profileId: String, date: String) {
        viewModelScope.launch {
            repository.deleteEntry(profileId, date)
            if (preferences.autoSyncEnabled && repository.driveSyncManager.getLastSignedInAccount() != null) {
                repository.syncToDrive()
                _settingsState.value = _settingsState.value.copy(lastSyncTimestamp = preferences.lastSyncTimestamp)
            }
        }
    }

    fun selectProfile(id: String) {
        viewModelScope.launch { repository.selectProfile(id) }
    }

    fun addProfile(name: String) {
        viewModelScope.launch {
            repository.addProfile(name)?.let { repository.selectProfile(it.id) }
        }
    }

    fun deleteCustomProfile(id: String) {
        viewModelScope.launch {
            val deleted = repository.deleteCustomProfile(id)
            if (deleted && preferences.autoSyncEnabled &&
                repository.driveSyncManager.getLastSignedInAccount() != null
            ) {
                when (val result = repository.syncToDrive()) {
                    is DriveSyncResult.Success -> _settingsState.value = _settingsState.value.copy(
                        lastSyncTimestamp = preferences.lastSyncTimestamp,
                        statusMessage = result.message
                    )
                    is DriveSyncResult.AuthNeeded -> _settingsState.value = _settingsState.value.copy(
                        pendingAuthRecoveryIntent = result.recoveryIntent
                    )
                    is DriveSyncResult.Error -> _settingsState.value = _settingsState.value.copy(
                        statusMessage = result.message
                    )
                    is DriveSyncResult.NoBackup -> _settingsState.value = _settingsState.value.copy(
                        statusMessage = result.message
                    )
                }
            }
        }
    }

    fun backupNow() {
        viewModelScope.launch {
            _settingsState.value = _settingsState.value.copy(isSyncing = true, statusMessage = null)
            when (val res = repository.syncToDrive()) {
                is DriveSyncResult.Success -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    lastSyncTimestamp = preferences.lastSyncTimestamp,
                    statusMessage = res.message
                )
                is DriveSyncResult.AuthNeeded -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    pendingAuthRecoveryIntent = res.recoveryIntent
                )
                is DriveSyncResult.Error -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    statusMessage = res.message
                )
                is DriveSyncResult.NoBackup -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    statusMessage = res.message
                )
            }
        }
    }

    fun restoreNow() {
        viewModelScope.launch {
            _settingsState.value = _settingsState.value.copy(isSyncing = true, statusMessage = null)
            when (val res = repository.restoreFromDrive()) {
                is DriveSyncResult.Success -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    lastSyncTimestamp = preferences.lastSyncTimestamp,
                    statusMessage = res.message
                )
                is DriveSyncResult.AuthNeeded -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    pendingAuthRecoveryIntent = res.recoveryIntent
                )
                is DriveSyncResult.Error -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    statusMessage = res.message
                )
                is DriveSyncResult.NoBackup -> _settingsState.value = _settingsState.value.copy(
                    isSyncing = false,
                    statusMessage = res.message
                )
            }
        }
    }

    fun consumePendingAuthIntent() {
        _settingsState.value = _settingsState.value.copy(pendingAuthRecoveryIntent = null)
    }

    fun setAutoSync(enabled: Boolean) {
        preferences.autoSyncEnabled = enabled
        _settingsState.value = _settingsState.value.copy(autoSyncEnabled = enabled)
    }

    fun setRemindersEnabled(enabled: Boolean) {
        preferences.remindersEnabled = enabled
        _settingsState.value = _settingsState.value.copy(remindersEnabled = enabled)
        AlarmScheduler.scheduleAllDailyAlarms(appContext)
    }

    fun setNightReminderTime(hour: Int, minute: Int) {
        preferences.nightReminderHour = hour
        preferences.nightReminderMinute = minute
        _settingsState.value = _settingsState.value.copy(nightReminderHour = hour, nightReminderMinute = minute)
        AlarmScheduler.scheduleAllDailyAlarms(appContext)
    }

    fun setMorningReminderTime(hour: Int, minute: Int) {
        preferences.morningReminderHour = hour
        preferences.morningReminderMinute = minute
        _settingsState.value = _settingsState.value.copy(morningReminderHour = hour, morningReminderMinute = minute)
        AlarmScheduler.scheduleAllDailyAlarms(appContext)
    }

    class Factory(
        private val repository: DiaryRepository,
        private val preferences: AppPreferences,
        private val appContext: Context
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DayBoxedViewModel(repository, preferences, appContext) as T
        }
    }
}
