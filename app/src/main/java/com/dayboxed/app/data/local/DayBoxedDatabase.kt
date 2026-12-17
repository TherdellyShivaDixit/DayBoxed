package com.dayboxed.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

@TypeConverters(DailyTrackerConverters::class)
@Database(
    entities = [DiaryEntry::class, ProfileEntity::class],
    version = 3,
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
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                  .addCallback(object : RoomDatabase.Callback() {
                      override fun onCreate(database: SupportSQLiteDatabase) {
                          database.execSQL(
                              "INSERT OR IGNORE INTO profiles (id, name, createdAt, dailyTrackers) VALUES " +
                                  "('personal', 'Personal', ${System.currentTimeMillis()}, '[]'), " +
                                  "('professional', 'Professional', ${System.currentTimeMillis()}, '[]')"
                          )
                      }
                  })
                  .build()
                  .also { INSTANCE = it }
            }
        }
    }
}
