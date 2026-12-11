package com.medpulse.app.data.repository

import androidx.room.withTransaction
import com.medpulse.app.data.backup.BackupSerializer
import com.medpulse.app.data.local.DoseLogEntity
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.data.local.MedPulseDatabase
import com.medpulse.app.data.local.ScheduledMedicineEntity
import com.medpulse.app.domain.model.AdherenceSummary
import com.medpulse.app.domain.model.DoseStatus
import com.medpulse.app.domain.model.FoodTimingRule
import com.medpulse.app.domain.model.MedicineForm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

data class DailyDoseItem(
    val schedule: ScheduledMedicineEntity,
    val profile: FamilyProfileEntity?,
    val date: LocalDate,
    val slotTimeHHmm: String,
    val scheduledTimeMillis: Long,
    val status: DoseStatus,
    val actionTimeMillis: Long?,
    val snoozedUntilMillis: Long?
)

class MedPulseRepository(private val db: MedPulseDatabase) {
    private val profileDao = db.familyProfileDao()
    private val scheduleDao = db.scheduledMedicineDao()
    private val doseLogDao = db.doseLogDao()

    val profilesFlow: Flow<List<FamilyProfileEntity>> = profileDao.observeAll()
    val schedulesFlow: Flow<List<ScheduledMedicineEntity>> = scheduleDao.observeAll()
    val recentLogsFlow: Flow<List<DoseLogEntity>> = doseLogDao.observeRecent()

    suspend fun ensureDefaultProfile(): FamilyProfileEntity {
        val existing = profileDao.getAll()
        if (existing.isNotEmpty()) return existing.first()
        val defaultProfile = FamilyProfileEntity(
            name = "Me",
            relationship = "Self",
            ageGroup = "Adult",
            allergies = "",
            notes = "Primary medication profile",
            avatarColorHex = 0xFF0D7377,
            isDefault = true
        )
        val newId = profileDao.insert(defaultProfile)
        return defaultProfile.copy(id = newId)
    }

    suspend fun saveProfile(profile: FamilyProfileEntity): Long {
        return if (profile.id == 0L) {
            profileDao.insert(profile)
        } else {
            profileDao.update(profile)
            profile.id
        }
    }

    suspend fun deleteProfile(profile: FamilyProfileEntity) {
        if (!profile.isDefault) {
            profileDao.delete(profile)
        }
    }

    suspend fun saveSchedule(schedule: ScheduledMedicineEntity): Long {
        return if (schedule.id == 0L) {
            scheduleDao.insert(schedule)
        } else {
            scheduleDao.update(schedule)
            schedule.id
        }
    }

    suspend fun getScheduleById(id: Long): ScheduledMedicineEntity? = scheduleDao.getById(id)

    suspend fun getAllActiveSchedules(): List<ScheduledMedicineEntity> = scheduleDao.getAllActive()

    suspend fun setScheduleActive(scheduleId: Long, active: Boolean) {
        scheduleDao.setActive(scheduleId, active)
    }

    suspend fun deleteSchedule(scheduleId: Long) {
        scheduleDao.deleteById(scheduleId)
    }

    suspend fun refillMedicine(scheduleId: Long, addedQuantity: Int) {
        if (addedQuantity <= 0) return
        db.withTransaction {
            val existing = scheduleDao.getById(scheduleId) ?: return@withTransaction
            val newRemaining = existing.remainingPills + addedQuantity
            val newTotal = maxOf(existing.totalPills, newRemaining)
            scheduleDao.update(
                existing.copy(
                    remainingPills = newRemaining,
                    totalPills = newTotal
                )
            )
        }
    }

    fun observeDailyDoses(date: LocalDate, selectedProfileId: Long?): Flow<List<DailyDoseItem>> {
        val epochDay = date.toEpochDay()
        return combine(
            profilesFlow,
            schedulesFlow,
            doseLogDao.observeByDate(epochDay)
        ) { profiles, schedules, logs ->
            val profileMap = profiles.associateBy { it.id }
            val logMap = logs.associateBy { "${it.scheduleId}|${it.slotTimeHHmm}" }

            schedules
                .filter { schedule ->
                    (selectedProfileId == null || schedule.profileId == selectedProfileId) &&
                        schedule.isScheduledForDate(date)
                }
                .flatMap { schedule ->
                    schedule.reminderTimes.map { slotHHmm ->
                        val log = logMap["${schedule.id}|$slotHHmm"]
                        val scheduledMillis = toEpochMillis(date, slotHHmm)
                        DailyDoseItem(
                            schedule = schedule,
                            profile = profileMap[schedule.profileId],
                            date = date,
                            slotTimeHHmm = slotHHmm,
                            scheduledTimeMillis = log?.scheduledTimeMillis ?: scheduledMillis,
                            status = log?.status ?: DoseStatus.PENDING,
                            actionTimeMillis = log?.actionTimeMillis,
                            snoozedUntilMillis = log?.snoozedUntilMillis
                        )
                    }
                }
                .sortedWith(compareBy({ it.slotTimeHHmm }, { it.schedule.medicineName }))
        }
    }

