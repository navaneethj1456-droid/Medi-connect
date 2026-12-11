package com.medpulse.app

import com.medpulse.app.domain.i18n.AppLanguage
import com.medpulse.app.domain.i18n.stringsFor
import com.medpulse.app.domain.model.DoseStatus
import com.medpulse.app.domain.model.FoodTimingRule
import com.medpulse.app.domain.model.MedicineCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStringsTest {

    @Test
    fun allFiveLanguages_provideCompleteNonBlankStringsAndFormatCleanly() {
        assertEquals(5, AppLanguage.entries.size)
        for (lang in AppLanguage.entries) {
            val s = stringsFor(lang)
            assertTrue(s.appTitle.isNotBlank())
            assertTrue(s.tabToday.isNotBlank())
            assertTrue(s.tabMedicines.isNotBlank())
            assertTrue(s.tabSafety.isNotBlank())
            assertTrue(s.tabFamily.isNotBlank())

            val formatted = String.format(s.dosesTakenRemaining, 2, 5, 3)
            assertTrue(formatted.contains("2"))
            assertTrue(formatted.contains("5"))
            assertTrue(formatted.contains("3"))

            FoodTimingRule.entries.forEach { rule ->
                assertTrue(s.foodShortLabel(rule).isNotBlank())
                assertTrue(s.foodDetailedInstruction(rule).isNotBlank())
            }
            DoseStatus.entries.forEach { status ->
                assertTrue(s.doseStatusLabel(status).isNotBlank())
            }
            MedicineCategory.entries.forEach { cat ->
                assertTrue(s.categoryLabel(cat).isNotBlank())
            }
        }
    }

    @Test
    fun fromCode_resolvesAllSupportedCodesWithEnglishFallback() {
        assertEquals(AppLanguage.KANNADA, AppLanguage.fromCode("kn"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromCode("hi"))
        assertEquals(AppLanguage.TAMIL, AppLanguage.fromCode("ta"))
        assertEquals(AppLanguage.TELUGU, AppLanguage.fromCode("te"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("unknown"))
    }
}
