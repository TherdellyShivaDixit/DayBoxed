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
