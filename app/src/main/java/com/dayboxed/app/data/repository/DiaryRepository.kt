package com.dayboxed.app.data.repository

import com.dayboxed.app.data.local.AppPreferences
import com.dayboxed.app.data.local.DiaryDao
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.local.ProfileDao
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.data.remote.DriveSyncResult
import com.dayboxed.app.data.remote.GoogleDriveSyncManager
import com.dayboxed.app.domain.MemoryEngine
import com.dayboxed.app.domain.OnThisDayMemory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class DiaryRepository(
    private val diaryDao: DiaryDao,
    private val profileDao: ProfileDao,
    val driveSyncManager: GoogleDriveSyncManager,
    private val preferences: AppPreferences
) {

    // Observe all profiles
    val allProfilesFlow: Flow<List<ProfileEntity>> = profileDao.observeAllProfiles()

    // Observe entries for a specific profile
    fun observeEntriesFlow(profileId: String): Flow<List<DiaryEntry>> = diaryDao.observeAllEntries(profileId)

    suspend fun getEntry(profileId: String, date: String): DiaryEntry? = diaryDao.getEntryByDate(profileId, date)

    suspend fun saveEntry(profileId: String, date: String, note: String, rating: Float) {
        val existing = diaryDao.getEntryByDate(profileId, date)
        val now = System.currentTimeMillis()

        // Determine status: planned for future dates, logged for today/past
        val today = LocalDate.now().toString()
        val status = if (date > today) "planned" else "logged"

        val entry = DiaryEntry(
            profileId = profileId,
            date = date,
            note = note.trim().take(200),
            rating = (rating * 2f).toInt().coerceIn(1, 10) / 2f, // min 0.5 stars (1 = 0.5*2)
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            status = status
        )
        diaryDao.upsertEntry(entry)
    }

    suspend fun deleteEntry(profileId: String, date: String) {
        diaryDao.deleteByDate(profileId, date)
    }

    // Profile management
    suspend fun createProfile(profile: ProfileEntity) {
        profileDao.upsertProfile(profile)
    }

    suspend fun deleteProfile(profileId: String) {
        profileDao.deleteProfile(profileId)
    }

    suspend fun getOnThisDayMemory(profileId: String, today: LocalDate = LocalDate.now()): OnThisDayMemory? {
        val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
        val pastEntries = diaryDao.getPastYearsOnThisDay(profileId, monthDay, today.year.toString())
        val todayEntry = diaryDao.getEntryByDate(profileId, today.toString())
        return MemoryEngine.computeOnThisDayMemory(pastEntries, todayEntry)
    }

    suspend fun syncToDrive(): DriveSyncResult {
        // Get entries from ALL profiles for backup
        val allEntries = diaryDao.getAllEntriesAcrossProfiles()
        val result = driveSyncManager.uploadBackup(allEntries)
        if (result is DriveSyncResult.Success) {
            preferences.lastSyncTimestamp = System.currentTimeMillis()
        }
        return result
    }

    suspend fun restoreFromDrive(): DriveSyncResult {
        val (result, remoteEntries) = driveSyncManager.downloadBackup()
        if (result is DriveSyncResult.Success && remoteEntries != null) {
            val localByProfileAndDate = diaryDao.getAllEntriesAcrossProfiles()
                .associateBy { "${it.profileId}_${it.date}" }

            val merged = remoteEntries.map { remote ->
                val key = "${remote.profileId}_${remote.date}"
                val local = localByProfileAndDate[key]
                if (local != null && local.updatedAt > remote.updatedAt) local else remote
            }
            diaryDao.upsertAll(merged)
            preferences.lastSyncTimestamp = System.currentTimeMillis()
        }
        return result
    }
}