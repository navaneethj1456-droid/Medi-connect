package com.medpulse.app.data.backup

import com.medpulse.app.data.local.DoseLogEntity
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.data.local.ScheduledMedicineEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MedPulseBackupV1(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val profiles: List<BackupProfile> = emptyList(),
    val schedules: List<BackupSchedule> = emptyList(),
    val doseLogs: List<BackupDoseLog> = emptyList()
)

@Serializable
data class BackupProfile(
    val id: Long,
    val name: String,
    val relationship: String,
    val ageGroup: String,
    val allergies: String,
    val notes: String,
    val avatarColorHex: Long,
    val isDefault: Boolean,
    val createdAtEpochMs: Long
)

@Serializable
data class BackupSchedule(
    val id: Long,
    val profileId: Long,
    val encyclopediaId: String? = null,
    val medicineName: String,
    val activeIngredientsCsv: String,
    val dosageText: String,
    val formName: String,
    val foodTimingName: String,
    val reminderTimesCsv: String,
    val daysOfWeekMask: Int,
    val startDateEpochDay: Long,
    val endDateEpochDay: Long? = null,
    val totalPills: Int,
    val remainingPills: Int,
    val pillsPerDose: Int,
    val refillThresholdDays: Int,
    val notes: String,
    val isActive: Boolean,
    val soundEnabled: Boolean,
    val createdAtEpochMs: Long
)

@Serializable
data class BackupDoseLog(
    val scheduleId: Long,
    val profileId: Long,
    val medicineName: String,
    val dosageText: String,
    val scheduledDateEpochDay: Long,
    val slotTimeHHmm: String,
    val scheduledTimeMillis: Long,
    val statusName: String,
    val actionTimeMillis: Long? = null,
    val snoozedUntilMillis: Long? = null,
    val notes: String = ""
)

object BackupSerializer {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun exportToJson(
        profiles: List<FamilyProfileEntity>,
        schedules: List<ScheduledMedicineEntity>,
        logs: List<DoseLogEntity>
    ): String {
        val payload = MedPulseBackupV1(
            profiles = profiles.map {
                BackupProfile(
                    id = it.id,
                    name = it.name,
                    relationship = it.relationship,
                    ageGroup = it.ageGroup,
                    allergies = it.allergies,
                    notes = it.notes,
                    avatarColorHex = it.avatarColorHex,
                    isDefault = it.isDefault,
                    createdAtEpochMs = it.createdAtEpochMs
                )
            },
            schedules = schedules.map {
                BackupSchedule(
                    id = it.id,
                    profileId = it.profileId,
                    encyclopediaId = it.encyclopediaId,
                    medicineName = it.medicineName,
                    activeIngredientsCsv = it.activeIngredientsCsv,
                    dosageText = it.dosageText,
                    formName = it.formName,
                    foodTimingName = it.foodTimingName,
                    reminderTimesCsv = it.reminderTimesCsv,
                    daysOfWeekMask = it.daysOfWeekMask,
                    startDateEpochDay = it.startDateEpochDay,
                    endDateEpochDay = it.endDateEpochDay,
                    totalPills = it.totalPills,
                    remainingPills = it.remainingPills,
                    pillsPerDose = it.pillsPerDose,
                    refillThresholdDays = it.refillThresholdDays,
                    notes = it.notes,
                    isActive = it.isActive,
                    soundEnabled = it.soundEnabled,
                    createdAtEpochMs = it.createdAtEpochMs
                )
            },
            doseLogs = logs.map {
                BackupDoseLog(
                    scheduleId = it.scheduleId,
                    profileId = it.profileId,
                    medicineName = it.medicineName,
                    dosageText = it.dosageText,
                    scheduledDateEpochDay = it.scheduledDateEpochDay,
                    slotTimeHHmm = it.slotTimeHHmm,
                    scheduledTimeMillis = it.scheduledTimeMillis,
                    statusName = it.statusName,
                    actionTimeMillis = it.actionTimeMillis,
                    snoozedUntilMillis = it.snoozedUntilMillis,
                    notes = it.notes
                )
            }
        )
        return json.encodeToString(payload)
    }

    fun parseFromJson(rawJson: String): MedPulseBackupV1 {
        val parsed = json.decodeFromString<MedPulseBackupV1>(rawJson)
        require(parsed.schemaVersion == 1) {
            "Unsupported backup schema version: ${parsed.schemaVersion}"
        }
        return parsed
    }
}
