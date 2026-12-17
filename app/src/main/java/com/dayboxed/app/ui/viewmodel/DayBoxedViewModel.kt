package com.dayboxed.app.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SettingsUiState(
    val connectedEmail: String? = null,
    val autoSyncEnabled: Boolean = false, // opt-in: off by default
    val backupEnabled: Boolean = false,   // opt-in: must turn on before any sign-in
    val remindersEnabled: Boolean = true,
    val memoryAlertEnabled: Boolean = true,
    val lastSyncTimestamp: Long = 0L,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val pendingAuthRecoveryIntent: Intent? = null
)

class DayBoxedViewModel(
    application: Application,
    private val repository: DiaryRepository,
    private val preferences: AppPreferences,
    private val appContext: Context
) : AndroidViewModel(application) {

    val allProfiles: StateFlow<List<ProfileEntity>> = repository.allProfilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedProfileId: StateFlow<String> = preferences.selectedProfileIdFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "personal")

    val allEntries: StateFlow<List<DiaryEntry>> = selectedProfileId
        .flatMapLatest { profileId -> repository.observeEntriesFlow(profileId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val onThisDayMemory: StateFlow<OnThisDayMemory?> = selectedProfileId
        .flatMapLatest { profileId -> repository.observeEntriesFlow(profileId) }
        .map { entries ->
            val today = LocalDate.now()
            val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
            val currentYear = today.year.toString()
            val pastMatches = entries.filter {
                it.date.length == 10 &&
                    it.date.substring(5, 10) == monthDay &&
                    it.date.substring(0, 4) < currentYear
            }
            val todayEntry = entries.firstOrNull { it.date == today.toString() }
            MemoryEngine.computeOnThisDayMemory(pastMatches, todayEntry)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _settingsState = MutableStateFlow(loadSettingsState())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    private fun loadSettingsState(): SettingsUiState {
        val backupEnabled = preferences.backupEnabled
        val account = if (backupEnabled) {
            repository.driveSyncManager.getLastSignedInAccount()
        } else {
            null
        }
        if (account == null && preferences.connectedEmail != null && !backupEnabled) {
            preferences.connectedEmail = null
        }
        return SettingsUiState(
            connectedEmail = if (backupEnabled) account?.email else null,
            autoSyncEnabled = preferences.autoSyncEnabled,
            backupEnabled = backupEnabled,
            remindersEnabled = preferences.remindersEnabled,
            memoryAlertEnabled = preferences.memoryAlertEnabled,
            lastSyncTimestamp = preferences.lastSyncTimestamp
        )
    }

    fun getGoogleSignInIntent(): Intent {
        return repository.driveSyncManager.getSignInClient().signInIntent
    }

    fun onGoogleSignInSuccess(email: String?) {
        preferences.backupEnabled = true
        preferences.connectedEmail = email
        _settingsState.value = _settingsState.value.copy(
            connectedEmail = email,
            backupEnabled = true,
            statusMessage = "Connected $email. Checking My Diaries for existing backup..."
        )
        viewModelScope.launch {
            _settingsState.value = _settingsState.value.copy(isSyncing = true)
            val restoreRes = repository.restoreFromDrive()
            val message = when (restoreRes) {
                is DriveSyncResult.Success -> restoreRes.message
                is DriveSyncResult.AuthNeeded -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        pendingAuthRecoveryIntent = restoreRes.recoveryIntent
                    )
                    return@launch
                }
                is DriveSyncResult.Error -> "Connected $email. Ready to back up to My Diaries."
            }
            _settingsState.value = _settingsState.value.copy(
                isSyncing = false,
                lastSyncTimestamp = preferences.lastSyncTimestamp,
                statusMessage = message
            )
        }
    }

    fun onGoogleSignInFailed(message: String) {
        _settingsState.value = _settingsState.value.copy(statusMessage = message)
    }

    fun signOutGoogle() {
        repository.driveSyncManager.getSignInClient().signOut().addOnCompleteListener {
            preferences.connectedEmail = null
            preferences.backupEnabled = false
            _settingsState.value = _settingsState.value.copy(
                connectedEmail = null,
                backupEnabled = false,
                statusMessage = "Disconnected from Google Drive."
            )
        }
    }

    fun toggleBackup(enabled: Boolean) {
        preferences.backupEnabled = enabled
        _settingsState.value = _settingsState.value.copy(backupEnabled = enabled)
        if (enabled && preferences.connectedEmail == null) {
            // Prompt user to sign in - handled by UI showing connect button
            _settingsState.value = _settingsState.value.copy(
                statusMessage = "Turn on backup to connect your Google Account."
            )
        } else if (!enabled) {
            preferences.connectedEmail = null
            _settingsState.value = _settingsState.value.copy(connectedEmail = null)
        }
    }

    fun saveEntry(date: String, note: String, rating: Float) {
        val profileId = preferences.selectedProfileId
        viewModelScope.launch {
            repository.saveEntry(profileId, date, note, rating)
            val today = LocalDate.now()
            if (date == today.toString()) {
                NotificationManagerCompat.from(appContext).cancel(NotificationHelper.NOTIF_ID_NIGHT)
            } else if (date == today.minusDays(1).toString()) {
                NotificationManagerCompat.from(appContext).cancel(NotificationHelper.NOTIF_ID_MORNING)
            }
            if (preferences.autoSyncEnabled && preferences.backupEnabled && repository.driveSyncManager.getLastSignedInAccount() != null) {
                val res = repository.syncToDrive()
                if (res is DriveSyncResult.Success) {
                    _settingsState.value = _settingsState.value.copy(
                        lastSyncTimestamp = preferences.lastSyncTimestamp
                    )
                }
            }
        }
    }

    fun deleteEntry(date: String) {
        val profileId = preferences.selectedProfileId
        viewModelScope.launch {
            repository.deleteEntry(profileId, date)
            if (preferences.autoSyncEnabled && preferences.backupEnabled && repository.driveSyncManager.getLastSignedInAccount() != null) {
                repository.syncToDrive()
                _settingsState.value = _settingsState.value.copy(
                    lastSyncTimestamp = preferences.lastSyncTimestamp
                )
            }
        }
    }

    fun backupNow() {
        viewModelScope.launch {
            _settingsState.value = _settingsState.value.copy(isSyncing = true, statusMessage = null)
            when (val res = repository.syncToDrive()) {
                is DriveSyncResult.Success -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        lastSyncTimestamp = preferences.lastSyncTimestamp,
                        statusMessage = res.message
                    )
                }
                is DriveSyncResult.AuthNeeded -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        pendingAuthRecoveryIntent = res.recoveryIntent
                    )
                }
                is DriveSyncResult.Error -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        statusMessage = res.message
                    )
                }
            }
        }
    }

    fun restoreNow() {
        viewModelScope.launch {
            _settingsState.value = _settingsState.value.copy(isSyncing = true, statusMessage = null)
            when (val res = repository.restoreFromDrive()) {
                is DriveSyncResult.Success -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        lastSyncTimestamp = preferences.lastSyncTimestamp,
                        statusMessage = res.message
                    )
                }
                is DriveSyncResult.AuthNeeded -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        pendingAuthRecoveryIntent = res.recoveryIntent
                    )
                }
                is DriveSyncResult.Error -> {
                    _settingsState.value = _settingsState.value.copy(
                        isSyncing = false,
                        statusMessage = res.message
                    )
                }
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

    fun setMemoryAlertEnabled(enabled: Boolean) {
        preferences.memoryAlertEnabled = enabled
        _settingsState.value = _settingsState.value.copy(memoryAlertEnabled = enabled)
        AlarmScheduler.scheduleAllDailyAlarms(appContext)
    }

    fun setSelectedProfileId(profileId: String) {
        preferences.selectedProfileId = profileId
    }

    fun sendTestReminderNotification() {
        NotificationHelper.showNightReminder(appContext, LocalDate.now())
    }

    fun sendTestMemoryNotification() {
        viewModelScope.launch {
            val memory = repository.getOnThisDayMemory(preferences.selectedProfileId)
            if (memory != null) {
                NotificationHelper.showOnThisDayMemoryNotification(appContext, memory, LocalDate.now())
            } else {
                val sample = OnThisDayMemory(
                    highestRating = 4.5f,
                    topEntries = listOf(
                        DiaryEntry(
                            profileId = preferences.selectedProfileId,
                            date = LocalDate.now().minusYears(1).toString(),
                            note = "Sample preview: Log entries across years to see your highest-rated memory here.",
                            rating = 4.5f
                        )
                    ),
                    totalPastYears = 1,
                    todayEntry = null
                )
                NotificationHelper.showOnThisDayMemoryNotification(appContext, sample, LocalDate.now())
            }
        }
    }

    class Factory(
        private val repository: DiaryRepository,
        private val preferences: AppPreferences,
        private val appContext: Context,
        private val application: Application
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return DayBoxedViewModel(application, repository, preferences, appContext) as T
        }
    }
}