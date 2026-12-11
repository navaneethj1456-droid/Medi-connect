package com.medpulse.app.domain.safety

import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.domain.model.AlertCategory
import com.medpulse.app.domain.model.RefillStatus
import com.medpulse.app.domain.model.SafetyAlert
import com.medpulse.app.domain.model.SafetySeverity
import kotlin.math.abs

data class ScheduledMedSnapshot(
    val scheduleId: Long,
    val profileId: Long,
    val medicineName: String,
    val encyclopediaId: String?,
    val activeIngredients: List<String>,
    val reminderTimesHHmm: List<String>,
    val totalPills: Int,
    val remainingPills: Int,
    val pillsPerDose: Int,
    val refillThresholdDays: Int,
    val isActive: Boolean
)

object InteractionSafetyEngine {

    private data class InteractionRule(
        val ingredientA: String,
        val ingredientB: String,
        val severity: SafetySeverity,
        val category: AlertCategory,
        val title: String,
        val description: String,
        val recommendation: String,
        val minSpacingMinutes: Int? = null
    )

    private val rules = listOf(
        InteractionRule(
            ingredientA = "clopidogrel",
            ingredientB = "omeprazole",
            severity = SafetySeverity.HIGH,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Clopidogrel + Omeprazole Interaction",
            description = "Omeprazole can block the liver enzyme (CYP2C19) needed to activate Clopidogrel, reducing heart/stent protection.",
            recommendation = "Ask your doctor whether switching to Pantoprazole or another stomach protector is safer."
        ),
        InteractionRule(
            ingredientA = "acetylsalicylic acid",
            ingredientB = "ibuprofen",
            severity = SafetySeverity.HIGH,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Aspirin + Ibuprofen Bleeding & Efficacy Risk",
            description = "Ibuprofen can interfere with low-dose Aspirin's heart-protective antiplatelet effect and increases stomach bleeding risk.",
            recommendation = "Consult your physician before taking Ibuprofen regularly alongside Aspirin."
        ),
        InteractionRule(
            ingredientA = "clopidogrel",
            ingredientB = "ibuprofen",
            severity = SafetySeverity.HIGH,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Increased Bleeding Risk (Clopidogrel + NSAID)",
            description = "Combining antiplatelet therapy with Ibuprofen significantly elevates gastrointestinal bleeding risk.",
            recommendation = "Avoid NSAID painkillers unless specifically approved by your doctor."
        ),
        InteractionRule(
            ingredientA = "clopidogrel",
            ingredientB = "acetylsalicylic acid",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Dual Antiplatelet Therapy Monitoring",
            description = "Aspirin + Clopidogrel is commonly prescribed intentionally after stents, but carries higher bruising and bleeding risk.",
            recommendation = "Confirm both are currently prescribed together and watch for unusual bruising or dark stools."
        ),
        InteractionRule(
            ingredientA = "losartan",
            ingredientB = "ibuprofen",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Blood Pressure & Kidney Caution (Losartan + NSAID)",
            description = "Frequent Ibuprofen use can weaken Losartan's blood-pressure-lowering effect and strain the kidneys.",
            recommendation = "Use the lowest NSAID dose briefly and stay well hydrated; discuss alternatives like Paracetamol with your doctor."
        ),
        InteractionRule(
            ingredientA = "sertraline",
            ingredientB = "ibuprofen",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.DRUG_INTERACTION,
            title = "SSRIs + NSAIDs Stomach Bleeding Caution",
            description = "Taking Sertraline with Ibuprofen modestly increases upper gastrointestinal bleeding risk.",
            recommendation = "Take with food and ask your doctor if stomach protection or an alternative pain reliever is preferred."
        ),
        InteractionRule(
            ingredientA = "sertraline",
            ingredientB = "acetylsalicylic acid",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Sertraline + Aspirin Bleeding Caution",
            description = "Combining an SSRI with Aspirin can increase bleeding tendency.",
            recommendation = "Monitor for easy bruising or stomach discomfort and inform your prescriber."
        ),
        InteractionRule(
            ingredientA = "levothyroxine",
            ingredientB = "calcium",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.TIMING_CONFLICT,
            title = "Thyroid Absorption Conflict (Levothyroxine + Calcium)",
            description = "Calcium binds to Levothyroxine in the gut and prevents proper hormone absorption.",
            recommendation = "Schedule Levothyroxine at least 4 hours apart from Calcium (e.g., thyroid early morning, calcium after lunch/dinner).",
            minSpacingMinutes = 240
        ),
        InteractionRule(
            ingredientA = "ciprofloxacin",
            ingredientB = "calcium",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.TIMING_CONFLICT,
            title = "Antibiotic Absorption Block (Ciprofloxacin + Calcium)",
            description = "Calcium binds to Ciprofloxacin in the stomach and reduces antibiotic effectiveness.",
            recommendation = "Separate Ciprofloxacin and Calcium/dairy by at least 2 hours.",
            minSpacingMinutes = 120
        ),
        InteractionRule(
            ingredientA = "ciprofloxacin",
            ingredientB = "elemental iron",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.TIMING_CONFLICT,
            title = "Antibiotic Absorption Block (Ciprofloxacin + Iron)",
            description = "Iron significantly lowers Ciprofloxacin absorption.",
            recommendation = "Space Ciprofloxacin and Iron supplements by at least 2 hours.",
            minSpacingMinutes = 120
        ),
        InteractionRule(
            ingredientA = "doxycycline",
            ingredientB = "calcium",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.TIMING_CONFLICT,
            title = "Doxycycline + Calcium Spacing Needed",
            description = "Calcium and dairy products can reduce Doxycycline absorption.",
            recommendation = "Space Doxycycline and Calcium by at least 2–3 hours.",
            minSpacingMinutes = 120
        ),
        InteractionRule(
            ingredientA = "telmisartan",
            ingredientB = "nsaid",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Blood Pressure & Kidney Caution (Telmisartan + NSAID)",
            description = "NSAID painkillers like Ibuprofen or Diclofenac can reduce Telmisartan's BP control and strain kidneys.",
            recommendation = "Avoid frequent NSAID use; ask your doctor if Paracetamol is safer.",
        ),
        InteractionRule(
            ingredientA = "levothyroxine",
            ingredientB = "elemental iron",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.TIMING_CONFLICT,
            title = "Thyroid Absorption Conflict (Levothyroxine + Iron)",
            description = "Iron strongly reduces Levothyroxine absorption if taken too close together.",
            recommendation = "Separate Levothyroxine and Iron doses by at least 4 hours.",
            minSpacingMinutes = 240
        ),
        InteractionRule(
            ingredientA = "levothyroxine",
            ingredientB = "ppi",
            severity = SafetySeverity.INFO,
            category = AlertCategory.TIMING_CONFLICT,
            title = "Thyroid + Acid Reducer Spacing",
            description = "Proton pump inhibitors lower stomach acid, which can slightly reduce Levothyroxine absorption.",
            recommendation = "Take Levothyroxine first with water; ask your doctor if thyroid lab monitoring is needed."
        ),
        InteractionRule(
            ingredientA = "elemental iron",
            ingredientB = "calcium",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.TIMING_CONFLICT,
            title = "Mineral Competition (Iron + Calcium)",
            description = "Calcium competes with Iron for absorption in the digestive tract.",
            recommendation = "Space Iron and Calcium supplements by at least 2 hours.",
            minSpacingMinutes = 120
        ),
        InteractionRule(
            ingredientA = "atorvastatin",
            ingredientB = "azithromycin",
            severity = SafetySeverity.INFO,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Statin + Macrolide Muscle Monitoring",
            description = "Combining Atorvastatin with macrolide antibiotics may slightly elevate statin exposure.",
            recommendation = "Report any unexplained muscle pain, tenderness, or weakness promptly."
        ),
        InteractionRule(
            ingredientA = "salbutamol",
            ingredientB = "metoprolol",
            severity = SafetySeverity.MODERATE,
            category = AlertCategory.DRUG_INTERACTION,
            title = "Rescue Inhaler + Beta-Blocker Note",
            description = "Beta-blockers can partially oppose bronchodilator inhalers; cardioselective Metoprolol is usually safer than non-selective blockers, but monitor breathing.",
            recommendation = "Let your doctor know you use both an asthma inhaler and a beta-blocker."
        )
    )

