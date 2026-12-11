package com.medpulse.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.medpulse.app.domain.model.DoseStatus
import com.medpulse.app.domain.model.FoodTimingRule
import com.medpulse.app.domain.model.MedicineForm
import java.time.DayOfWeek
import java.time.LocalDate

@Entity(
    tableName = "user_accounts",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fullName: String,
    val email: String,
    val phone: String,
    val passwordHash: String,
    val salt: String,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "family_profiles")
data class FamilyProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val relationship: String,
    val ageGroup: String = "Adult",
    val allergies: String = "",
    val notes: String = "",
    val avatarColorHex: Long = 0xFF0D7377,
    val isDefault: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "scheduled_medicines",
    foreignKeys = [
        ForeignKey(
            entity = FamilyProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("profileId")]
)
data class ScheduledMedicineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val encyclopediaId: String? = null,
    val medicineName: String,
    val activeIngredientsCsv: String = "",
    val dosageText: String,
    val formName: String = MedicineForm.TABLET.name,
    val foodTimingName: String = FoodTimingRule.ANYTIME.name,
    val reminderTimesCsv: String = "08:00",
    val daysOfWeekMask: Int = ALL_DAYS_MASK,
    val startDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val endDateEpochDay: Long? = null,
    val totalPills: Int = 30,
    val remainingPills: Int = 30,
    val pillsPerDose: Int = 1,
    val refillThresholdDays: Int = 5,
    val notes: String = "",
    val isActive: Boolean = true,
    val soundEnabled: Boolean = true,
    val createdAtEpochMs: Long = System.currentTimeMillis()
) {
    val form: MedicineForm
        get() = runCatching { MedicineForm.valueOf(formName) }.getOrDefault(MedicineForm.TABLET)

    val foodTiming: FoodTimingRule
        get() = runCatching { FoodTimingRule.valueOf(foodTimingName) }.getOrDefault(FoodTimingRule.ANYTIME)

    val reminderTimes: List<String>
        get() = reminderTimesCsv.split(",")
            .map { it.trim() }
            .filter { it.matches(Regex("^\\d{2}:\\d{2}$")) }
            .distinct()
            .sorted()

    val activeIngredients: List<String>
        get() = activeIngredientsCsv.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    fun isScheduledForDate(date: LocalDate): Boolean {
        if (!isActive) return false
        val epochDay = date.toEpochDay()
        if (epochDay < startDateEpochDay) return false
        if (endDateEpochDay != null && epochDay > endDateEpochDay) return false
        val dayBit = 1 shl (date.dayOfWeek.value - 1)
        return (daysOfWeekMask and dayBit) != 0
    }

    companion object {
        const val ALL_DAYS_MASK = 0b1111111 // 127

        fun maskForDays(days: Set<DayOfWeek>): Int {
            var mask = 0
            for (d in days) {
                mask = mask or (1 shl (d.value - 1))
            }
            return if (mask == 0) ALL_DAYS_MASK else mask
        }

        fun daysFromMask(mask: Int): Set<DayOfWeek> =
            DayOfWeek.entries.filter { (mask and (1 shl (it.value - 1))) != 0 }.toSet()
    }
}

@Entity(
    tableName = "dose_logs",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledMedicineEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("scheduleId"),
        Index("profileId"),
        Index("scheduledDateEpochDay"),
        Index(value = ["scheduleId", "scheduledDateEpochDay", "slotTimeHHmm"], unique = true)
    ]
)
data class DoseLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: Long,
    val profileId: Long,
    val medicineName: String,
    val dosageText: String,
    val scheduledDateEpochDay: Long,
    val slotTimeHHmm: String,
    val scheduledTimeMillis: Long,
    val statusName: String = DoseStatus.PENDING.name,
    val actionTimeMillis: Long? = null,
    val snoozedUntilMillis: Long? = null,
    val notes: String = ""
) {
    val status: DoseStatus
        get() = runCatching { DoseStatus.valueOf(statusName) }.getOrDefault(DoseStatus.PENDING)
}