    suspend fun markDoseStatus(
        scheduleId: Long,
        date: LocalDate,
        slotTimeHHmm: String,
        newStatus: DoseStatus,
        snoozedUntilMillis: Long? = null
    ) {
        val epochDay = date.toEpochDay()
        db.withTransaction {
            val schedule = scheduleDao.getById(scheduleId) ?: return@withTransaction
            val existingLog = doseLogDao.getBySlot(scheduleId, epochDay, slotTimeHHmm)
            val prevStatus = existingLog?.status ?: DoseStatus.PENDING

            // Adjust remaining pills atomically if transitioning to/from TAKEN
            if (prevStatus != DoseStatus.TAKEN && newStatus == DoseStatus.TAKEN) {
                scheduleDao.adjustRemainingPills(scheduleId, -schedule.pillsPerDose)
            } else if (prevStatus == DoseStatus.TAKEN && newStatus != DoseStatus.TAKEN) {
                scheduleDao.adjustRemainingPills(scheduleId, schedule.pillsPerDose)
            }

            if (newStatus == DoseStatus.PENDING) {
                doseLogDao.deleteBySlot(scheduleId, epochDay, slotTimeHHmm)
            } else {
                val scheduledMillis = toEpochMillis(date, slotTimeHHmm)
                doseLogDao.upsert(
                    DoseLogEntity(
                        id = existingLog?.id ?: 0L,
                        scheduleId = schedule.id,
                        profileId = schedule.profileId,
                        medicineName = schedule.medicineName,
                        dosageText = schedule.dosageText,
                        scheduledDateEpochDay = epochDay,
                        slotTimeHHmm = slotTimeHHmm,
                        scheduledTimeMillis = scheduledMillis,
                        statusName = newStatus.name,
                        actionTimeMillis = System.currentTimeMillis(),
                        snoozedUntilMillis = snoozedUntilMillis
                    )
                )
            }
        }
    }

    fun observeAdherenceSummary(
        selectedProfileId: Long?,
        lookbackDays: Int = 7
    ): Flow<AdherenceSummary> {
        val today = LocalDate.now()
        val startDay = today.minusDays((lookbackDays - 1).toLong())
        return combine(
            schedulesFlow,
            doseLogDao.observeSince(startDay.toEpochDay())
        ) { schedules, logs ->
            val filteredSchedules = schedules.filter {
                selectedProfileId == null || it.profileId == selectedProfileId
            }
            val logMap = logs.associateBy {
                "${it.scheduleId}|${it.scheduledDateEpochDay}|${it.slotTimeHHmm}"
            }

            var totalExpected = 0
            var taken = 0
            var skipped = 0
            var streak = 0
            var streakBroken = false

            // Walk backward from today to compute streak + overall lookback stats
            for (offset in 0 until lookbackDays) {
                val day = today.minusDays(offset.toLong())
                val epochDay = day.toEpochDay()
                var dayExpected = 0
                var dayTaken = 0

                for (schedule in filteredSchedules) {
                    if (schedule.isScheduledForDate(day)) {
                        for (slot in schedule.reminderTimes) {
                            dayExpected++
                            val log = logMap["${schedule.id}|$epochDay|$slot"]
                            when (log?.status) {
                                DoseStatus.TAKEN -> dayTaken++
                                DoseStatus.SKIPPED -> skipped++
                                else -> {}
                            }
                        }
                    }
                }

                totalExpected += dayExpected
                taken += dayTaken

                if (!streakBroken && dayExpected > 0) {
                    if (dayTaken == dayExpected) {
                        streak++
                    } else if (offset > 0) {
                        // Don't break streak if today still has pending doses
                        streakBroken = true
                    }
                }
            }

            val pending = (totalExpected - taken - skipped).coerceAtLeast(0)
            val pct = if (totalExpected == 0) 100 else ((taken * 100f) / totalExpected).toInt().coerceIn(0, 100)
            AdherenceSummary(
                totalScheduled = totalExpected,
                takenCount = taken,
                skippedCount = skipped,
                pendingCount = pending,
                adherencePercent = pct,
                currentStreakDays = streak
            )
        }
    }

