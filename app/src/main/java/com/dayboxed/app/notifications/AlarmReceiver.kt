package com.dayboxed.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dayboxed.app.data.local.AppPreferences
import com.dayboxed.app.data.local.DayBoxedDatabase
import com.dayboxed.app.domain.MemoryEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = AppPreferences(context)
                val database = DayBoxedDatabase.getInstance(context)
                val dao = database.diaryDao()
                val profileDao = database.profileDao()
                val today = LocalDate.now()

                when (action) {
                    AlarmScheduler.ACTION_NIGHT_REMINDER -> {
                        if (prefs.remindersEnabled) {
                            val profiles = profileDao.getAllProfilesOnce()
                            val loggedProfileIds = dao.getEntriesByDateAcrossProfiles(today.toString())
                                .map { it.profileId }
                                .toSet()
                            val unloggedProfiles = profiles.filterNot { it.id in loggedProfileIds }
                            if (unloggedProfiles.isNotEmpty()) {
                                NotificationHelper.showNightReminder(context, today, unloggedProfiles)
                            }
                        }
                    }

                    AlarmScheduler.ACTION_MORNING_FALLBACK -> {
                        if (prefs.remindersEnabled) {
                            val yesterday = today.minusDays(1)
                            val profiles = profileDao.getAllProfilesOnce()
                            val loggedProfileIds = dao.getEntriesByDateAcrossProfiles(yesterday.toString())
                                .map { it.profileId }
                                .toSet()
                            val unloggedProfiles = profiles.filterNot { it.id in loggedProfileIds }
                            if (unloggedProfiles.isNotEmpty()) {
                                NotificationHelper.showMorningFallbackReminder(context, yesterday, unloggedProfiles)
                            }
                        }
                    }

                    AlarmScheduler.ACTION_MEMORY_ALERT -> {
                        val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
                        val pastEntries = dao.getAllPastYearsOnThisDay(monthDay, today.year.toString())
                        val profiles = profileDao.getAllProfilesOnce()
                        val todayEntries = dao.getEntriesByDateAcrossProfiles(today.toString())
                            .associateBy { it.profileId }
                        val memories = profiles.mapNotNull { profile ->
                            val profilePastEntries = pastEntries.filter { it.profileId == profile.id }
                            val memory = MemoryEngine.computeOnThisDayMemory(
                                profilePastEntries,
                                todayEntries[profile.id]
                            )
                            memory?.let { ProfileMemory(profile, it) }
                        }
                        NotificationHelper.showOnThisDayMemoryNotification(context, memories, today)
                    }
                }

                // Always re-arm for tomorrow's exact occurrence
                AlarmScheduler.scheduleNextForAction(context, action)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
