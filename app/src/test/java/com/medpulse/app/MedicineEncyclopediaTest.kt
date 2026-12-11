package com.medpulse.app

import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.domain.model.MedicineCategory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicineEncyclopediaTest {

    @Test
    fun encyclopedia_entriesAreComplete() {
        assertTrue(MedicineEncyclopedia.allMedicines.size >= 40)
        for (med in MedicineEncyclopedia.allMedicines) {
            assertTrue("Missing conditions for ${med.id}", med.conditionsTreated.isNotEmpty())
            assertTrue("Missing active ingredients for ${med.id}", med.activeIngredients.isNotEmpty())
            assertTrue("Missing dosage for ${med.id}", med.typicalDosage.isNotBlank())
            assertTrue("Missing precautions for ${med.id}", med.precautions.isNotEmpty())
            assertTrue("Missing missedDoseGuidance for ${med.id}", med.missedDoseGuidance.isNotBlank())
        }
        assertTrue(MedicineEncyclopedia.search("", MedicineCategory.SKIN_AND_TOPICAL).isNotEmpty())
        assertTrue(MedicineEncyclopedia.search("", MedicineCategory.EYE_EAR_CARE).isNotEmpty())
        assertTrue(MedicineEncyclopedia.search("", MedicineCategory.FIRST_AID_AND_ORS).isNotEmpty())
    }

    @Test
    fun search_matchesConditionBrandAndIngredient() {
        val diabetesMeds = MedicineEncyclopedia.search("diabetes")
        assertTrue(diabetesMeds.any { it.id == "metformin" })
        assertTrue(diabetesMeds.any { it.id == "glimepiride" })

        val brandMatch = MedicineEncyclopedia.search("Lipitor")
        assertTrue(brandMatch.any { it.id == "atorvastatin" })

        val acidReflux = MedicineEncyclopedia.search("GERD")
        assertTrue(acidReflux.any { it.id == "omeprazole" })
        assertTrue(acidReflux.any { it.id == "pantoprazole" })
    }

    @Test
    fun search_respectsCategoryFilter() {
        val antibiotics = MedicineEncyclopedia.search("", MedicineCategory.ANTIBIOTIC)
        assertFalse(antibiotics.isEmpty())
        assertTrue(antibiotics.all { it.category == MedicineCategory.ANTIBIOTIC })
    }

    @Test
    fun allEntriesProvideWhoShouldAvoidAndPrescriptionClassification() {
        for (med in MedicineEncyclopedia.allMedicines) {
            assertTrue("Missing whoShouldAvoid for ${med.id}", med.whoShouldAvoidList().isNotEmpty())
            assertTrue("Blank prescription label for ${med.id}", med.prescriptionRequirementLabel().isNotBlank())
        }
        assertTrue(MedicineEncyclopedia.findById("amoxicillin")!!.requiresDoctorPrescription())
        assertTrue(MedicineEncyclopedia.findById("atorvastatin")!!.requiresDoctorPrescription())
        assertFalse(MedicineEncyclopedia.findById("paracetamol")!!.requiresDoctorPrescription())
        assertFalse(MedicineEncyclopedia.findById("ors_zinc")!!.requiresDoctorPrescription())
    }
}
