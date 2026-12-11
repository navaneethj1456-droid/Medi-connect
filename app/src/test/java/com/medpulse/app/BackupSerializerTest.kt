package com.medpulse.app

import com.medpulse.app.data.backup.BackupSerializer
import com.medpulse.app.data.local.DoseLogEntity
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.data.local.ScheduledMedicineEntity
import com.medpulse.app.domain.model.DoseStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupSerializerTest {

    @Test
    fun exportAndParse_roundTripsAllEntities() {
        val profiles = listOf(
            FamilyProfileEntity(id = 1L, name = "Me", relationship = "Self", isDefault = true),
            FamilyProfileEntity(id = 2L, name = "Mom", relationship = "Mother", allergies = "Penicillin")
        )
        val schedules = listOf(
            ScheduledMedicineEntity(
                id = 10L,
                profileId = 2L,
                encyclopediaId = "metformin",
                medicineName = "Metformin",
                activeIngredientsCsv = "Metformin",
                dosageText = "500 mg",
                reminderTimesCsv = "08:00,20:00",
                totalPills = 60,
                remainingPills = 52
            )
        )
        val logs = listOf(
            DoseLogEntity(
                id = 100L,
                scheduleId = 10L,
                profileId = 2L,
                medicineName = "Metformin",
                dosageText = "500 mg",
                scheduledDateEpochDay = 20_000L,
                slotTimeHHmm = "08:00",
                scheduledTimeMillis = 1_700_000_000_000L,
                statusName = DoseStatus.TAKEN.name
            )
        )

        val json = BackupSerializer.exportToJson(profiles, schedules, logs)
        val restored = BackupSerializer.parseFromJson(json)

        assertEquals(2, restored.profiles.size)
        assertEquals("Mom", restored.profiles[1].name)
        assertEquals("Penicillin", restored.profiles[1].allergies)
        assertEquals(1, restored.schedules.size)
        assertEquals("08:00,20:00", restored.schedules[0].reminderTimesCsv)
        assertEquals(1, restored.doseLogs.size)
        assertEquals(DoseStatus.TAKEN.name, restored.doseLogs[0].statusName)
    }

    @Test
    fun parseFromJson_rejectsUnsupportedSchema() {
        val badJson = """{"schemaVersion": 99, "profiles": []}"""
        assertThrows(IllegalArgumentException::class.java) {
            BackupSerializer.parseFromJson(badJson)
        }
    }
}
