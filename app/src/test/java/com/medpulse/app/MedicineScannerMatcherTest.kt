package com.medpulse.app

import com.medpulse.app.domain.scanner.MedicineScannerMatcher
import com.medpulse.app.domain.scanner.OcrLineInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MedicineScannerMatcherTest {

    @Test
    fun matchesBrandAndDosageFromBlisterStripOcr() {
        val ocr = """
            Rx
            Dolo-650
            Paracetamol Tablets IP
            Each uncoated tablet contains:
            Acetaminophen 650 mg
        """.trimIndent()

        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.matches.isNotEmpty())
        assertEquals("paracetamol", result.matches.first().medicine.id)
        assertEquals("650 mg", result.detectedDosage)
    }

    @Test
    fun matchesNoisyOcrWithSingleCharacterTypo() {
        val ocr = "Metformn Hydrochloride 500mg Tablets"
        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.matches.any { it.medicine.id == "metformin" })
        assertEquals("500 mg", result.detectedDosage)
    }

    @Test
    fun extractsFallbackNameWhenUnknownMedicineScanned() {
        val ocr = """
            Tablets IP
            CardioPlus XR
            25 mg
        """.trimIndent()

        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.matches.isEmpty())
        assertNotNull(result.suggestedCustomName)
        assertEquals("CardioPlus XR", result.suggestedCustomName)
        assertEquals("25 mg", result.detectedDosage)
    }

    @Test
    fun prioritizesLargestFontBoxTitleWhenScanningTabletBox() {
        val lines = listOf(
            OcrLineInfo("Schedule H Prescription Drug", heightPx = 14),
            OcrLineInfo("Each film coated tablet contains", heightPx = 12),
            OcrLineInfo("Telma-AM", heightPx = 58),
            OcrLineInfo("40 mg", heightPx = 22)
        )
        val result = MedicineScannerMatcher.analyzeLines(lines)
        assertEquals("Telma-AM", result.suggestedCustomName)
        assertEquals("40 mg", result.detectedDosage)
    }

    @Test
    fun matchesNoisyFoilStripOcrWithDigitGlyphConfusions() {
        val ocr = """
            D0l0-650
            Paracetam0l Tablets IP 650 mg
        """.trimIndent()
        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.matches.isNotEmpty())
        assertEquals("paracetamol", result.matches.first().medicine.id)
        assertEquals("650 mg", result.detectedDosage)
    }

    @Test
    fun extractsBoxCompositionAndPrioritizesComboBoxMatch() {
        val ocr = """
            Pan-D Capsules
            Composition:
            Each hard gelatin capsule contains:
            Pantoprazole Sodium IP 40 mg
            Domperidone IP 30 mg
        """.trimIndent()
        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.matches.isNotEmpty())
        assertEquals("pantoprazole_domperidone", result.matches.first().medicine.id)
        assertTrue(result.extractedCompositions.any {
            it.ingredient.contains("Pantoprazole", ignoreCase = true) && it.strength == "40 mg"
        })
        assertTrue(result.extractedCompositions.any {
            it.ingredient.contains("Domperidone", ignoreCase = true) && it.strength == "30 mg"
        })
    }

    @Test
    fun parsesMultiMedicinePrescriptionWithScheduleAndFoodTiming() {
        val ocr = """
            Rx
            1. Tab. Augmentin 625  1-0-1 After food x 5 days
            2. Cap. Pan-D          1-0-0 Empty stomach x 10 days
            3. Tab. Zerodol-P      BD After food
        """.trimIndent()
        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.isLikelyPrescription)
        assertTrue(result.matches.any { it.medicine.id == "amoxicillin" })
        assertTrue(result.matches.any { it.medicine.id == "pantoprazole_domperidone" })
        assertTrue(result.matches.any { it.medicine.id == "aceclofenac_paracetamol" })

        val augmentin = result.matches.first { it.medicine.id == "amoxicillin" }
        assertEquals("625 mg", augmentin.lineDosage)
        assertEquals("1-0-1", augmentin.scheduleHint?.frequencyCode)
        assertEquals("After food", augmentin.scheduleHint?.foodTimingText)
        assertEquals("for 5 days", augmentin.scheduleHint?.durationText)

        val pand = result.matches.first { it.medicine.id == "pantoprazole_domperidone" }
        assertEquals("1-0-0", pand.scheduleHint?.frequencyCode)
        assertTrue(pand.scheduleHint?.foodTimingText?.contains("Empty stomach") == true)
    }

    @Test
    fun extractsExpiryMfgBatchManufacturerAndScheduleHFromBoxOcr() {
        val ocr = """
            SCHEDULE H PRESCRIPTION DRUG
            Dolo-650
            Paracetamol Tablets IP 650 mg
            B.No.: DL2409X  MFG: 09/2025  EXP: 08/2028
            M.R.P. Rs. 34.50
            Mfg. by: Micro Labs Ltd.
        """.trimIndent()
        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.isConfidentMatch)
        assertEquals("paracetamol", result.matches.first().medicine.id)
        assertEquals("08/2028", result.packagingDetails.expiryDate)
        assertEquals("09/2025", result.packagingDetails.mfgDate)
        assertEquals("DL2409X", result.packagingDetails.batchNumber)
        assertTrue(result.packagingDetails.manufacturer?.contains("Micro Labs") == true)
        assertTrue(result.packagingDetails.prescriptionLabelOnBox?.contains("SCHEDULE H", ignoreCase = true) == true)
        assertEquals("₹34.50", result.packagingDetails.mrp)
    }

    @Test
    fun flagsLowConfidenceFuzzyGuessForUserVerification() {
        // Blurry OCR with single-character typo (Score 76 -> Confidence 76 < 85 threshold)
        val ocr = "CardioxPlus Metformn"
        val result = MedicineScannerMatcher.analyzeText(ocr)
        assertTrue(result.matches.isNotEmpty())
        assertTrue(!result.isConfidentMatch)
        assertTrue(result.uncertainMatches.isNotEmpty())
    }
}
