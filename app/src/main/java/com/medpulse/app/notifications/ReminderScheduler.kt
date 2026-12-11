package com.medpulse.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.data.local.MedPulseDatabase
import com.medpulse.app.data.local.ScheduledMedicineEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object ReminderScheduler {

    fun canScheduleExactAlarms(context: Context): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    suspend fun rescheduleAll(context: Context) {
        val db = MedPulseDatabase.getInstance(context)
        val profiles = db.familyProfileDao().getAll().associateBy { it.id }
        val schedules = db.scheduledMedicineDao().getAll()
        for (schedule in schedules) {
            if (schedule.isActive) {
                scheduleForMedicine(context, schedule, profiles[schedule.profileId])
            } else {
                cancelForMedicine(context, schedule)
            }
        }
    }

    fun scheduleForMedicine(
        context: Context,
        schedule: ScheduledMedicineEntity,
        profile: FamilyProfileEntity?
    ) {
        cancelForMedicine(context, schedule)
        if (!schedule.isActive) return

        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val now = LocalDateTime.now()

        for (slotHHmm in schedule.reminderTimes) {
            val nextTrigger = findNextOccurrence(schedule, slotHHmm, now) ?: continue
            val triggerMillis = nextTrigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val epochDay = nextTrigger.toLocalDate().toEpochDay()

            val pendingIntent = buildAlarmPendingIntent(
                context = context,
                scheduleId = schedule.id,
                profileName = profile?.name ?: "Me",
                medicineName = schedule.medicineName,
                dosageText = schedule.dosageText,
                foodTimingName = schedule.foodTiming.name,
                slotHHmm = slotHHmm,
                epochDay = epochDay,
                soundEnabled = schedule.soundEnabled
            )

            setAlarmSafely(alarmManager, triggerMillis, pendingIntent)
        }
    }

    fun scheduleSnooze(
        context: Context,
        scheduleId: Long,
        profileName: String,
        medicineName: String,
        dosageText: String,
        foodTimingName: String,
        slotHHmm: String,
        epochDay: Long,
        soundEnabled: Boolean,
        snoozeMinutes: Long = 15L
    ): Long {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val triggerMillis = System.currentTimeMillis() + snoozeMinutes * 60_000L
        if (alarmManager != null) {
            val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
                putExtra(NotificationHelper.EXTRA_SCHEDULE_ID, scheduleId)
                putExtra(NotificationHelper.EXTRA_PROFILE_NAME, profileName)
                putExtra(NotificationHelper.EXTRA_MEDICINE_NAME, medicineName)
                putExtra(NotificationHelper.EXTRA_DOSAGE_TEXT, dosageText)
                putExtra(NotificationHelper.EXTRA_FOOD_TIMING, foodTimingName)
                putExtra(NotificationHelper.EXTRA_SLOT_HHMM, slotHHmm)
                putExtra(NotificationHelper.EXTRA_EPOCH_DAY, epochDay)
                putExtra(NotificationHelper.EXTRA_SOUND_ENABLED, soundEnabled)
            }
            val requestCode = buildRequestCode(scheduleId, slotHHmm) + 500_000
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            setAlarmSafely(alarmManager, triggerMillis, pendingIntent)
        }
        return triggerMillis
    }

    fun cancelForMedicine(context: Context, schedule: ScheduledMedicineEntity) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        for (slotHHmm in schedule.reminderTimes) {
            val intent = Intent(context, ReminderAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                buildRequestCode(schedule.id, slotHHmm),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
    }

    private fun setAlarmSafely(
        alarmManager: AlarmManager,
        triggerMillis: Long,
        pendingIntent: PendingIntent
    ) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        }
    }

    private fun findNextOccurrence(
        schedule: ScheduledMedicineEntity,
        slotHHmm: String,
        after: LocalDateTime
    ): LocalDateTime? {
        val parts = slotHHmm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
        val slotTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))

        for (dayOffset in 0L..14L) {
            val candidateDate: LocalDate = after.toLocalDate().plusDays(dayOffset)
            if (!schedule.isScheduledForDate(candidateDate)) continue
            val candidateDateTime = LocalDateTime.of(candidateDate, slotTime)
            if (candidateDateTime.isAfter(after.plusSeconds(15))) {
                return candidateDateTime
            }
        }
        return null
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        scheduleId: Long,
        profileName: String,
        medicineName: String,
        dosageText: String,
        foodTimingName: String,
        slotHHmm: String,
        epochDay: Long,
        soundEnabled: Boolean
    ): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(NotificationHelper.EXTRA_SCHEDULE_ID, scheduleId)
            putExtra(NotificationHelper.EXTRA_PROFILE_NAME, profileName)
            putExtra(NotificationHelper.EXTRA_MEDICINE_NAME, medicineName)
            putExtra(NotificationHelper.EXTRA_DOSAGE_TEXT, dosageText)
            putExtra(NotificationHelper.EXTRA_FOOD_TIMING, foodTimingName)
            putExtra(NotificationHelper.EXTRA_SLOT_HHMM, slotHHmm)
            putExtra(NotificationHelper.EXTRA_EPOCH_DAY, epochDay)
            putExtra(NotificationHelper.EXTRA_SOUND_ENABLED, soundEnabled)
        }
        return PendingIntent.getBroadcast(
            context,
            buildRequestCode(scheduleId, slotHHmm),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildRequestCode(scheduleId: Long, slotHHmm: String): Int {
        val hhmmInt = slotHHmm.replace(":", "").toIntOrNull() ?: 0
        return ((scheduleId * 10_000L) + hhmmInt).toInt()
    }
}
