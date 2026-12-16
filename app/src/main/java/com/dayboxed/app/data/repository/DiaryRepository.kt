package com.dayboxed.app.data.repository

import com.dayboxed.app.data.local.AppPreferences
import com.dayboxed.app.data.local.DiaryDao
import com.dayboxed.app.data.local.DiaryEntry
import com.dayboxed.app.data.remote.DriveSyncResult
import com.dayboxed.app.data.remote.GoogleDriveSyncManager
import com.dayboxed.app.domain.MemoryEngine
import com.dayboxed.app.domain.OnThisDayMemory
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

class DiaryRepository(
    private val dao: DiaryDao,
    val driveSyncManager: GoogleDriveSyncManager,
    private val preferences: AppPreferences
) {

    val allEntries: Flow<List<DiaryEntry>> = dao.observeAllEntries()

    suspend fun getEntry(date: String): DiaryEntry? = dao.getEntryByDate(date)

    suspend fun saveEntry(date: String, note: String, rating: Float) {
        val existing = dao.getEntryByDate(date)
        val now = System.currentTimeMillis()
        val entry = DiaryEntry(
            date = date,
            note = note.trim().take(200),
            rating = (rating * 2f).toInt().coerceIn(0, 10) / 2f,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        dao.upsertEntry(entry)
    }

    suspend fun deleteEntry(date: String) {
        dao.deleteByDate(date)
    }

    suspend fun getOnThisDayMemory(today: LocalDate = LocalDate.now()): OnThisDayMemory? {
        val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
        val pastEntries = dao.getPastYearsOnThisDay(monthDay, today.year.toString())
        val todayEntry = dao.getEntryByDate(today.toString())
        return MemoryEngine.computeOnThisDayMemory(pastEntries, todayEntry)
    }

    suspend fun syncToDrive(): DriveSyncResult {
        val all = dao.getAllEntriesOnce()
        val result = driveSyncManager.uploadBackup(all)
        if (result is DriveSyncResult.Success) {
            preferences.lastSyncTimestamp = System.currentTimeMillis()
        }
        return result
    }

    suspend fun restoreFromDrive(): DriveSyncResult {
        val (result, remoteEntries) = driveSyncManager.downloadBackup()
        if (result is DriveSyncResult.Success && remoteEntries != null) {
            val localByDate = dao.getAllEntriesOnce().associateBy { it.date }
            val merged = remoteEntries.map { remote ->
                val local = localByDate[remote.date]
                if (local != null && local.updatedAt > remote.updatedAt) local else remote
            }
            dao.upsertAll(merged)
            preferences.lastSyncTimestamp = System.currentTimeMillis()
        }
        return result
    }
}
