package com.dayboxed.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val ID_PERSONAL = "personal"
        const val ID_PROFESSIONAL = "professional"

        val DEFAULTS = listOf(
            ProfileEntity(ID_PERSONAL, "Personal", 0L),
            ProfileEntity(ID_PROFESSIONAL, "Professional", 1L)
        )
    }
}
