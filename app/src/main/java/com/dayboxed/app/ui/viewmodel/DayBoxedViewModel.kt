package com.dayboxed.app.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dayboxed.app.data.local.AppPreferences
import com.dayboxed.app.data.local.AppLanguage
import com.dayboxed.app.data.local.DailyTracker
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.data.remote.DriveSyncResult
import com.dayboxed.app.data.repository.DiaryRepository
import com.dayboxed.app.data.repository.ProfileCreationResult
import com.dayboxed.app.domain.MemoryEngine
import com.dayboxed.app.domain.OnThisDayMemory
import com.dayboxed.app.notifications.AlarmScheduler
import com.dayboxed.app.notifications.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class SettingsUiState(
    val connectedEmail: String? = null,
    val backupEnabled: Boolean = false,
    val remindersEnabled: Boolean = true,
    val memoryAlertEnabled: Boolean = true,
    val languageTag: String = "en",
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

    companion object {
        private const val TAG = "DayBoxedViewModel"
    }

    val allProfiles: StateFlow<List<ProfileEntity>> = repository.allProfilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedProfileId: StateFlow<String> = preferences.selectedProfileIdFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "personal")

    private val selectedEntries = selectedProfileId
        .flatMapLatest { profileId -> repository.observeEntriesFlow(profileId) }
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val allEntries: StateFlow<List<DiaryEntry>> = selectedEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val onThisDayMemory: StateFlow<OnThisDayMemory?> = selectedEntries
        .map { entries ->
            val today = LocalDate.now()
            val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
            val currentYear = today.year.toString()
            val pastMatches = entries.filter {
                it.status == "logged" &&
                    it.date.length == 10 &&
                    it.date.substring(5, 10) == monthDay &&
                    it.date.substring(0, 4) < currentYear
            }
            val todayEntry = entries.firstOrNull {
                it.date == today.toString() && it.status == "logged"
            }
            MemoryEngine.computeOnThisDayMemory(pastMatches, todayEntry)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _settingsState = MutableStateFlow(loadSettingsState())
    val settingsState: StateFlow<SettingsUiState> = _settingsState.asStateFlow()

    init {
        if (_settingsState.value.backupEnabled) {
            refreshSignedInAccountInBackground()
        }
    }

    private fun loadSettingsState(): SettingsUiState {
        val backupEnabled = preferences.backupEnabled
        if (!backupEnabled && preferences.connectedEmail != null) {
            preferences.connectedEmail = null
        }
        return SettingsUiState(
            connectedEmail = if (backupEnabled) preferences.connectedEmail else null,
            backupEnabled = backupEnabled,
            remindersEnabled = preferences.remindersEnabled,
            memoryAlertEnabled = preferences.memoryAlertEnabled,
            languageTag = preferences.appLanguageTag,
            lastSyncTimestamp = preferences.lastSyncTimestamp
        )
    }

    private fun refreshSignedInAccountInBackground() {
        viewModelScope.launch(Dispatchers.IO) {
            val email = repository.driveSyncManager.getLastSignedInAccount()?.email
            _settingsState.update { state ->
                if (state.backupEnabled) state.copy(connectedEmail = email) else state
            }
        }
    }

    fun getGoogleSignInIntent(): Intent {
        return repository.driveSyncManager.getSignInClient().signInIntent
    }

    fun onGoogleSignInSuccess(email: String?) {
        preferences.backupEnabled = true
        preferences.autoSyncEnabled = true
        preferences.connectedEmail = email
        startInitialBackupSync(email)
    }

    private fun startInitialBackupSync(email: String?) {
        _settingsState.value = _settingsState.value.copy(
            connectedEmail = email,
            backupEnabled = true,
            isSyncing = true,
            statusMessage = null
        )
        viewModelScope.launch {
            try {
                val restoreResult = repository.restoreFromDrive()
                val hadExistingBackup = restoreResult is DriveSyncResult.Success
                val syncResult = when (restoreResult) {
                    is DriveSyncResult.Success,
                    DriveSyncResult.NoBackup -> repository.syncToDrive()
                    is DriveSyncResult.AuthNeeded -> {
                        _settingsState.value = _settingsState.value.copy(
                            isSyncing = false,
                            pendingAuthRecoveryIntent = restoreResult.recoveryIntent
                        )
                        return@launch
                    }
                    is DriveSyncResult.Error -> restoreResult
                }

                val successMessage = when {
                    syncResult is DriveSyncResult.Success && hadExistingBackup ->
                        "Google Drive restore completed and the backup was synced."
                    syncResult is DriveSyncResult.Success ->
                        "No existing backup found; local data was backed up to Google Drive."
                    else -> null
                }
                applyBackupResult(syncResult, successMessage)
            } catch (e: Exception) {
                Log.e(TAG, "Google Drive restore or sync failed.", e)
                applyBackupResult(
                    DriveSyncResult.Error(e.localizedMessage ?: "Google Drive restore failed.")
                )
            }
        }
    }

    fun onGoogleSignInFailed(message: String) {
        preferences.backupEnabled = false
        preferences.autoSyncEnabled = false
        preferences.connectedEmail = null
        _settingsState.value = _settingsState.value.copy(
            connectedEmail = null,
            backupEnabled = false,
            isSyncing = false,
            statusMessage = message
        )
    }

    fun setBackupEnabled(enabled: Boolean): Boolean {
        preferences.backupEnabled = enabled
        preferences.autoSyncEnabled = enabled
        if (!enabled) {
            _settingsState.value = _settingsState.value.copy(
                backupEnabled = false,
                connectedEmail = null,
                isSyncing = false,
                statusMessage = null
            )
            return false
        }
        val account = repository.driveSyncManager.getLastSignedInAccount()
        if (account == null) {
            _settingsState.value = _settingsState.value.copy(
                backupEnabled = true,
                connectedEmail = null,
                statusMessage = null
            )
            return true
        }
        preferences.connectedEmail = account.email
        startInitialBackupSync(account.email)
        return false
    }

    fun onDriveRecoveryResult(granted: Boolean) {
        consumePendingAuthIntent()
        if (granted) {
            startInitialBackupSync(preferences.connectedEmail)
        } else {
            onGoogleSignInFailed("Google Drive permission was not granted.")
        }
    }

    private fun applyBackupResult(result: DriveSyncResult, successMessage: String? = null) {
        when (result) {
            is DriveSyncResult.Success -> _settingsState.value = _settingsState.value.copy(
                isSyncing = false,
                lastSyncTimestamp = preferences.lastSyncTimestamp,
                statusMessage = successMessage
            )
            is DriveSyncResult.AuthNeeded -> _settingsState.value = _settingsState.value.copy(
                isSyncing = false,
                pendingAuthRecoveryIntent = result.recoveryIntent
            )
            DriveSyncResult.NoBackup -> _settingsState.value = _settingsState.value.copy(
                isSyncing = false,
                statusMessage = "No backup data was returned from Google Drive."
            )
            is DriveSyncResult.Error -> _settingsState.value = _settingsState.value.copy(
                isSyncing = false,
                statusMessage = result.message
            )
        }
    }

    fun saveEntry(
        date: String,
        note: String,
        rating: Float,
        trackerValues: Map<String, Boolean> = emptyMap()
    ) {
        val profileId = preferences.selectedProfileId
        viewModelScope.launch {
            repository.saveEntry(profileId, date, note, rating, trackerValues)
            val today = LocalDate.now()
            if (date == today.toString()) {
                NotificationManagerCompat.from(appContext).cancel(NotificationHelper.NOTIF_ID_NIGHT)
            } else if (date == today.minusDays(1).toString()) {
                NotificationManagerCompat.from(appContext).cancel(NotificationHelper.NOTIF_ID_MORNING)
            }
            if (preferences.backupEnabled && repository.driveSyncManager.getLastSignedInAccount() != null) {
                applyBackupResult(repository.syncToDrive())
            }
        }
    }

    fun deleteEntry(date: String) {
        val profileId = preferences.selectedProfileId
        viewModelScope.launch {
            repository.deleteEntry(profileId, date)
            if (preferences.backupEnabled && repository.driveSyncManager.getLastSignedInAccount() != null) {
                applyBackupResult(repository.syncToDrive())
            }
        }
    }

    fun consumePendingAuthIntent() {
        _settingsState.value = _settingsState.value.copy(pendingAuthRecoveryIntent = null)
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

    fun setDailyTrackers(profileId: String, trackers: List<DailyTracker>) {
        viewModelScope.launch {
            repository.updateProfileTrackers(profileId, trackers)
            syncProfileChangesIfEnabled()
        }
    }

    fun createProfile(name: String, onResult: (ProfileCreationResult) -> Unit) {
        viewModelScope.launch {
            val result = repository.createProfile(name)
            if (result is ProfileCreationResult.Created) {
                preferences.selectedProfileId = result.profile.id
            }
            onResult(result)
            if (result is ProfileCreationResult.Created) {
                syncProfileChangesIfEnabled()
            }
        }
    }

    private suspend fun syncProfileChangesIfEnabled() {
        if (preferences.backupEnabled && repository.driveSyncManager.getLastSignedInAccount() != null) {
            applyBackupResult(repository.syncToDrive())
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        preferences.appLanguageTag = language.tag
        _settingsState.value = _settingsState.value.copy(languageTag = language.tag)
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