    fun analyzeSchedule(
        medicines: List<ScheduledMedSnapshot>,
        profileAllergies: String = ""
    ): List<SafetyAlert> {
        val activeMeds = medicines.filter { it.isActive }
        if (activeMeds.isEmpty()) return emptyList()

        val alerts = mutableListOf<SafetyAlert>()

        // 1. Check profile allergies against medicine names & active ingredients
        val allergyTokens = profileAllergies
            .split(",", ";", "\n")
            .map { it.trim().lowercase() }
            .filter { it.length >= 3 }

        for (med in activeMeds) {
            val resolvedIngredients = resolveIngredients(med)
            val haystack = (listOf(med.medicineName) + resolvedIngredients).map { it.lowercase() }
            for (allergy in allergyTokens) {
                if (haystack.any { it.contains(allergy) || allergy.contains(it) }) {
                    alerts.add(
                        SafetyAlert(
                            id = "allergy_${med.scheduleId}_$allergy",
                            severity = SafetySeverity.HIGH,
                            category = AlertCategory.ALLERGY_WARNING,
                            title = "Allergy Match: ${med.medicineName}",
                            description = "This profile lists '$allergy' as an allergy, which matches ${med.medicineName} (${resolvedIngredients.joinToString(", ")}).",
                            affectedMedicines = listOf(med.medicineName),
                            recommendation = "Do not take until verified with a doctor or pharmacist."
                        )
                    )
                }
            }
        }

        // 2. Check duplicate active ingredients across different scheduled medicines
        val ingredientToMeds = mutableMapOf<String, MutableList<ScheduledMedSnapshot>>()
        for (med in activeMeds) {
            val ingredients = resolveIngredients(med)
            for (ing in ingredients) {
                val norm = ing.trim().lowercase()
                if (norm.isNotEmpty()) {
                    ingredientToMeds.getOrPut(norm) { mutableListOf() }.add(med)
                }
            }
        }

        for ((ingredientNorm, medsWithIngredient) in ingredientToMeds) {
            val distinctScheduleIds = medsWithIngredient.map { it.scheduleId }.distinct()
            if (distinctScheduleIds.size > 1) {
                val medNames = medsWithIngredient.map { it.medicineName }.distinct()
                val label = ingredientNorm.replaceFirstChar { it.uppercase() }
                alerts.add(
                    SafetyAlert(
                        id = "dup_$ingredientNorm",
                        severity = SafetySeverity.HIGH,
                        category = AlertCategory.DUPLICATE_INGREDIENT,
                        title = "Duplicate Active Ingredient: $label",
                        description = "${medNames.joinToString(" & ")} both contain $label. Taking overlapping ingredients can raise toxicity or side-effect risk.",
                        affectedMedicines = medNames,
                        recommendation = "Verify with your doctor or pharmacist that both are intended simultaneously."
                    )
                )
            }
        }

        // 3. Pairwise drug-drug & timing checks
        for (i in activeMeds.indices) {
            for (j in i + 1 until activeMeds.size) {
                val medA = activeMeds[i]
                val medB = activeMeds[j]
                val ingA = resolveIngredients(medA).map { it.lowercase() }
                val ingB = resolveIngredients(medB).map { it.lowercase() }

                for (rule in rules) {
                    val forwardMatch = ingA.any { it.contains(rule.ingredientA) } &&
                        ingB.any { it.contains(rule.ingredientB) }
                    val reverseMatch = ingA.any { it.contains(rule.ingredientB) } &&
                        ingB.any { it.contains(rule.ingredientA) }

                    if (forwardMatch || reverseMatch) {
                        val adjustedSeverity = if (rule.minSpacingMinutes != null) {
                            val minGap = minimumMinutesApart(medA.reminderTimesHHmm, medB.reminderTimesHHmm)
                            if (minGap != null && minGap >= rule.minSpacingMinutes) {
                                SafetySeverity.INFO
                            } else {
                                rule.severity
                            }
                        } else {
                            rule.severity
                        }

                        val spacingNote = if (rule.minSpacingMinutes != null) {
                            val minGap = minimumMinutesApart(medA.reminderTimesHHmm, medB.reminderTimesHHmm)
                            if (minGap != null && minGap >= rule.minSpacingMinutes) {
                                " Currently spaced ${minGap / 60}h ${minGap % 60}m apart — good spacing!"
                            } else if (minGap != null) {
                                " Currently only ${minGap / 60}h ${minGap % 60}m apart!"
                            } else {
                                ""
                            }
                        } else {
                            ""
                        }

                        alerts.add(
                            SafetyAlert(
                                id = "rule_${rule.ingredientA}_${rule.ingredientB}_${medA.scheduleId}_${medB.scheduleId}",
                                severity = adjustedSeverity,
                                category = rule.category,
                                title = rule.title,
                                description = rule.description + spacingNote,
                                affectedMedicines = listOf(medA.medicineName, medB.medicineName),
                                recommendation = rule.recommendation
                            )
                        )
                    }
                }
            }
        }

        // 4. Food & alcohol caution tips for single medicines
        for (med in activeMeds) {
            val info = MedicineEncyclopedia.findById(med.encyclopediaId)
                ?: MedicineEncyclopedia.findByNameOrIngredient(med.medicineName)
            if (info != null) {
                val alcoholCaution = info.avoidWith.any { it.contains("Alcohol", ignoreCase = true) }
                if (alcoholCaution) {
                    alerts.add(
                        SafetyAlert(
                            id = "alcohol_${med.scheduleId}",
                            severity = SafetySeverity.INFO,
                            category = AlertCategory.FOOD_ALCOHOL_CAUTION,
                            title = "Avoid Alcohol with ${med.medicineName}",
                            description = "${med.medicineName} lists alcohol in its caution list (${info.avoidWith.joinToString(", ")}).",
                            affectedMedicines = listOf(med.medicineName),
                            recommendation = "Avoid alcohol while taking this medication to prevent liver, stomach, or blood-sugar complications."
                        )
                    )
                }
            }
        }

        return alerts
            .distinctBy { it.title + it.affectedMedicines.sorted().joinToString(",") }
            .sortedByDescending { it.severity.rank }
    }

