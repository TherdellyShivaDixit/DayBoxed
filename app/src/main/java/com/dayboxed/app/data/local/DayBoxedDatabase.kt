package com.dayboxed.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DiaryEntry::class, ProfileEntity::class],
    version = 2,
    exportSchema = false
)
abstract class DayBoxedDatabase : RoomDatabase() {

    abstract fun diaryDao(): DiaryDao
    abstract fun profileDao(): ProfileDao

    companion object {
        @Volatile
        private var INSTANCE: DayBoxedDatabase? = null

        fun getInstance(context: Context): DayBoxedDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DayBoxedDatabase::class.java,
                    "dayboxed.db"
                ).addMigrations(MIGRATION_1_2)
                  .build()
                  .also { INSTANCE = it }
            }
        }
    }
}
