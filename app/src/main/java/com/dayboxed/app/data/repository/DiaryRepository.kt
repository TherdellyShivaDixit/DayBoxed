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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import java.time.LocalDate
import java.util.UUID

class DiaryRepository(
    private val dao: DiaryDao,
    private val profileDao: ProfileDao,
    val driveSyncManager: GoogleDriveSyncManager,
    private val preferences: AppPreferences
) {

    val profiles: Flow<List<ProfileEntity>> = profileDao.observeAllProfiles()
    val allEntries: Flow<List<DiaryEntry>> = dao.observeAllEntries()
    val activeProfileId = MutableStateFlow(preferences.activeProfileId)
    @OptIn(ExperimentalCoroutinesApi::class)
    val activeProfileEntries: Flow<List<DiaryEntry>> = activeProfileId
        .flatMapLatest(dao::observeEntriesForProfile)

    suspend fun getEntry(profileId: String, date: String): DiaryEntry? = dao.getEntry(profileId, date)

    suspend fun getUnloggedProfiles(date: String): List<ProfileEntity> {
        val loggedProfileIds = dao.getEntriesByDateAcrossProfiles(date).map { it.profileId }.toSet()
        return profileDao.getAllProfilesOnce().filterNot { it.id in loggedProfileIds }
    }

    suspend fun saveEntry(profileId: String, date: String, note: String, rating: Float) {
        val existing = dao.getEntry(profileId, date)
        val now = System.currentTimeMillis()
        dao.upsertEntry(
            DiaryEntry(
                date = date,
                note = note.trim().take(200),
                rating = (rating * 2f).toInt().coerceIn(0, 10) / 2f,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                profileId = profileId
            )
        )
    }

    suspend fun deleteEntry(profileId: String, date: String) {
        dao.deleteEntry(profileId, date)
    }

    suspend fun getOnThisDayMemory(
        profileId: String = activeProfileId.value,
        today: LocalDate = LocalDate.now()
    ): OnThisDayMemory? {
        val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
        val pastEntries = dao.getPastYearsOnThisDayForProfile(profileId, monthDay, today.year.toString())
        val todayEntry = dao.getEntry(profileId, today.toString())
        return MemoryEngine.computeOnThisDayMemory(pastEntries, todayEntry)
    }

    suspend fun selectProfile(id: String) {
        if (profileDao.getAllProfilesOnce().any { it.id == id }) {
            preferences.activeProfileId = id
            activeProfileId.value = id
        }
    }

    suspend fun addProfile(name: String): ProfileEntity? {
        val normalizedName = name.trim().take(40)
        if (normalizedName.isBlank()) return null
        val profile = ProfileEntity(id = UUID.randomUUID().toString(), name = normalizedName)
        profileDao.upsertProfile(profile)
        return profile
    }

    suspend fun deleteCustomProfile(id: String): Boolean {
        if (id == ProfileEntity.ID_PERSONAL || id == ProfileEntity.ID_PROFESSIONAL) return false
        if (profileDao.getAllProfilesOnce().none { it.id == id }) return false
        dao.deleteEntriesForProfile(id)
        profileDao.deleteProfile(id)
        if (activeProfileId.value == id) selectProfile(ProfileEntity.ID_PERSONAL)
        return true
    }

    suspend fun syncToDrive(): DriveSyncResult {
        val allEntries = dao.getAllEntriesOnce()
        val allProfiles = profileDao.getAllProfilesOnce()
        val result = driveSyncManager.uploadBackup(allEntries, allProfiles)
        if (result is DriveSyncResult.Success) {
            preferences.lastSyncTimestamp = System.currentTimeMillis()
        }
        return result
    }

    suspend fun restoreFromDrive(): DriveSyncResult {
        val (result, payload) = driveSyncManager.downloadBackup()
        if (result is DriveSyncResult.Success && payload != null) {
            profileDao.insertProfilesIgnore(ProfileEntity.DEFAULTS)
            profileDao.upsertProfiles(payload.profiles + ProfileEntity.DEFAULTS)
            val entriesByKey = (dao.getAllEntriesOnce() + payload.entries)
                .groupBy { it.profileId to it.date }
            val merged = entriesByKey.values.map { entries ->
                entries.maxBy { it.updatedAt }
            }
            dao.upsertAll(merged)
            preferences.lastSyncTimestamp = System.currentTimeMillis()
        }
        return result
    }
}
