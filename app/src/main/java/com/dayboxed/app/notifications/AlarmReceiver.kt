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
                val dao = DayBoxedDatabase.getInstance(context).diaryDao()
                val profileId = prefs.selectedProfileId
                val today = LocalDate.now()

                when (action) {
                    AlarmScheduler.ACTION_NIGHT_REMINDER -> {
                        if (prefs.remindersEnabled) {
                            val todayLog = dao.getEntryByDate(profileId, today.toString())
                            if (todayLog == null) {
                                NotificationHelper.showNightReminder(context, today)
                            }
                        }
                    }

                    AlarmScheduler.ACTION_MORNING_FALLBACK -> {
                        if (prefs.remindersEnabled) {
                            val yesterday = today.minusDays(1)
                            val yesterdayLog = dao.getEntryByDate(profileId, yesterday.toString())
                            if (yesterdayLog == null) {
                                NotificationHelper.showMorningFallbackReminder(context, yesterday)
                            }
                        }
                    }

                    AlarmScheduler.ACTION_MEMORY_ALERT -> {
                        if (prefs.memoryAlertEnabled) {
                            val monthDay = String.format("%02d-%02d", today.monthValue, today.dayOfMonth)
                            val pastEntries = dao.getPastYearsOnThisDay(
                                profileId,
                                monthDay,
                                today.year.toString()
                            )
                            val todayEntry = dao.getEntryByDate(profileId, today.toString())
                            val memory = MemoryEngine.computeOnThisDayMemory(pastEntries, todayEntry)
                            if (memory != null) {
                                NotificationHelper.showOnThisDayMemoryNotification(context, memory, today)
                            }
                        }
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
