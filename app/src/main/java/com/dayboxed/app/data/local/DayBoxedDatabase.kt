package com.dayboxed.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DiaryEntry::class, ProfileEntity::class],
    version = 2,
    exportSchema = false
)
abstract class DayBoxedDatabase : RoomDatabase() {

    abstract fun diaryDao(): DiaryDao
    abstract fun profileDao(): ProfileDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `profiles` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO `profiles` (`id`, `name`, `createdAt`) VALUES " +
                        "('personal', 'Personal', 0), ('professional', 'Professional', 1)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `diary_entries_new` (" +
                        "`date` TEXT NOT NULL, `note` TEXT NOT NULL, `rating` REAL NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`profileId` TEXT NOT NULL, PRIMARY KEY(`profileId`, `date`))"
                )
                db.execSQL(
                    "INSERT INTO `diary_entries_new` (`date`, `note`, `rating`, `createdAt`, `updatedAt`, `profileId`) " +
                        "SELECT `date`, `note`, `rating`, `createdAt`, `updatedAt`, 'personal' FROM `diary_entries`"
                )
                db.execSQL("DROP TABLE `diary_entries`")
                db.execSQL("ALTER TABLE `diary_entries_new` RENAME TO `diary_entries`")
            }
        }

        @Volatile
        private var INSTANCE: DayBoxedDatabase? = null

        fun getInstance(context: Context): DayBoxedDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DayBoxedDatabase::class.java,
                    "dayboxed.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(object : RoomDatabase.Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            db.execSQL(
                                "INSERT OR IGNORE INTO `profiles` (`id`, `name`, `createdAt`) VALUES " +
                                    "('personal', 'Personal', 0), ('professional', 'Professional', 1)"
                            )
                        }
                    })
                    .build().also { INSTANCE = it }
            }
        }
    }
}
