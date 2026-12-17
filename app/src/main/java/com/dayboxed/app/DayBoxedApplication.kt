package com.dayboxed.app

import android.app.Application
import com.dayboxed.app.data.local.AppPreferences
import com.dayboxed.app.data.local.DayBoxedDatabase
import com.dayboxed.app.data.remote.GoogleDriveSyncManager
import com.dayboxed.app.data.repository.DiaryRepository
import com.dayboxed.app.notifications.AlarmScheduler
import com.dayboxed.app.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DayBoxedApplication : Application() {

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: DayBoxedDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var driveSyncManager: GoogleDriveSyncManager
        private set
    lateinit var repository: DiaryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = DayBoxedDatabase.getInstance(this)
        preferences = AppPreferences(this)
        driveSyncManager = GoogleDriveSyncManager(this)
        repository = DiaryRepository(
            database = database,
            diaryDao = database.diaryDao(),
            profileDao = database.profileDao(),
            driveSyncManager = driveSyncManager,
            preferences = preferences
        )

        startupScope.launch {
            NotificationHelper.createNotificationChannels(this@DayBoxedApplication)
            AlarmScheduler.scheduleAllDailyAlarms(this@DayBoxedApplication)
        }
    }
}