    suspend fun exportBackupJson(): String {
        val profiles = profileDao.getAll()
        val schedules = scheduleDao.getAll()
        val logs = doseLogDao.getAll()
        return BackupSerializer.exportToJson(profiles, schedules, logs)
    }

    suspend fun importBackupJson(rawJson: String): Result<Int> {
        return runCatching {
            val backup = BackupSerializer.parseFromJson(rawJson)
            require(backup.profiles.isNotEmpty()) {
                "Backup contains no profiles."
            }
            var importedSchedules = 0
            db.withTransaction {
                doseLogDao.deleteAll()
                scheduleDao.deleteAll()
                profileDao.deleteAll()

                val profileIdMap = mutableMapOf<Long, Long>()
                backup.profiles.forEachIndexed { idx, p ->
                    val newId = profileDao.insert(
                        FamilyProfileEntity(
                            name = p.name,
                            relationship = p.relationship,
                            ageGroup = p.ageGroup,
                            allergies = p.allergies,
                            notes = p.notes,
                            avatarColorHex = p.avatarColorHex,
                            isDefault = p.isDefault || idx == 0,
                            createdAtEpochMs = p.createdAtEpochMs
                        )
                    )
                    profileIdMap[p.id] = newId
                }

                val fallbackProfileId = profileIdMap.values.first()
                val scheduleIdMap = mutableMapOf<Long, Long>()
                backup.schedules.forEach { s ->
                    val mappedProfileId = profileIdMap[s.profileId] ?: fallbackProfileId
                    val validForm = runCatching { MedicineForm.valueOf(s.formName).name }
                        .getOrDefault(MedicineForm.TABLET.name)
                    val validFood = runCatching { FoodTimingRule.valueOf(s.foodTimingName).name }
                        .getOrDefault(FoodTimingRule.ANYTIME.name)
                    val newSchedId = scheduleDao.insert(
                        ScheduledMedicineEntity(
                            profileId = mappedProfileId,
                            encyclopediaId = s.encyclopediaId,
                            medicineName = s.medicineName,
                            activeIngredientsCsv = s.activeIngredientsCsv,
                            dosageText = s.dosageText,
                            formName = validForm,
                            foodTimingName = validFood,
                            reminderTimesCsv = s.reminderTimesCsv,
                            daysOfWeekMask = s.daysOfWeekMask,
                            startDateEpochDay = s.startDateEpochDay,
                            endDateEpochDay = s.endDateEpochDay,
                            totalPills = s.totalPills,
                            remainingPills = s.remainingPills,
                            pillsPerDose = s.pillsPerDose,
                            refillThresholdDays = s.refillThresholdDays,
                            notes = s.notes,
                            isActive = s.isActive,
                            soundEnabled = s.soundEnabled,
                            createdAtEpochMs = s.createdAtEpochMs
                        )
                    )
                    scheduleIdMap[s.id] = newSchedId
                    importedSchedules++
                }

                backup.doseLogs.forEach { l ->
                    val mappedSchedId = scheduleIdMap[l.scheduleId] ?: return@forEach
                    val mappedProfileId = profileIdMap[l.profileId] ?: fallbackProfileId
                    val validStatus = runCatching { DoseStatus.valueOf(l.statusName).name }
                        .getOrDefault(DoseStatus.PENDING.name)
                    doseLogDao.upsert(
                        DoseLogEntity(
                            scheduleId = mappedSchedId,
                            profileId = mappedProfileId,
                            medicineName = l.medicineName,
                            dosageText = l.dosageText,
                            scheduledDateEpochDay = l.scheduledDateEpochDay,
                            slotTimeHHmm = l.slotTimeHHmm,
                            scheduledTimeMillis = l.scheduledTimeMillis,
                            statusName = validStatus,
                            actionTimeMillis = l.actionTimeMillis,
                            snoozedUntilMillis = l.snoozedUntilMillis,
                            notes = l.notes
                        )
                    )
                }
            }
            importedSchedules
        }
    }

    companion object {
        fun toEpochMillis(date: LocalDate, slotTimeHHmm: String): Long {
            val parts = slotTimeHHmm.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
            val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            return LocalDateTime.of(date, LocalTime.of(hour, minute))
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }
    }
}
