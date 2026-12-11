package com.medpulse.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.medpulse.app.data.auth.AuthRepository
import com.medpulse.app.data.auth.AuthSession
import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.data.feedback.FeedbackPreferences
import com.medpulse.app.data.feedback.UserFeedbackEntry
import com.medpulse.app.data.local.DoseLogEntity
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.data.local.MedPulseDatabase
import com.medpulse.app.data.local.ScheduledMedicineEntity
import com.medpulse.app.data.repository.DailyDoseItem
import com.medpulse.app.data.repository.MedPulseRepository
import com.medpulse.app.domain.i18n.AppLanguage
import com.medpulse.app.domain.i18n.LanguagePreferences
import com.medpulse.app.domain.model.AdherenceSummary
import com.medpulse.app.domain.model.DoseStatus
import com.medpulse.app.domain.model.FoodTimingRule
import com.medpulse.app.domain.model.MedicineCategory
import com.medpulse.app.domain.model.MedicineForm
import com.medpulse.app.domain.model.MedicineInfo
import com.medpulse.app.domain.model.RefillStatus
import com.medpulse.app.domain.model.SafetyAlert
import com.medpulse.app.domain.safety.InteractionSafetyEngine
import com.medpulse.app.domain.safety.ScheduledMedSnapshot
import com.medpulse.app.notifications.NotificationHelper
import com.medpulse.app.notifications.ReminderScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class MedPulseViewModel(application: Application) : AndroidViewModel(application) {

    private val db = MedPulseDatabase.getInstance(application)
    private val repository = MedPulseRepository(db)
    private val authRepository = AuthRepository(application)

    val authSession: StateFlow<AuthSession> = authRepository.session

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _lastFeedback = MutableStateFlow(FeedbackPreferences.getLastFeedback(application))
    val lastFeedback: StateFlow<UserFeedbackEntry?> = _lastFeedback.asStateFlow()

    private val _selectedProfileId = MutableStateFlow<Long?>(null)
    val selectedProfileId: StateFlow<Long?> = _selectedProfileId.asStateFlow()

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<MedicineCategory?>(null)
    val selectedCategory: StateFlow<MedicineCategory?> = _selectedCategory.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(LanguagePreferences.getLanguage(application))
    val selectedLanguage: StateFlow<AppLanguage> = _selectedLanguage.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessages = _toastMessages.asSharedFlow()

    val profiles: StateFlow<List<FamilyProfileEntity>> = repository.profilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allSchedules: StateFlow<List<ScheduledMedicineEntity>> = repository.schedulesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentLogs: StateFlow<List<DoseLogEntity>> = repository.recentLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val dailyDoses: StateFlow<List<DailyDoseItem>> = combine(
        _selectedDate,
        _selectedProfileId
    ) { date, profileId -> date to profileId }
        .flatMapLatest { (date, profileId) ->
            repository.observeDailyDoses(date, profileId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val adherenceSummary: StateFlow<AdherenceSummary> = _selectedProfileId
        .flatMapLatest { profileId ->
            repository.observeAdherenceSummary(profileId, lookbackDays = 7)
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            AdherenceSummary(0, 0, 0, 0, 100, 0)
        )

    val filteredEncyclopedia: StateFlow<List<MedicineInfo>> = combine(
        _searchQuery,
        _selectedCategory
    ) { query, category ->
        MedicineEncyclopedia.search(query, category)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MedicineEncyclopedia.allMedicines)

    val safetyAlerts: StateFlow<List<SafetyAlert>> = combine(
        profiles,
        allSchedules,
        _selectedProfileId
    ) { profileList, schedules, selectedId ->
        val profilesToCheck = if (selectedId == null) {
            profileList
        } else {
            profileList.filter { it.id == selectedId }
        }
        val combinedAlerts = mutableListOf<SafetyAlert>()
        for (profile in profilesToCheck) {
            val snapshots = schedules
                .filter { it.profileId == profile.id && it.isActive }
                .map { it.toSnapshot() }
            val profileAlerts = InteractionSafetyEngine.analyzeSchedule(snapshots, profile.allergies)
            val prefix = if (selectedId == null && profileList.size > 1) "[${profile.name}] " else ""
            combinedAlerts += profileAlerts.map { alert ->
                alert.copy(title = prefix + alert.title)
            }
        }
        combinedAlerts.sortedByDescending { it.severity.rank }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val refillStatuses: StateFlow<List<RefillStatus>> = combine(
        allSchedules,
        _selectedProfileId
    ) { schedules, selectedId ->
        schedules
            .filter { it.isActive && (selectedId == null || it.profileId == selectedId) }
            .map { InteractionSafetyEngine.computeRefillStatus(it.toSnapshot()) }
            .sortedWith(compareBy<RefillStatus> { !it.isLowStock }.thenBy { it.estimatedDaysRemaining })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            authRepository.restoreSession()
            repository.ensureDefaultProfile()
            ReminderScheduler.rescheduleAll(getApplication())
        }
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun login(emailOrPhone: String, password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            authRepository.login(emailOrPhone, password)
                .onFailure { _authError.value = it.message ?: "Login failed" }
            _authBusy.value = false
        }
    }

    fun register(fullName: String, email: String, phone: String, password: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            authRepository.register(fullName, email, phone, password)
                .onFailure { _authError.value = it.message ?: "Registration failed" }
            _authBusy.value = false
        }
    }

    fun resetPassword(emailOrPhone: String, newPassword: String) {
        viewModelScope.launch {
            authRepository.resetPassword(emailOrPhone, newPassword)
                .onSuccess { _toastMessages.tryEmit("Password updated. You can sign in now.") }
                .onFailure { _authError.value = it.message ?: "Password reset failed" }
        }
    }

    fun submitFeedback(rating: Int, topic: String, comment: String) {
        val saved = FeedbackPreferences.saveFeedback(getApplication(), rating, topic, comment)
        _lastFeedback.value = saved
        val currentSession = authSession.value
        val userName = if (currentSession is AuthSession.Authenticated) currentSession.user.fullName else ""
        val userEmail = if (currentSession is AuthSession.Authenticated) currentSession.user.email else ""
        viewModelScope.launch {
            FeedbackPreferences.syncFeedbackToFirestore(saved, userName, userEmail)
                .onSuccess {
                    _toastMessages.tryEmit("Thank you! Rating ($rating/5) sent to MediConnect.")
                }
                .onFailure {
                    _toastMessages.tryEmit("Rating ($rating/5) saved locally.")
                }
        }
    }

    fun logout() {
        _authError.value = null
        authRepository.logout()
    }

    fun selectProfile(profileId: Long?) {
        _selectedProfileId.value = profileId
    }

    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setCategory(category: MedicineCategory?) {
        _selectedCategory.value = category
    }

    fun setLanguage(language: AppLanguage) {
        LanguagePreferences.setLanguage(getApplication(), language)
        _selectedLanguage.value = language
    }

    fun markDoseTaken(item: DailyDoseItem) {
        viewModelScope.launch {
            repository.markDoseStatus(
                scheduleId = item.schedule.id,
                date = item.date,
                slotTimeHHmm = item.slotTimeHHmm,
                newStatus = DoseStatus.TAKEN
            )
            _toastMessages.tryEmit("Marked ${item.schedule.medicineName} as taken")
        }
    }

    fun markDoseSkipped(item: DailyDoseItem) {
        viewModelScope.launch {
            repository.markDoseStatus(
                scheduleId = item.schedule.id,
                date = item.date,
                slotTimeHHmm = item.slotTimeHHmm,
                newStatus = DoseStatus.SKIPPED
            )
            _toastMessages.tryEmit("Skipped ${item.schedule.medicineName}")
        }
    }

    fun undoDoseStatus(item: DailyDoseItem) {
        viewModelScope.launch {
            repository.markDoseStatus(
                scheduleId = item.schedule.id,
                date = item.date,
                slotTimeHHmm = item.slotTimeHHmm,
                newStatus = DoseStatus.PENDING
            )
        }
    }

    fun snoozeDose(item: DailyDoseItem, minutes: Long = 15L) {
        viewModelScope.launch {
            val snoozedUntil = ReminderScheduler.scheduleSnooze(
                context = getApplication(),
                scheduleId = item.schedule.id,
                profileName = item.profile?.name ?: "Me",
                medicineName = item.schedule.medicineName,
                dosageText = item.schedule.dosageText,
                foodTimingName = item.schedule.foodTiming.name,
                slotHHmm = item.slotTimeHHmm,
                epochDay = item.date.toEpochDay(),
                soundEnabled = item.schedule.soundEnabled,
                snoozeMinutes = minutes
            )
            repository.markDoseStatus(
                scheduleId = item.schedule.id,
                date = item.date,
                slotTimeHHmm = item.slotTimeHHmm,
                newStatus = DoseStatus.SNOOZED,
                snoozedUntilMillis = snoozedUntil
            )
            _toastMessages.tryEmit("Snoozed ${item.schedule.medicineName} for $minutes min")
        }
    }

    fun saveSchedule(
        existingId: Long = 0L,
        profileId: Long,
        encyclopediaId: String?,
        medicineName: String,
        activeIngredientsCsv: String,
        dosageText: String,
        form: MedicineForm,
        foodTiming: FoodTimingRule,
        reminderTimes: List<String>,
        daysOfWeekMask: Int,
        totalPills: Int,
        remainingPills: Int,
        pillsPerDose: Int,
        refillThresholdDays: Int,
        notes: String,
        soundEnabled: Boolean
    ) {
        viewModelScope.launch {
            val cleanTimes = reminderTimes.distinct().sorted().ifEmpty { listOf("08:00") }
            val entity = ScheduledMedicineEntity(
                id = existingId,
                profileId = profileId,
                encyclopediaId = encyclopediaId,
                medicineName = medicineName.trim(),
                activeIngredientsCsv = activeIngredientsCsv.trim(),
                dosageText = dosageText.trim().ifEmpty { "1 dose" },
                formName = form.name,
                foodTimingName = foodTiming.name,
                reminderTimesCsv = cleanTimes.joinToString(","),
                daysOfWeekMask = daysOfWeekMask,
                totalPills = totalPills.coerceAtLeast(1),
                remainingPills = remainingPills.coerceAtLeast(0),
                pillsPerDose = pillsPerDose.coerceAtLeast(1),
                refillThresholdDays = refillThresholdDays.coerceAtLeast(1),
                notes = notes.trim(),
                isActive = true,
                soundEnabled = soundEnabled
            )
            val savedId = repository.saveSchedule(entity)
            val saved = repository.getScheduleById(savedId)
            val profile = profiles.value.firstOrNull { it.id == profileId }
            if (saved != null) {
                ReminderScheduler.scheduleForMedicine(getApplication(), saved, profile)
            }
            _toastMessages.tryEmit("Saved ${entity.medicineName} schedule")
        }
    }

    fun previewSafetyForCandidate(
        profileId: Long,
        editingScheduleId: Long,
        medicineName: String,
        encyclopediaId: String?,
        activeIngredientsCsv: String,
        reminderTimes: List<String>
    ): List<SafetyAlert> {
        val profile = profiles.value.firstOrNull { it.id == profileId }
        val existingSnapshots = allSchedules.value
            .filter { it.profileId == profileId && it.isActive && it.id != editingScheduleId }
            .map { it.toSnapshot() }
        val candidate = ScheduledMedSnapshot(
            scheduleId = -999L,
            profileId = profileId,
            medicineName = medicineName,
            encyclopediaId = encyclopediaId,
            activeIngredients = activeIngredientsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            reminderTimesHHmm = reminderTimes,
            totalPills = 30,
            remainingPills = 30,
            pillsPerDose = 1,
            refillThresholdDays = 5,
            isActive = true
        )
        return InteractionSafetyEngine.analyzeSchedule(
            medicines = existingSnapshots + candidate,
            profileAllergies = profile?.allergies.orEmpty()
        )
    }

    fun deleteSchedule(schedule: ScheduledMedicineEntity) {
        viewModelScope.launch {
            ReminderScheduler.cancelForMedicine(getApplication(), schedule)
            repository.deleteSchedule(schedule.id)
            _toastMessages.tryEmit("Removed ${schedule.medicineName}")
        }
    }

    fun toggleScheduleActive(schedule: ScheduledMedicineEntity, active: Boolean) {
        viewModelScope.launch {
            repository.setScheduleActive(schedule.id, active)
            val updated = repository.getScheduleById(schedule.id)
            val profile = profiles.value.firstOrNull { it.id == schedule.profileId }
            if (updated != null) {
                ReminderScheduler.scheduleForMedicine(getApplication(), updated, profile)
            }
        }
    }

    fun refillSchedule(scheduleId: Long, addedQuantity: Int) {
        viewModelScope.launch {
            repository.refillMedicine(scheduleId, addedQuantity)
            _toastMessages.tryEmit("Added $addedQuantity units to stock")
        }
    }

    fun saveProfile(profile: FamilyProfileEntity) {
        viewModelScope.launch {
            val savedId = repository.saveProfile(profile)
            ReminderScheduler.rescheduleAll(getApplication())
            if (profile.id == 0L) {
                _selectedProfileId.value = savedId
            }
            _toastMessages.tryEmit("Saved profile: ${profile.name}")
        }
    }

    fun deleteProfile(profile: FamilyProfileEntity) {
        viewModelScope.launch {
            if (profile.isDefault) {
                _toastMessages.tryEmit("Primary profile cannot be deleted")
                return@launch
            }
            repository.deleteProfile(profile)
            if (_selectedProfileId.value == profile.id) {
                _selectedProfileId.value = null
            }
            ReminderScheduler.rescheduleAll(getApplication())
            _toastMessages.tryEmit("Deleted profile: ${profile.name}")
        }
    }

    fun sendTestNotification() {
        val activeProfile = profiles.value.firstOrNull {
            _selectedProfileId.value == null || it.id == _selectedProfileId.value
        }
        NotificationHelper.showDoseReminderNotification(
            context = getApplication(),
            scheduleId = 99_999L,
            profileName = activeProfile?.name ?: "Me",
            medicineName = "Paracetamol 500 mg (Test)",
            dosageText = "1 tablet",
            foodTiming = FoodTimingRule.AFTER_FOOD,
            slotHHmm = "Now",
            epochDay = LocalDate.now().toEpochDay(),
            soundEnabled = true
        )
        _toastMessages.tryEmit("Sent test medication notification")
    }

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            val result = repository.importBackupJson(rawJson)
            result.onSuccess { count ->
                ReminderScheduler.rescheduleAll(getApplication())
                _selectedProfileId.value = null
                _toastMessages.tryEmit("Restored backup ($count medicine schedules)")
            }.onFailure { err ->
                _toastMessages.tryEmit("Backup import failed: ${err.message}")
            }
        }
    }

    private fun ScheduledMedicineEntity.toSnapshot(): ScheduledMedSnapshot =
        ScheduledMedSnapshot(
            scheduleId = id,
            profileId = profileId,
            medicineName = medicineName,
            encyclopediaId = encyclopediaId,
            activeIngredients = activeIngredients,
            reminderTimesHHmm = reminderTimes,
            totalPills = totalPills,
            remainingPills = remainingPills,
            pillsPerDose = pillsPerDose,
            refillThresholdDays = refillThresholdDays,
            isActive = isActive
        )
}
