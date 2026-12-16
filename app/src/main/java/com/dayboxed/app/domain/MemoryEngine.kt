package com.dayboxed.app.domain

import com.dayboxed.app.data.local.DiaryEntry

data class OnThisDayMemory(
    val highestRating: Float,
    val topEntries: List<DiaryEntry>,
    val totalPastYears: Int,
    val todayEntry: DiaryEntry?
) {
    /** Positive means today beat the best past year; 0 means matched; null means today not logged yet. */
    val deltaFromBest: Float?
        get() = todayEntry?.let { it.rating - highestRating }
}

object MemoryEngine {

    /**
     * Picks the past year(s) with the highest star rating on this calendar date.
     * - If 2024 had 3.0★ and 2025 had 5.0★ -> returns only 2025 (5.0★).
     * - If 2024 and 2025 both had 4.5★ -> returns BOTH tied entries.
     */
    fun computeOnThisDayMemory(
        pastYearEntries: List<DiaryEntry>,
        todayEntry: DiaryEntry?
    ): OnThisDayMemory? {
        if (pastYearEntries.isEmpty()) return null
        val maxRating = pastYearEntries.maxOf { it.rating }
        val winners = pastYearEntries
            .filter { it.rating == maxRating }
            .sortedByDescending { it.date }

        return OnThisDayMemory(
            highestRating = maxRating,
            topEntries = winners,
            totalPastYears = pastYearEntries.size,
            todayEntry = todayEntry
        )
    }
}
