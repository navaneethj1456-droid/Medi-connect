package com.medpulse.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.medpulse.app.data.local.MedPulseDatabase
import com.medpulse.app.data.repository.MedPulseRepository
import com.medpulse.app.domain.model.DoseStatus
import com.medpulse.app.domain.model.FoodTimingRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getLongExtra(NotificationHelper.EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return

        val profileName = intent.getStringExtra(NotificationHelper.EXTRA_PROFILE_NAME) ?: "Me"
        val medicineName = intent.getStringExtra(NotificationHelper.EXTRA_MEDICINE_NAME) ?: "Medicine"
        val dosageText = intent.getStringExtra(NotificationHelper.EXTRA_DOSAGE_TEXT) ?: ""
        val foodTimingName = intent.getStringExtra(NotificationHelper.EXTRA_FOOD_TIMING)
            ?: FoodTimingRule.ANYTIME.name
        val foodTiming = runCatching { FoodTimingRule.valueOf(foodTimingName) }
            .getOrDefault(FoodTimingRule.ANYTIME)
        val slotHHmm = intent.getStringExtra(NotificationHelper.EXTRA_SLOT_HHMM) ?: "08:00"
        val epochDay = intent.getLongExtra(NotificationHelper.EXTRA_EPOCH_DAY, LocalDate.now().toEpochDay())
        val soundEnabled = intent.getBooleanExtra(NotificationHelper.EXTRA_SOUND_ENABLED, true)

        NotificationHelper.showDoseReminderNotification(
            context = context,
            scheduleId = scheduleId,
            profileName = profileName,
            medicineName = medicineName,
            dosageText = dosageText,
            foodTiming = foodTiming,
            slotHHmm = slotHHmm,
            epochDay = epochDay,
            soundEnabled = soundEnabled
        )

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = MedPulseDatabase.getInstance(context)
                val schedule = db.scheduledMedicineDao().getById(scheduleId)
                if (schedule != null && schedule.isActive) {
                    val profile = db.familyProfileDao().getById(schedule.profileId)
                    ReminderScheduler.scheduleForMedicine(context, schedule, profile)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val notificationId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, -1)
        val scheduleId = intent.getLongExtra(NotificationHelper.EXTRA_SCHEDULE_ID, -1L)
        val slotHHmm = intent.getStringExtra(NotificationHelper.EXTRA_SLOT_HHMM) ?: "08:00"
        val epochDay = intent.getLongExtra(NotificationHelper.EXTRA_EPOCH_DAY, LocalDate.now().toEpochDay())

        if (notificationId != -1) {
            NotificationHelper.cancelNotification(context, notificationId)
        }
        if (scheduleId <= 0L) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = MedPulseRepository(MedPulseDatabase.getInstance(context))
                val date = LocalDate.ofEpochDay(epochDay)
                when (action) {
                    NotificationHelper.ACTION_MARK_TAKEN -> {
                        repo.markDoseStatus(scheduleId, date, slotHHmm, DoseStatus.TAKEN)
                    }
                    NotificationHelper.ACTION_SKIP_DOSE -> {
                        repo.markDoseStatus(scheduleId, date, slotHHmm, DoseStatus.SKIPPED)
                    }
                    NotificationHelper.ACTION_SNOOZE_15M -> {
                        val profileName = intent.getStringExtra(NotificationHelper.EXTRA_PROFILE_NAME) ?: "Me"
                        val medicineName = intent.getStringExtra(NotificationHelper.EXTRA_MEDICINE_NAME) ?: "Medicine"
                        val dosageText = intent.getStringExtra(NotificationHelper.EXTRA_DOSAGE_TEXT) ?: ""
                        val foodTimingName = intent.getStringExtra(NotificationHelper.EXTRA_FOOD_TIMING)
                            ?: FoodTimingRule.ANYTIME.name
                        val soundEnabled = intent.getBooleanExtra(NotificationHelper.EXTRA_SOUND_ENABLED, true)

                        val snoozedUntil = ReminderScheduler.scheduleSnooze(
                            context = context,
                            scheduleId = scheduleId,
                            profileName = profileName,
                            medicineName = medicineName,
                            dosageText = dosageText,
                            foodTimingName = foodTimingName,
                            slotHHmm = slotHHmm,
                            epochDay = epochDay,
                            soundEnabled = soundEnabled
                        )
                        repo.markDoseStatus(
                            scheduleId = scheduleId,
                            date = date,
                            slotTimeHHmm = slotHHmm,
                            newStatus = DoseStatus.SNOOZED,
                            snoozedUntilMillis = snoozedUntil
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    NotificationHelper.createChannels(context)
                    ReminderScheduler.rescheduleAll(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