    fun checkTwoEncyclopediaMedicines(medAId: String, medBId: String): List<SafetyAlert> {
        val medA = MedicineEncyclopedia.findById(medAId) ?: return emptyList()
        val medB = MedicineEncyclopedia.findById(medBId) ?: return emptyList()
        if (medA.id == medB.id) {
            return listOf(
                SafetyAlert(
                    id = "same_${medA.id}",
                    severity = SafetySeverity.HIGH,
                    category = AlertCategory.DUPLICATE_INGREDIENT,
                    title = "Same Medicine Selected",
                    description = "Both selections refer to ${medA.genericName}. Taking duplicate doses can cause overdose.",
                    affectedMedicines = listOf(medA.genericName),
                    recommendation = "Select two different medicines to compare."
                )
            )
        }
        val snapshots = listOf(
            ScheduledMedSnapshot(
                scheduleId = 1L,
                profileId = 1L,
                medicineName = medA.genericName,
                encyclopediaId = medA.id,
                activeIngredients = medA.activeIngredients,
                reminderTimesHHmm = listOf("08:00"),
                totalPills = 30,
                remainingPills = 30,
                pillsPerDose = 1,
                refillThresholdDays = 5,
                isActive = true
            ),
            ScheduledMedSnapshot(
                scheduleId = 2L,
                profileId = 1L,
                medicineName = medB.genericName,
                encyclopediaId = medB.id,
                activeIngredients = medB.activeIngredients,
                reminderTimesHHmm = listOf("08:00"),
                totalPills = 30,
                remainingPills = 30,
                pillsPerDose = 1,
                refillThresholdDays = 5,
                isActive = true
            )
        )
        return analyzeSchedule(snapshots)
    }

