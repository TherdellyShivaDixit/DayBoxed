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
import com.dayboxed.app.data.local.ProfileEntity
import com.dayboxed.app.domain.OnThisDayMemory
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class ProfileMemory(
    val profile: ProfileEntity,
    val memory: OnThisDayMemory
)

object NotificationHelper {

    const val CHANNEL_REMINDERS = "dayboxed_reminders"
    const val CHANNEL_MEMORIES = "dayboxed_memories"

    const val NOTIF_ID_NIGHT = 1001
    const val NOTIF_ID_MORNING = 1002
    const val NOTIF_ID_MEMORY = 1003

    const val EXTRA_OPEN_COMPOSER = "extra_open_composer"
    const val EXTRA_TARGET_DATE = "extra_target_date"
    const val EXTRA_TARGET_PROFILE_ID = "extra_target_profile_id"

    fun createNotificationChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDERS,
                "Daily Log Reminders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Customizable end-of-day and morning missed-day log reminders"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_MEMORIES,
                "On This Day Memories",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "3:00 AM daily flashbacks across your profiles"
            }
        )
    }

    fun showNightReminder(context: Context, today: LocalDate, unloggedProfiles: List<ProfileEntity>) {
        if (!canPostNotifications(context) || unloggedProfiles.isEmpty()) return
        val names = unloggedProfiles.joinToString(", ") { it.name }
        val pendingIntent = buildLaunchIntent(
            context,
            NOTIF_ID_NIGHT,
            openComposer = true,
            targetDate = today.toString(),
            targetProfileId = unloggedProfiles.first().id
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("How was your day?")
            .setContentText("Still to log: $names")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID_NIGHT, notification)
    }

    fun showMorningFallbackReminder(
        context: Context,
        yesterday: LocalDate,
        unloggedProfiles: List<ProfileEntity>
    ) {
        if (!canPostNotifications(context) || unloggedProfiles.isEmpty()) return
        val label = yesterday.format(DateTimeFormatter.ofPattern("MMM d"))
        val names = unloggedProfiles.joinToString(", ") { it.name }
        val pendingIntent = buildLaunchIntent(
            context,
            NOTIF_ID_MORNING,
            openComposer = true,
            targetDate = yesterday.toString(),
            targetProfileId = unloggedProfiles.first().id
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Missed yesterday's log ($label)")
            .setContentText("Still to log for $label: $names")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID_MORNING, notification)
    }

    fun showOnThisDayMemoryNotification(
        context: Context,
        profileMemories: List<ProfileMemory>,
        today: LocalDate
    ) {
        if (!canPostNotifications(context) || profileMemories.isEmpty()) return
        val dateLabel = today.format(DateTimeFormatter.ofPattern("MMM d"))
        val entries = profileMemories.flatMap { profileMemory ->
            profileMemory.memory.topEntries.map { profileMemory.profile.name to it }
        }
        if (entries.isEmpty()) return

        val title = if (entries.size == 1) {
            val (profileName, entry) = entries.first()
            "On This Day • $profileName • ${entry.date.take(4)} • ${formatStarText(entry.rating)}"
        } else {
            "On This Day ($dateLabel) • ${entries.size} top memories"
        }
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        entries.forEach { (profileName, entry) ->
            style.addLine("$profileName • ${entry.date.take(4)} (${formatStarText(entry.rating)}): ${entry.note}")
        }
        style.setSummaryText("Highest-rated memories for $dateLabel")
        val summary = entries.joinToString(" | ") { (profile, entry) -> "$profile: ${entry.note}" }
        val pendingIntent = buildLaunchIntent(
            context,
            NOTIF_ID_MEMORY,
            openComposer = false,
            targetDate = null,
            targetProfileId = null
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_MEMORIES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIF_ID_MEMORY, notification)
    }

    fun formatStarText(rating: Float): String {
        val full = rating.toInt()
        val hasHalf = (rating - full) >= 0.5f
        return if (rating == 0f) {
            "0★"
        } else {
            "★".repeat(full) + if (hasHalf) "½" else ""
        }
    }

    private fun buildLaunchIntent(
        context: Context,
        requestCode: Int,
        openComposer: Boolean,
        targetDate: String?,
        targetProfileId: String?
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_COMPOSER, openComposer)
            if (targetDate != null) putExtra(EXTRA_TARGET_DATE, targetDate)
            if (targetProfileId != null) putExtra(EXTRA_TARGET_PROFILE_ID, targetProfileId)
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
