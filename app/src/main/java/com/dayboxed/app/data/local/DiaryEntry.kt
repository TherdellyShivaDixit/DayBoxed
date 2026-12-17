package com.dayboxed.app.data.local

import androidx.room.Entity
import androidx.room.ColumnInfo

/**
 * Represents a single daily diary log.
 * [date] uses strict ISO-8601 format: "YYYY-MM-DD" (e.g., "2026-12-16").
 * [rating] supports 0.5f through 5.0f in 0.5f increments (0-star removed).
 * [note] is capped at 200 characters in the UI.
 * [profileId] identifies which profile this entry belongs to.
 * [status] "planned" for future-dated goal entries; "logged" for completed entries.
 */
@Entity(
    tableName = "diary_entries",
    primaryKeys = ["profileId", "date"]
)
data class DiaryEntry(
    val profileId: String,
    val date: String,
    val note: String,
    val rating: Float,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'logged'")
    val status: String = "logged",
    @ColumnInfo(defaultValue = "'{}'")
    val trackerValues: Map<String, Boolean> = emptyMap()
)