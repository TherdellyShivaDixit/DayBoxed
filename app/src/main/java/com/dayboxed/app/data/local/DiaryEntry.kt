package com.dayboxed.app.data.local

import androidx.room.Entity

/**
 * Represents a single daily diary log.
 * [date] uses strict ISO-8601 format: "YYYY-MM-DD" (e.g., "2026-12-16").
 * [rating] supports 0.0f through 5.0f in 0.5f increments.
 * [note] is capped at 200 characters in the UI.
 */
@Entity(tableName = "diary_entries", primaryKeys = ["profileId", "date"])
data class DiaryEntry(
    val date: String,
    val note: String,
    val rating: Float,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val profileId: String = ProfileEntity.ID_PERSONAL
)
