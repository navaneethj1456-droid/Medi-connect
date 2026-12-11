package com.medpulse.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.medpulse.app.data.local.MedPulseDatabase
import com.medpulse.app.domain.safety.InteractionSafetyEngine
import com.medpulse.app.domain.safety.ScheduledMedSnapshot
import java.util.concurrent.TimeUnit

class RefillCheckWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val db = MedPulseDatabase.getInstance(applicationContext)
        val profiles = db.familyProfileDao().getAll().associateBy { it.id }
        val activeSchedules = db.scheduledMedicineDao().getAllActive()

        for (schedule in activeSchedules) {
            val snapshot = ScheduledMedSnapshot(
                scheduleId = schedule.id,
                profileId = schedule.profileId,
                medicineName = schedule.medicineName,
                encyclopediaId = schedule.encyclopediaId,
                activeIngredients = schedule.activeIngredients,
                reminderTimesHHmm = schedule.reminderTimes,
                totalPills = schedule.totalPills,
                remainingPills = schedule.remainingPills,
                pillsPerDose = schedule.pillsPerDose,
                refillThresholdDays = schedule.refillThresholdDays,
                isActive = schedule.isActive
            )
            val refill = InteractionSafetyEngine.computeRefillStatus(snapshot)
            if (refill.isLowStock) {
                NotificationHelper.showRefillAlertNotification(
                    context = applicationContext,
                    scheduleId = schedule.id,
                    medicineName = schedule.medicineName,
                    profileName = profiles[schedule.profileId]?.name ?: "Me",
                    remainingPills = refill.remainingPills,
                    daysRemaining = refill.estimatedDaysRemaining
                )
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "medpulse_refill_check"

        fun schedulePeriodicCheck(context: Context) {
            val request = PeriodicWorkRequestBuilder<RefillCheckWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
