package com.medpulse.app.domain.model

enum class MedicineCategory(val displayName: String) {
    PAIN_AND_FEVER("Pain & Fever"),
    ANTIBIOTIC("Antibiotics"),
    HEART_AND_BP("Heart & BP"),
    DIABETES("Diabetes"),
    STOMACH_AND_GUT("Stomach & Gut"),
    ALLERGY_AND_RESPIRATORY("Allergy & Breathing"),
    CHOLESTEROL("Cholesterol"),
    THYROID("Thyroid & Hormones"),
    VITAMINS_AND_MINERALS("Vitamins & Minerals"),
    MENTAL_HEALTH("Mental Health"),
    SKIN_AND_TOPICAL("Skin & Topical"),
    EYE_EAR_CARE("Eye & Ear Care"),
    FIRST_AID_AND_ORS("First Aid & ORS")
}

enum class FoodTimingRule(
    val shortLabel: String,
    val detailedInstruction: String
) {
    EMPTY_STOMACH(
        shortLabel = "Empty Stomach",
        detailedInstruction = "Take 30–60 minutes before breakfast with a full glass of plain water."
    ),
    BEFORE_FOOD(
        shortLabel = "Before Food",
        detailedInstruction = "Take 20–30 minutes before a meal."
    ),
    WITH_FOOD(
        shortLabel = "With Food",
        detailedInstruction = "Take during or right with a meal to aid absorption or reduce irritation."
    ),
    AFTER_FOOD(
        shortLabel = "After Food",
        detailedInstruction = "Take right after a meal or light snack to protect your stomach."
    ),
    ANYTIME(
        shortLabel = "With or Without Food",
        detailedInstruction = "Can be taken at any consistent time, with or without meals."
    )
}

enum class MedicineForm(val displayName: String, val unitLabel: String) {
    TABLET("Tablet", "tablets"),
    CAPSULE("Capsule", "capsules"),
    SYRUP("Syrup / Liquid", "mL"),
    INHALER("Inhaler", "puffs"),
    DROPS("Drops", "drops"),
    INJECTION("Injection", "doses")
}

enum class DoseStatus(val displayName: String) {
    PENDING("Upcoming"),
    TAKEN("Taken"),
    SKIPPED("Skipped"),
    SNOOZED("Snoozed")
}

enum class SafetySeverity(val label: String, val rank: Int) {
    HIGH("High Risk", 3),
    MODERATE("Caution", 2),
    INFO("Timing Tip", 1)
}

enum class AlertCategory(val label: String) {
    DUPLICATE_INGREDIENT("Duplicate Ingredient"),
    DRUG_INTERACTION("Drug Interaction"),
    TIMING_CONFLICT("Timing & Absorption"),
    ALLERGY_WARNING("Profile Allergy Alert"),
    FOOD_ALCOHOL_CAUTION("Food & Lifestyle")
}

data class MedicineInfo(
    val id: String,
    val genericName: String,
    val brandExamples: List<String>,
    val activeIngredients: List<String>,
    val category: MedicineCategory,
    val drugClass: String,
    val summary: String,
    val conditionsTreated: List<String>,
    val typicalDosage: String,
    val howAndWhenToTake: String,
    val foodTiming: FoodTimingRule,
    val precautions: List<String>,
    val commonSideEffects: List<String>,
    val seriousWarnings: List<String>,
    val avoidWith: List<String>,
    val missedDoseGuidance: String,
    val storageInstructions: String,
    val defaultForm: MedicineForm = MedicineForm.TABLET,
    val prescriptionRequired: Boolean? = null,
    val explicitWhoShouldAvoid: List<String> = emptyList()
) {
    fun requiresDoctorPrescription(): Boolean {
        prescriptionRequired?.let { return it }
        if (id in otcWhitelistIds) return false
        if (id in rxRequiredIds) return true
        return when (category) {
            MedicineCategory.ANTIBIOTIC,
            MedicineCategory.HEART_AND_BP,
            MedicineCategory.DIABETES,
            MedicineCategory.CHOLESTEROL,
            MedicineCategory.THYROID,
            MedicineCategory.MENTAL_HEALTH -> true
            MedicineCategory.VITAMINS_AND_MINERALS,
            MedicineCategory.EYE_EAR_CARE,
            MedicineCategory.FIRST_AID_AND_ORS -> false
            MedicineCategory.PAIN_AND_FEVER,
            MedicineCategory.STOMACH_AND_GUT,
            MedicineCategory.ALLERGY_AND_RESPIRATORY,
            MedicineCategory.SKIN_AND_TOPICAL -> true
        }
    }

    fun prescriptionRequirementLabel(): String =
        if (requiresDoctorPrescription()) {
            "Yes — Doctor's Prescription Required (Rx)"
        } else {
            "No (Usually Over-the-Counter / Pharmacist Advice)"
        }

    fun whoShouldAvoidList(): List<String> {
        val items = linkedSetOf<String>()
        items.addAll(explicitWhoShouldAvoid)
        val primaryIng = activeIngredients.firstOrNull() ?: genericName
        items.add("People allergic or hypersensitive to $primaryIng or $drugClass medicines.")

        val avoidKeywords = listOf(
            "pregnan", "lactat", "breastfeed", "child", "reye", "liver", "hepatic",
            "kidney", "renal", "ulcer", "bleeding", "asthma", "heart", "qt",
            "glaucoma", "allergy", "allergic", "penicillin", "alcohol"
        )
        (precautions + seriousWarnings).forEach { note ->
            val lower = note.lowercase()
            if (avoidKeywords.any { lower.contains(it) }) {
                items.add(note)
            }
        }
        if (avoidWith.any { it.contains("Pregnancy", ignoreCase = true) }) {
            items.add("Pregnant women unless specifically prescribed by an obstetrician.")
        }
        return items.toList()
    }

    companion object {
        private val otcWhitelistIds = setOf(
            "paracetamol", "cetirizine", "loratadine", "famotidine",
            "ors_zinc", "loperamide", "lactulose", "cough_syrup_combo",
            "antacid_gel", "cmc_eye_drops", "clotrimazole_cream",
            "melatonin", "cold_flu_combo", "vitamin_d3", "vitamin_b12",
            "ferrous_sulfate", "calcium_vitd", "vitamin_c", "b_complex",
            "folic_acid", "multivitamin_zinc"
        )

        private val rxRequiredIds = setOf(
            "aspirin_low", "ibuprofen", "diclofenac", "naproxen",
            "aceclofenac_paracetamol", "mefenamic_dicyclomine",
            "omeprazole", "pantoprazole", "pantoprazole_domperidone", "domperidone",
            "ondansetron", "montelukast", "montelukast_levocetirizine",
            "salbutamol", "budesonide_formoterol", "ambroxol_levosalbutamol_syrup",
            "prednisolone", "fluconazole", "albendazole", "mupirocin_ointment"
        )
    }
}

data class SafetyAlert(
    val id: String,
    val severity: SafetySeverity,
    val category: AlertCategory,
    val title: String,
    val description: String,
    val affectedMedicines: List<String>,
    val recommendation: String
)

data class RefillStatus(
    val scheduleId: Long,
    val profileId: Long,
    val medicineName: String,
    val remainingPills: Int,
    val totalPills: Int,
    val pillsPerDose: Int,
    val dosesPerDay: Int,
    val estimatedDaysRemaining: Int,
    val isLowStock: Boolean
)

data class AdherenceSummary(
    val totalScheduled: Int,
    val takenCount: Int,
    val skippedCount: Int,
    val pendingCount: Int,
    val adherencePercent: Int,
    val currentStreakDays: Int
)
