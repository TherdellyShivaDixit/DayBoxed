package com.dayboxed.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dayboxed.app.MainActivity
import com.dayboxed.app.R
import com.dayboxed.app.domain.OnThisDayMemory
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object NotificationHelper {

    const val CHANNEL_REMINDERS = "dayboxed_reminders"
    const val CHANNEL_MEMORIES = "dayboxed_memories"

    const val NOTIF_ID_NIGHT = 1001
    const val NOTIF_ID_MORNING = 1002
    const val NOTIF_ID_MEMORY = 1003

    const val EXTRA_OPEN_COMPOSER = "extra_open_composer"
    const val EXTRA_TARGET_DATE = "extra_target_date"

    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Daily Log Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "11:00 PM daily reminder and 5:00 AM missed-day follow-up"
        }

        val memoryChannel = NotificationChannel(
            CHANNEL_MEMORIES,
            "On This Day Memories",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "3:00 AM daily flashbacks showing your highest-rated past year"
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(memoryChannel)
    }

    fun showNightReminder(context: Context, today: LocalDate) {
        if (!canPostNotifications(context)) return

        val pendingIntent = buildLaunchIntent(
            context = context,
            requestCode = NOTIF_ID_NIGHT,
            openComposer = true,
            targetDate = today.toString()
        )
        val quote = ReminderQuoteProvider.forDate(context, today)

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("How was your day?")
            .setContentText(quote)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Log a line in DayBoxed.\n\n“$quote”")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_NIGHT, notification)
    }

    fun showMorningFallbackReminder(context: Context, yesterday: LocalDate) {
        if (!canPostNotifications(context)) return

        val label = yesterday.format(DateTimeFormatter.ofPattern("MMM d"))
        val pendingIntent = buildLaunchIntent(
            context = context,
            requestCode = NOTIF_ID_MORNING,
            openComposer = true,
            targetDate = yesterday.toString()
        )
        val quote = ReminderQuoteProvider.forDate(context, yesterday.plusDays(1))

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Missed yesterday's log ($label)")
            .setContentText(quote)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Add a note for $label.\n\n“$quote”")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_MORNING, notification)
    }

    fun showOnThisDayMemoryNotification(context: Context, memory: OnThisDayMemory, today: LocalDate) {
        if (!canPostNotifications(context)) return

        val dateLabel = today.format(DateTimeFormatter.ofPattern("MMM d"))
        val starString = formatStarText(memory.highestRating)

        val pendingIntent = buildLaunchIntent(
            context = context,
            requestCode = NOTIF_ID_MEMORY,
            openComposer = false,
            targetDate = null
        )

        val title = if (memory.topEntries.size > 1) {
            "On This Day ($dateLabel) • ${memory.topEntries.size} tied at $starString"
        } else {
            val year = memory.topEntries.first().date.take(4)
            "On This Day in $year • $starString"
        }

        val summaryLine = if (memory.topEntries.size == 1) {
            memory.topEntries.first().note
        } else {
            memory.topEntries.joinToString(" | ") { "${it.date.take(4)}: ${it.note}" }
        }

        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        memory.topEntries.forEach { entry ->
            val year = entry.date.take(4)
            style.addLine("$year (${formatStarText(entry.rating)}): ${entry.note}")
        }
        style.setSummaryText("Highest-rated memory for $dateLabel")

        val notification = NotificationCompat.Builder(context, CHANNEL_MEMORIES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(summaryLine)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_MEMORY, notification)
    }

    fun formatStarText(rating: Float): String {
        val normalized = rating.coerceIn(0.5f, 5f)
        val full = normalized.toInt()
        val hasHalf = (normalized - full) >= 0.5f
        return if (full == 0) "½★" else "★".repeat(full) + if (hasHalf) "½" else ""
    }

    private fun buildLaunchIntent(
        context: Context,
        requestCode: Int,
        openComposer: Boolean,
        targetDate: String?
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_COMPOSER, openComposer)
            if (targetDate != null) putExtra(EXTRA_TARGET_DATE, targetDate)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
