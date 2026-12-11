package com.medpulse.app.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.medpulse.app.MainActivity
import com.medpulse.app.R
import com.medpulse.app.domain.i18n.LanguagePreferences
import com.medpulse.app.domain.i18n.stringsFor
import com.medpulse.app.domain.model.FoodTimingRule

object NotificationHelper {
    const val CHANNEL_REMINDERS = "medpulse_reminders_v1"
    const val CHANNEL_REFILLS = "medpulse_refills_v1"

    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    const val EXTRA_PROFILE_NAME = "extra_profile_name"
    const val EXTRA_MEDICINE_NAME = "extra_medicine_name"
    const val EXTRA_DOSAGE_TEXT = "extra_dosage_text"
    const val EXTRA_FOOD_TIMING = "extra_food_timing"
    const val EXTRA_SLOT_HHMM = "extra_slot_hhmm"
    const val EXTRA_EPOCH_DAY = "extra_epoch_day"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_SOUND_ENABLED = "extra_sound_enabled"

    const val ACTION_MARK_TAKEN = "com.medpulse.app.ACTION_MARK_TAKEN"
    const val ACTION_SNOOZE_15M = "com.medpulse.app.ACTION_SNOOZE_15M"
    const val ACTION_SKIP_DOSE = "com.medpulse.app.ACTION_SKIP_DOSE"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Medication Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Scheduled medicine reminder alerts with Taken, Snooze, and Skip actions"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 180, 300)
            setSound(alarmSound, audioAttributes)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }

        val refillChannel = NotificationChannel(
            CHANNEL_REFILLS,
            "Refill & Safety Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Low pill stock and medication refill reminders"
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(refillChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showDoseReminderNotification(
        context: Context,
        scheduleId: Long,
        profileName: String,
        medicineName: String,
        dosageText: String,
        foodTiming: FoodTimingRule,
        slotHHmm: String,
        epochDay: Long,
        soundEnabled: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        createChannels(context)

        val notificationId = buildNotificationId(scheduleId, slotHHmm)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val takenIntent = actionPendingIntent(
            context,
            ACTION_MARK_TAKEN,
            notificationId,
            scheduleId,
            profileName,
            medicineName,
            dosageText,
            foodTiming,
            slotHHmm,
            epochDay,
            soundEnabled,
            requestCodeOffset = 1
        )
        val snoozeIntent = actionPendingIntent(
            context,
            ACTION_SNOOZE_15M,
            notificationId,
            scheduleId,
            profileName,
            medicineName,
            dosageText,
            foodTiming,
            slotHHmm,
            epochDay,
            soundEnabled,
            requestCodeOffset = 2
        )
        val skipIntent = actionPendingIntent(
            context,
            ACTION_SKIP_DOSE,
            notificationId,
            scheduleId,
            profileName,
            medicineName,
            dosageText,
            foodTiming,
            slotHHmm,
            epochDay,
            soundEnabled,
            requestCodeOffset = 3
        )

        val strings = stringsFor(LanguagePreferences.getLanguage(context))
        val title = if (profileName.isNotBlank() && profileName != "Me") {
            "[$profileName] ${strings.notifTimeFor} $medicineName"
        } else {
            "${strings.notifTimeFor} $medicineName"
        }
        val foodLabel = strings.foodShortLabel(foodTiming)
        val foodDesc = strings.foodDetailedInstruction(foodTiming)
        val body = "$dosageText • $foodLabel ($slotHHmm)\n$foodDesc"

        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_pill_notification)
            .setContentTitle(title)
            .setContentText("$dosageText • $foodLabel")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, strings.notifMarkTaken, takenIntent)
            .addAction(0, strings.notifSnooze15m, snoozeIntent)
            .addAction(0, strings.notifSkip, skipIntent)

        if (!soundEnabled) {
            builder.setSilent(true)
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked at runtime
        }
    }

    fun showRefillAlertNotification(
        context: Context,
        scheduleId: Long,
        medicineName: String,
        profileName: String,
        remainingPills: Int,
        daysRemaining: Int
    ) {
        if (!hasNotificationPermission(context)) return
        createChannels(context)

        val notificationId = (200_000 + scheduleId).toInt()
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_REFILLS)
            .setSmallIcon(R.drawable.ic_pill_notification)
            .setContentTitle("Refill Needed: $medicineName ($profileName)")
            .setContentText("Only $remainingPills left (~$daysRemaining days remaining). Plan a refill soon.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Ignore
        }
    }

    fun cancelNotification(context: Context, notificationId: Int) {
        NotificationManagerCompat.from(context).cancel(notificationId)
    }

    fun buildNotificationId(scheduleId: Long, slotHHmm: String): Int {
        return ((scheduleId * 10_000L) + slotHHmm.replace(":", "").toIntOrNull().let { it ?: 0 }).toInt()
    }

    private fun actionPendingIntent(
        context: Context,
        action: String,
        notificationId: Int,
        scheduleId: Long,
        profileName: String,
        medicineName: String,
        dosageText: String,
        foodTiming: FoodTimingRule,
        slotHHmm: String,
        epochDay: Long,
        soundEnabled: Boolean,
        requestCodeOffset: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(EXTRA_PROFILE_NAME, profileName)
            putExtra(EXTRA_MEDICINE_NAME, medicineName)
            putExtra(EXTRA_DOSAGE_TEXT, dosageText)
            putExtra(EXTRA_FOOD_TIMING, foodTiming.name)
            putExtra(EXTRA_SLOT_HHMM, slotHHmm)
            putExtra(EXTRA_EPOCH_DAY, epochDay)
            putExtra(EXTRA_SOUND_ENABLED, soundEnabled)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId * 10 + requestCodeOffset,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
