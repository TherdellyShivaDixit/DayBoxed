package com.dayboxed.app.domain

import com.dayboxed.app.data.local.DiaryEntry
import java.time.LocalDate
import java.time.YearMonth

data class PeriodStats(
    val entries: List<DiaryEntry>,
    val loggedCount: Int,
    val totalDaysInPeriod: Int,
    val averageRating: Float?,
    val histogram: Map<Float, Int>, // Keys: 0.5f, 1.0f ... 5.0f
    val currentStreak: Int
)

object ProgressCalculator {

    /** 0.5f to 5.0f in 0.5 steps (0-star removed). */
    val ALL_RATING_STEPS: List<Float> = (1..10).map { it / 2f }

    fun calculateForRange(
        allEntries: List<DiaryEntry>,
        startDate: LocalDate,
        endDate: LocalDate,
        today: LocalDate = LocalDate.now()
    ): PeriodStats {
        val startStr = startDate.toString()
        val endStr = endDate.toString()
        val filtered = allEntries
            .filter {
                it.date >= startStr &&
                    it.date <= endStr &&
                    it.date <= today.toString() &&
                    it.status == "logged"
            }
            .sortedByDescending { it.date }

        val histogram = LinkedHashMap<Float, Int>()
        ALL_RATING_STEPS.forEach { step -> histogram[step] = 0 }
        filtered.forEach { entry ->
            val snapped = (entry.rating * 2f).toInt().coerceIn(1, 10) / 2f
            histogram[snapped] = (histogram[snapped] ?: 0) + 1
        }

        val totalDays = (endDate.toEpochDay() - startDate.toEpochDay() + 1).toInt().coerceAtLeast(1)
        val avg = if (filtered.isEmpty()) null else {
            filtered.map { it.rating.coerceIn(0.5f, 5f) }.average().toFloat()
        }

        return PeriodStats(
            entries = filtered,
            loggedCount = filtered.size,
            totalDaysInPeriod = totalDays,
            averageRating = avg,
            histogram = histogram,
            currentStreak = calculateStreak(allEntries, today)
        )
    }

    fun calculateForMonth(
        allEntries: List<DiaryEntry>,
        yearMonth: YearMonth,
        today: LocalDate = LocalDate.now()
    ): PeriodStats {
        return calculateForRange(
            allEntries = allEntries,
            startDate = yearMonth.atDay(1),
            endDate = yearMonth.atEndOfMonth(),
            today = today
        )
    }

    fun calculateStreak(allEntries: List<DiaryEntry>, today: LocalDate = LocalDate.now()): Int {
        val loggedDates = allEntries
            .filter { it.status == "logged" && it.date <= today.toString() }
            .map { it.date }
            .toHashSet()
        var cursor = if (loggedDates.contains(today.toString())) today else today.minusDays(1)
        var streak = 0
        while (loggedDates.contains(cursor.toString())) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}
