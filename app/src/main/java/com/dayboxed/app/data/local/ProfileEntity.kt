package com.dayboxed.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo
import androidx.room.TypeConverters

/**
 * Represents a user-defined diary profile.
 * Two protected default profiles: "personal" (Personal) and "professional" (Professional).
 */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'[]'")
    val dailyTrackers: List<DailyTracker> = emptyList()
)

object ProfileEntityConverter {
    fun defaultIds(): List<Pair<String, String>> = listOf(
        "personal" to "Personal",
        "professional" to "Professional"
    )
}
