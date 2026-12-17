package com.dayboxed.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // Add Profile table
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS profiles (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                createdAt INTEGER NOT NULL
            )
        """)

        // Insert default profiles if none exist
        database.execSQL("""
            INSERT OR IGNORE INTO profiles (id, name, createdAt)
            VALUES
                ('personal', 'Personal', strftime('%s', 'now')),
                ('professional', 'Professional', strftime('%s', 'now'))
        """)

        // Update diary_entries to have profileId and status fields
        database.execSQL("ALTER TABLE diary_entries ADD COLUMN profileId TEXT NOT NULL DEFAULT 'personal'")
        database.execSQL("ALTER TABLE diary_entries ADD COLUMN status TEXT NOT NULL DEFAULT 'logged'")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE profiles ADD COLUMN dailyTrackers TEXT NOT NULL DEFAULT '[]'")

        val statusColumn = if (database.hasColumn("diary_entries", "status")) {
            "`status`"
        } else {
            "'logged'"
        }

        database.execSQL(
            """
                CREATE TABLE `diary_entries_new` (
                    `profileId` TEXT NOT NULL,
                    `date` TEXT NOT NULL,
                    `note` TEXT NOT NULL,
                    `rating` REAL NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    `status` TEXT NOT NULL DEFAULT 'logged',
                    `trackerValues` TEXT NOT NULL DEFAULT '{}',
                    PRIMARY KEY(`profileId`, `date`)
                )
            """.trimIndent()
        )
        database.execSQL(
            """
                INSERT INTO `diary_entries_new`
                    (`profileId`, `date`, `note`, `rating`, `createdAt`, `updatedAt`, `status`, `trackerValues`)
                SELECT `profileId`, `date`, `note`,
                    CASE WHEN `rating` < 0.5 THEN 0.5 ELSE `rating` END,
                    `createdAt`, `updatedAt`, $statusColumn, '{}'
                FROM `diary_entries`
            """.trimIndent()
        )
        database.execSQL("DROP TABLE `diary_entries`")
        database.execSQL("ALTER TABLE `diary_entries_new` RENAME TO `diary_entries`")
    }
}

private fun SupportSQLiteDatabase.hasColumn(tableName: String, columnName: String): Boolean {
    query("PRAGMA table_info(`$tableName`)").use { cursor ->
        val nameColumn = cursor.getColumnIndexOrThrow("name")
        while (cursor.moveToNext()) {
            if (cursor.getString(nameColumn) == columnName) return true
        }
    }
    return false
}
