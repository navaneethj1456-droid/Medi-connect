package com.medpulse.app

import com.medpulse.app.domain.model.AlertCategory
import com.medpulse.app.domain.model.SafetySeverity
import com.medpulse.app.domain.safety.InteractionSafetyEngine
import com.medpulse.app.domain.safety.ScheduledMedSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionSafetyEngineTest {

    private fun med(
        id: Long,
        name: String,
        encId: String? = null,
        ingredients: List<String>,
        times: List<String> = listOf("08:00"),
        remaining: Int = 20,
        total: Int = 30
    ) = ScheduledMedSnapshot(
        scheduleId = id,
        profileId = 1L,
        medicineName = name,
        encyclopediaId = encId,
        activeIngredients = ingredients,
        reminderTimesHHmm = times,
        totalPills = total,
        remainingPills = remaining,
        pillsPerDose = 1,
        refillThresholdDays = 5,
        isActive = true
    )

    @Test
    fun detectsDuplicateActiveIngredient() {
        val meds = listOf(
            med(1L, "Dolo 650", "paracetamol", listOf("Acetaminophen")),
            med(2L, "Cold Relief Plus", null, listOf("Acetaminophen", "Cetirizine"))
        )
        val alerts = InteractionSafetyEngine.analyzeSchedule(meds)
        assertTrue(
            alerts.any {
                it.category == AlertCategory.DUPLICATE_INGREDIENT &&
                    it.severity == SafetySeverity.HIGH
            }
        )
    }

    @Test
    fun detectsClopidogrelOmeprazoleHighInteraction() {
        val meds = listOf(
            med(1L, "Clopidogrel", "clopidogrel", listOf("Clopidogrel")),
            med(2L, "Omeprazole", "omeprazole", listOf("Omeprazole", "PPI"))
        )
        val alerts = InteractionSafetyEngine.analyzeSchedule(meds)
        assertTrue(
            alerts.any {
                it.category == AlertCategory.DRUG_INTERACTION &&
                    it.severity == SafetySeverity.HIGH &&
                    it.title.contains("Clopidogrel")
            }
        )
    }

    @Test
    fun detectsTimingConflictAndDowngradesWhenSpacedFourHours() {
        val closeTogether = listOf(
            med(1L, "Levothyroxine", "levothyroxine", listOf("Levothyroxine"), listOf("08:00")),
            med(2L, "Calcium + D3", "calcium_vitd", listOf("Calcium"), listOf("09:00"))
        )
        val closeAlerts = InteractionSafetyEngine.analyzeSchedule(closeTogether)
        val closeTiming = closeAlerts.first { it.category == AlertCategory.TIMING_CONFLICT }
        assertEquals(SafetySeverity.MODERATE, closeTiming.severity)

        val spacedApart = listOf(
            med(1L, "Levothyroxine", "levothyroxine", listOf("Levothyroxine"), listOf("07:00")),
            med(2L, "Calcium + D3", "calcium_vitd", listOf("Calcium"), listOf("13:00"))
        )
        val spacedAlerts = InteractionSafetyEngine.analyzeSchedule(spacedApart)
        val spacedTiming = spacedAlerts.first { it.category == AlertCategory.TIMING_CONFLICT }
        assertEquals(SafetySeverity.INFO, spacedTiming.severity)
        assertTrue(spacedTiming.description.contains("good spacing"))
    }

    @Test
    fun detectsProfileAllergyMatch() {
        val meds = listOf(
            med(1L, "Amoxicillin", "amoxicillin", listOf("Amoxicillin", "Penicillin"))
        )
        val alerts = InteractionSafetyEngine.analyzeSchedule(meds, profileAllergies = "Penicillin, Dust")
        assertTrue(
            alerts.any {
                it.category == AlertCategory.ALLERGY_WARNING &&
                    it.severity == SafetySeverity.HIGH
            }
        )
    }

    @Test
    fun computesRefillDaysAndLowStockAccurately() {
        val lowMed = med(1L, "Metformin", "metformin", listOf("Metformin"), times = listOf("08:00", "20:00"), remaining = 6, total = 60)
        val status = InteractionSafetyEngine.computeRefillStatus(lowMed)
        assertEquals(3, status.estimatedDaysRemaining)
        assertTrue(status.isLowStock)

        val okMed = med(2L, "Atorvastatin", "atorvastatin", listOf("Atorvastatin"), times = listOf("21:00"), remaining = 25, total = 30)
        val okStatus = InteractionSafetyEngine.computeRefillStatus(okMed)
        assertEquals(25, okStatus.estimatedDaysRemaining)
        assertFalse(okStatus.isLowStock)
    }
}