    fun computeRefillStatus(med: ScheduledMedSnapshot): RefillStatus {
        val dosesPerDay = med.reminderTimesHHmm.size.coerceAtLeast(1)
        val dailyConsumption = (dosesPerDay * med.pillsPerDose).coerceAtLeast(1)
        val daysRemaining = med.remainingPills / dailyConsumption
        return RefillStatus(
            scheduleId = med.scheduleId,
            profileId = med.profileId,
            medicineName = med.medicineName,
            remainingPills = med.remainingPills,
            totalPills = med.totalPills,
            pillsPerDose = med.pillsPerDose,
            dosesPerDay = dosesPerDay,
            estimatedDaysRemaining = daysRemaining,
            isLowStock = daysRemaining <= med.refillThresholdDays || med.remainingPills <= med.pillsPerDose * 2
        )
    }

    private fun resolveIngredients(med: ScheduledMedSnapshot): List<String> {
        if (med.activeIngredients.isNotEmpty()) return med.activeIngredients
        val info = MedicineEncyclopedia.findById(med.encyclopediaId)
            ?: MedicineEncyclopedia.findByNameOrIngredient(med.medicineName)
        return info?.activeIngredients ?: listOf(med.medicineName)
    }

    internal fun minimumMinutesApart(timesA: List<String>, timesB: List<String>): Int? {
        val minsA = timesA.mapNotNull(::parseMinutesOfDay)
        val minsB = timesB.mapNotNull(::parseMinutesOfDay)
        if (minsA.isEmpty() || minsB.isEmpty()) return null

        var best = Int.MAX_VALUE
        for (a in minsA) {
            for (b in minsB) {
                val diff = abs(a - b)
                val circularDiff = minOf(diff, 1440 - diff)
                if (circularDiff < best) best = circularDiff
            }
        }
        return if (best == Int.MAX_VALUE) null else best
    }

    private fun parseMinutesOfDay(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }
}
