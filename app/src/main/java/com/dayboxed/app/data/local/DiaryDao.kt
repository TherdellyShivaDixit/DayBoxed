package com.dayboxed.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryDao {

    @Query("SELECT * FROM diary_entries WHERE profileId = :profileId ORDER BY date DESC")
    fun observeAllEntries(profileId: String): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM diary_entries WHERE profileId = :profileId ORDER BY date DESC")
    suspend fun getAllEntriesOnce(profileId: String): List<DiaryEntry>

    @Query("SELECT * FROM diary_entries WHERE profileId = :profileId AND date = :date LIMIT 1")
    suspend fun getEntryByDate(profileId: String, date: String): DiaryEntry?

    @Query("SELECT * FROM diary_entries WHERE profileId = :profileId AND date BETWEEN :startDate AND :endDate ORDER BY date DESC")
    fun observeEntriesBetween(profileId: String, startDate: String, endDate: String): Flow<List<DiaryEntry>>

    /**
     * Fetches all entries from previous years matching the exact month-day ("MM-DD") for a specific profile.
     */
    @Query(
        "SELECT * FROM diary_entries " +
            "WHERE profileId = :profileId AND status = 'logged' " +
            "AND substr(date, 6, 5) = :monthDay AND substr(date, 1, 4) < :currentYear " +
            "ORDER BY date DESC"
    )
    suspend fun getPastYearsOnThisDay(profileId: String, monthDay: String, currentYear: String): List<DiaryEntry>

    // For backup across all profiles
    @Query("SELECT * FROM diary_entries ORDER BY date DESC")
    suspend fun getAllEntriesAcrossProfiles(): List<DiaryEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: DiaryEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<DiaryEntry>)

    @Query("DELETE FROM diary_entries WHERE profileId = :profileId AND date = :date")
    suspend fun deleteByDate(profileId: String, date: String)
}