package com.dayboxed.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryDao {

    @Query("SELECT * FROM diary_entries ORDER BY date DESC")
    fun observeAllEntries(): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM diary_entries ORDER BY date DESC")
    suspend fun getAllEntriesOnce(): List<DiaryEntry>

    @Query("SELECT * FROM diary_entries WHERE date = :date LIMIT 1")
    suspend fun getEntryByDate(date: String): DiaryEntry?

    @Query("SELECT * FROM diary_entries WHERE date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    fun observeEntriesBetween(startDate: String, endDate: String): Flow<List<DiaryEntry>>

    /**
     * Fetches all entries from previous years matching the exact month-day ("MM-DD").
     */
    @Query(
        "SELECT * FROM diary_entries " +
            "WHERE substr(date, 6, 5) = :monthDay AND substr(date, 1, 4) < :currentYear " +
            "ORDER BY date DESC"
    )
    suspend fun getPastYearsOnThisDay(monthDay: String, currentYear: String): List<DiaryEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: DiaryEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<DiaryEntry>)

    @Query("DELETE FROM diary_entries WHERE date = :date")
    suspend fun deleteByDate(date: String)
}
