package com.medpulse.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.data.local.ScheduledMedicineEntity
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.domain.model.FoodTimingRule
import com.medpulse.app.domain.model.MedicineForm
import com.medpulse.app.domain.model.MedicineInfo
import com.medpulse.app.domain.model.SafetyAlert
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditMedicineSheet(
    profiles: List<FamilyProfileEntity>,
    defaultProfileId: Long,
    initialEncyclopediaMed: MedicineInfo? = null,
    initialCustomName: String? = null,
    initialDosageText: String? = null,
    editingSchedule: ScheduledMedicineEntity? = null,
    onOpenScanner: () -> Unit = {},
    onPreviewSafety: (
        profileId: Long,
        editingId: Long,
        medicineName: String,
        encyclopediaId: String?,
        activeIngredientsCsv: String,
        reminderTimes: List<String>
    ) -> List<SafetyAlert>,
    onDismiss: () -> Unit,
    onSave: (
        existingId: Long,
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
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedProfileId by remember {
        mutableStateOf(editingSchedule?.profileId ?: defaultProfileId)
    }
    var encyclopediaId by remember {
        mutableStateOf(editingSchedule?.encyclopediaId ?: initialEncyclopediaMed?.id)
    }
    var medicineName by remember {
        mutableStateOf(
            editingSchedule?.medicineName
                ?: initialEncyclopediaMed?.genericName
                ?: initialCustomName.orEmpty()
        )
    }
    var activeIngredientsCsv by remember {
        mutableStateOf(
            editingSchedule?.activeIngredientsCsv
                ?: initialEncyclopediaMed?.activeIngredients?.joinToString(", ").orEmpty()
        )
    }
    var dosageText by remember {
        mutableStateOf(
            editingSchedule?.dosageText
                ?: initialDosageText
                ?: "1 tablet"
        )
    }
    var selectedForm by remember {
        mutableStateOf(editingSchedule?.form ?: initialEncyclopediaMed?.defaultForm ?: MedicineForm.TABLET)
    }
    var selectedFoodTiming by remember {
        mutableStateOf(editingSchedule?.foodTiming ?: initialEncyclopediaMed?.foodTiming ?: FoodTimingRule.AFTER_FOOD)
    }
    var reminderTimes by remember {
        mutableStateOf(editingSchedule?.reminderTimes ?: listOf("08:00"))
    }
    var selectedDays by remember {
        mutableStateOf(
            editingSchedule?.let { ScheduledMedicineEntity.daysFromMask(it.daysOfWeekMask) }
                ?: DayOfWeek.entries.toSet()
        )
    }
    var totalPillsText by remember {
        mutableStateOf((editingSchedule?.totalPills ?: 30).toString())
    }
    var remainingPillsText by remember {
        mutableStateOf((editingSchedule?.remainingPills ?: 30).toString())
    }
    var pillsPerDoseText by remember {
        mutableStateOf((editingSchedule?.pillsPerDose ?: 1).toString())
    }
    var refillThresholdText by remember {
        mutableStateOf((editingSchedule?.refillThresholdDays ?: 5).toString())
    }
    var notes by remember {
        mutableStateOf(editingSchedule?.notes.orEmpty())
    }
    var soundEnabled by remember {
        mutableStateOf(editingSchedule?.soundEnabled ?: true)
    }

    var showTimePicker by remember { mutableStateOf(false) }
    var showSuggestions by remember { mutableStateOf(false) }

    val suggestions = remember(medicineName) {
        if (medicineName.trim().length >= 2 && encyclopediaId == null) {
            MedicineEncyclopedia.search(medicineName).take(5)
        } else {
            emptyList()
        }
    }

    val liveSafetyAlerts = remember(
        selectedProfileId,
        medicineName,
        encyclopediaId,
        activeIngredientsCsv,
        reminderTimes
    ) {
        if (medicineName.isBlank()) {
            emptyList()
        } else {
            onPreviewSafety(
                selectedProfileId,
                editingSchedule?.id ?: 0L,
                medicineName,
                encyclopediaId,
                activeIngredientsCsv,
                reminderTimes
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingSchedule != null) strings.editMedicineTitle else strings.addMedicineTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            if (editingSchedule == null) {
                OutlinedButton(
                    onClick = onOpenScanner,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(strings.scanStripButton)
                }
            }

            // Family Profile Picker
            if (profiles.isNotEmpty()) {
                Text(strings.forFamilyMember, style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    profiles.forEach { profile ->
                        FilterChip(
                            selected = selectedProfileId == profile.id,
                            onClick = { selectedProfileId = profile.id },
                            label = { Text("${profile.name} (${profile.relationship})") }
                        )
                    }
                }
            }

            // Medicine Name with Encyclopedia Quick Pick
            OutlinedTextField(
                value = medicineName,
                onValueChange = {
                    medicineName = it
                    encyclopediaId = null
                    showSuggestions = true
                },
                label = { Text(strings.medicineNameLabel) },
                placeholder = { Text("e.g., Paracetamol, Metformin, Custom Vitamin") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (medicineName.isNotEmpty()) {
                        IconButton(onClick = {
                            medicineName = ""
                            encyclopediaId = null
                            activeIngredientsCsv = ""
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (showSuggestions && suggestions.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Tap to auto-fill from Medicine Encyclopedia:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    suggestions.forEach { med ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable {
                                    medicineName = med.genericName
                                    encyclopediaId = med.id
                                    activeIngredientsCsv = med.activeIngredients.joinToString(", ")
                                    selectedForm = med.defaultForm
                                    selectedFoodTiming = med.foodTiming
                                    dosageText = "1 ${med.defaultForm.unitLabel.removeSuffix("s")}"
                                    showSuggestions = false
                                }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(med.genericName, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${med.drugClass} • ${med.foodTiming.shortLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = activeIngredientsCsv,
                onValueChange = { activeIngredientsCsv = it },
                label = { Text("Active Ingredients (for duplicate/interaction safety)") },
                placeholder = { Text("e.g., Acetaminophen, Ibuprofen") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = dosageText,
                    onValueChange = { dosageText = it },
                    label = { Text(strings.dosageLabel) },
                    placeholder = { Text("e.g., 500 mg / 1 tab") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f)
                )
                OutlinedTextField(
                    value = pillsPerDoseText,
                    onValueChange = { pillsPerDoseText = it.filter(Char::isDigit) },
                    label = { Text("Units/Dose") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Medicine Form
            Text("Form", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MedicineForm.entries.forEach { form ->
                    FilterChip(
                        selected = selectedForm == form,
                        onClick = { selectedForm = form },
                        label = { Text(form.displayName) }
                    )
                }
            }

            // Food Timing Rule
            Text(strings.howWhenTakeTitle, style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FoodTimingRule.entries.forEach { rule ->
                    FilterChip(
                        selected = selectedFoodTiming == rule,
                        onClick = { selectedFoodTiming = rule },
                        label = { Text(strings.foodShortLabel(rule)) }
                    )
                }
            }

            // Reminder Times
            Text(strings.dailyReminderTimes, style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                reminderTimes.forEach { hhmm ->
                    InputChip(
                        selected = true,
                        onClick = {
                            if (reminderTimes.size > 1) {
                                reminderTimes = reminderTimes - hhmm
                            }
                        },
                        label = { Text(hhmm) },
                        leadingIcon = {
                            Icon(Icons.Default.AccessTime, contentDescription = null, Modifier.size(16.dp))
                        },
                        trailingIcon = {
                            if (reminderTimes.size > 1) {
                                Icon(Icons.Default.Close, contentDescription = "Remove", Modifier.size(14.dp))
                            }
                        }
                    )
                }
                OutlinedButton(onClick = { showTimePicker = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Time")
                }
            }

            // Quick Preset Times
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("08:00" to "Morning", "13:00" to "Afternoon", "19:00" to "Evening", "22:00" to "Bedtime")
                    .forEach { (preset, label) ->
                        if (preset !in reminderTimes) {
                            TextButton(onClick = {
                                reminderTimes = (reminderTimes + preset).distinct().sorted()
                            }) {
                                Text("+ $label ($preset)", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
            }

            // Days of Week
            Text(strings.scheduleDays, style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DayOfWeek.entries.forEach { day ->
                    val isOn = day in selectedDays
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOn) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable {
                                selectedDays = if (isOn && selectedDays.size > 1) {
                                    selectedDays - day
                                } else {
                                    selectedDays + day
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            color = if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Pill Inventory & Refill Threshold
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = remainingPillsText,
                    onValueChange = { remainingPillsText = it.filter(Char::isDigit) },
                    label = { Text("Current Stock") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = totalPillsText,
                    onValueChange = { totalPillsText = it.filter(Char::isDigit) },
                    label = { Text("Pack Size") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = refillThresholdText,
                    onValueChange = { refillThresholdText = it.filter(Char::isDigit) },
                    label = { Text("Warn Days") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Doctor Instructions / Notes") },
                placeholder = { Text("e.g., Take for 7 days, avoid dairy") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reminder Sound & Vibration", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Play alert sound at scheduled time",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = soundEnabled, onCheckedChange = { soundEnabled = it })
            }

            // Live Inline Safety Preview
            if (liveSafetyAlerts.isNotEmpty()) {
                Text(
                    text = "Live Safety & Interaction Check",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
                liveSafetyAlerts.take(3).forEach { alert ->
                    SafetyAlertCard(alert = alert)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(strings.cancel)
                }
                Button(
                    onClick = {
                        val remaining = remainingPillsText.toIntOrNull() ?: 30
                        val total = maxOf(totalPillsText.toIntOrNull() ?: remaining, remaining)
                        onSave(
                            editingSchedule?.id ?: 0L,
                            selectedProfileId,
                            encyclopediaId,
                            medicineName.trim(),
                            activeIngredientsCsv,
                            dosageText,
                            selectedForm,
                            selectedFoodTiming,
                            reminderTimes,
                            ScheduledMedicineEntity.maskForDays(selectedDays),
                            total,
                            remaining,
                            pillsPerDoseText.toIntOrNull() ?: 1,
                            refillThresholdText.toIntOrNull() ?: 5,
                            notes,
                            soundEnabled
                        )
                    },
                    enabled = medicineName.isNotBlank() && dosageText.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (editingSchedule != null) strings.update else strings.saveSchedule)
                }
            }
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(initialHour = 9, initialMinute = 0, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Reminder Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val formatted = String.format(Locale.US, "%02d:%02d", timeState.hour, timeState.minute)
                    reminderTimes = (reminderTimes + formatted).distinct().sorted()
                    showTimePicker = false
                }) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun AddEditProfileDialog(
    editingProfile: FamilyProfileEntity? = null,
    onDismiss: () -> Unit,
    onSave: (FamilyProfileEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(editingProfile?.name.orEmpty()) }
    var relationship by remember { mutableStateOf(editingProfile?.relationship ?: "Mother") }
    var ageGroup by remember { mutableStateOf(editingProfile?.ageGroup ?: "Adult") }
    var allergies by remember { mutableStateOf(editingProfile?.allergies.orEmpty()) }
    var notes by remember { mutableStateOf(editingProfile?.notes.orEmpty()) }

    val colorChoices = listOf(
        0xFF0D7377L, 0xFF2B6CB0L, 0xFF805AD5L, 0xFFC53030L, 0xFFD97706L, 0xFF2F855AL
    )
    var selectedColorIdx by remember {
        mutableIntStateOf(
            colorChoices.indexOf(editingProfile?.avatarColorHex ?: 0xFF0D7377L).coerceAtLeast(0)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (editingProfile != null) strings.editFamilyProfileTitle else strings.addFamilyMemberTitle)
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name *") },
                    placeholder = { Text("e.g., Mom, Dad, Aarav") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = relationship,
                    onValueChange = { relationship = it },
                    label = { Text("Relationship") },
                    placeholder = { Text("Self, Mother, Father, Child, Spouse") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Child", "Adult", "Senior (60+)").forEach { group ->
                        FilterChip(
                            selected = ageGroup == group,
                            onClick = { ageGroup = group },
                            label = { Text(group) }
                        )
                    }
                }
                OutlinedTextField(
                    value = allergies,
                    onValueChange = { allergies = it },
                    label = { Text("Known Allergies (comma separated)") },
                    placeholder = { Text("e.g., Penicillin, Sulfa, Aspirin") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Health Conditions / Notes") },
                    placeholder = { Text("e.g., Type 2 Diabetes, Hypertension") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Avatar Color", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorChoices.forEachIndexed { idx, hex ->
                        val isSelected = idx == selectedColorIdx
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (isSelected) 3.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorIdx = idx }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val entity = (editingProfile ?: FamilyProfileEntity(name = "", relationship = "")).copy(
                        name = name.trim(),
                        relationship = relationship.trim().ifEmpty { "Family" },
                        ageGroup = ageGroup,
                        allergies = allergies.trim(),
                        notes = notes.trim(),
                        avatarColorHex = colorChoices[selectedColorIdx]
                    )
                    onSave(entity)
                },
                enabled = name.isNotBlank()
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
