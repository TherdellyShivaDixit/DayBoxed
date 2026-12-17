package com.dayboxed.app.data.repository

import com.dayboxed.app.data.local.AppPreferences
import com.dayboxed.app.data.local.DailyTracker
import com.dayboxed.app.data.local.DayBoxedDatabase
import com.dayboxed.app.data.local.DiaryDao
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.local.ProfileDao
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.data.remote.DriveSyncResult
import com.dayboxed.app.data.remote.GoogleDriveSyncManager
import com.dayboxed.app.domain.MemoryEngine
import com.dayboxed.app.domain.OnThisDayMemory
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.util.UUID

sealed interface ProfileCreationResult {
    data class Created(val profile: ProfileEntity) : ProfileCreationResult
    data object EmptyName : ProfileCreationResult
    data object NameAlreadyExists : ProfileCreationResult
}

class DiaryRepository(
    private val database: DayBoxedDatabase,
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

    suspend fun saveEntry(
        profileId: String,
        date: String,
        note: String,
        rating: Float,
        trackerValues: Map<String, Boolean>
    ) {
        val existing = diaryDao.getEntryByDate(profileId, date)
        val now = System.currentTimeMillis()

        // Determine status: planned for future dates, logged for today/past
        val today = LocalDate.now().toString()
        val status = if (date > today) "planned" else "logged"
        val configuredTrackerIds = profileDao.getProfileById(profileId)
            ?.dailyTrackers
            ?.mapTo(HashSet()) { it.id }
            ?: throw IllegalStateException("Profile '$profileId' does not exist.")

        val entry = DiaryEntry(
            profileId = profileId,
            date = date,
            note = note.trim().take(200),
            rating = if (status == "planned") {
                0f
            } else {
                (rating * 2f).toInt().coerceIn(1, 10) / 2f
            },
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            status = status,
            trackerValues = if (status == "planned") {
                emptyMap()
            } else {
                trackerValues.filterKeys { it in configuredTrackerIds }
            }
        )
        diaryDao.upsertEntry(entry)
    }

    suspend fun deleteEntry(profileId: String, date: String) {
        diaryDao.deleteByDate(profileId, date)
    }

    // Profile management
    suspend fun createProfile(name: String): ProfileCreationResult {
        val normalizedName = name.trim()
        if (normalizedName.isEmpty()) return ProfileCreationResult.EmptyName

        if (profileDao.getAllProfilesOnce().any { it.name.equals(normalizedName, ignoreCase = true) }) {
            return ProfileCreationResult.NameAlreadyExists
        }

        val profile = ProfileEntity(
            id = UUID.randomUUID().toString(),
            name = normalizedName
        )
        profileDao.upsertProfile(profile)
        return ProfileCreationResult.Created(profile)
    }

    suspend fun updateProfileTrackers(profileId: String, trackers: List<DailyTracker>) {
        require(trackers.size <= 5) { "A profile can have at most five daily trackers." }
        val profile = profileDao.getProfileById(profileId)
            ?: throw IllegalStateException("Profile '$profileId' does not exist.")
        profileDao.upsertProfile(profile.copy(dailyTrackers = trackers))
    }

    suspend fun deleteProfile(profileId: String) {
        profileDao.deleteProfile(profileId)
    }

    suspend fun getOnThisDayMemory(profileId: String, today: LocalDate = LocalDate.now()): OnThisDayMemory? {
        val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
        val pastEntries = diaryDao.getPastYearsOnThisDay(profileId, monthDay, today.year.toString())
        val todayEntry = diaryDao.getEntryByDate(profileId, today.toString())
            ?.takeIf { it.status == "logged" }
        return MemoryEngine.computeOnThisDayMemory(pastEntries, todayEntry)
    }

    suspend fun syncToDrive(): DriveSyncResult {
        // Get entries from ALL profiles for backup
        val allEntries = diaryDao.getAllEntriesAcrossProfiles()
        val allProfiles = profileDao.getAllProfilesOnce()
        val result = driveSyncManager.uploadBackup(allEntries, allProfiles)
        if (result is DriveSyncResult.Success) {
            preferences.lastSyncTimestamp = System.currentTimeMillis()
        }
        return result
    }

    suspend fun restoreFromDrive(): DriveSyncResult {
        val (result, backup) = driveSyncManager.downloadBackup()
        if (result !is DriveSyncResult.Success) return result
        if (backup == null) {
            return DriveSyncResult.Error("Google Drive returned a success response without backup data.")
        }

        database.withTransaction {
            val localByProfileAndDate = diaryDao.getAllEntriesAcrossProfiles()
                .associateBy { "${it.profileId}_${it.date}" }
            val merged = backup.entries.orEmpty().map { remote ->
                val key = "${remote.profileId}_${remote.date}"
                val local = localByProfileAndDate[key]
                if (local != null && local.updatedAt > remote.updatedAt) local else remote
            }.associateBy { "${it.profileId}_${it.date}" }.toMutableMap()
            localByProfileAndDate.forEach { (key, local) ->
                if (key !in merged) merged[key] = local
            }
            diaryDao.upsertAll(merged.values.toList())

            for (remote in backup.profiles.orEmpty()) {
                val local = profileDao.getProfileById(remote.id)
                profileDao.upsertProfile(
                    ProfileEntity(
                        id = remote.id,
                        name = local?.name ?: remote.name,
                        createdAt = local?.createdAt ?: remote.createdAt,
                        dailyTrackers = remote.dailyTrackers ?: local?.dailyTrackers.orEmpty()
                    )
                )
            }
        }

        preferences.lastSyncTimestamp = System.currentTimeMillis()
        return result
    }
}