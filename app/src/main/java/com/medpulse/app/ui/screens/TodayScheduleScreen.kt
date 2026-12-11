package com.medpulse.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.data.local.ScheduledMedicineEntity
import com.medpulse.app.data.repository.DailyDoseItem
import com.medpulse.app.domain.i18n.AppStrings
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.domain.model.DoseStatus
import com.medpulse.app.domain.model.RefillStatus
import com.medpulse.app.domain.model.SafetyAlert
import com.medpulse.app.domain.model.SafetySeverity
import com.medpulse.app.ui.components.FoodTimingBadge
import com.medpulse.app.ui.theme.AmberCaution
import com.medpulse.app.ui.theme.AmberContainerLight
import com.medpulse.app.ui.theme.CoralAlert
import com.medpulse.app.ui.theme.CoralContainerLight
import com.medpulse.app.ui.theme.EmeraldContainerLight
import com.medpulse.app.ui.theme.EmeraldTaken
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun TodayScheduleScreen(
    selectedDate: LocalDate,
    dailyDoses: List<DailyDoseItem>,
    safetyAlerts: List<SafetyAlert>,
    refillStatuses: List<RefillStatus>,
    onDateChange: (LocalDate) -> Unit,
    onTakeDose: (DailyDoseItem) -> Unit,
    onSnoozeDose: (DailyDoseItem) -> Unit,
    onSkipDose: (DailyDoseItem) -> Unit,
    onUndoDose: (DailyDoseItem) -> Unit,
    onEditSchedule: (ScheduledMedicineEntity) -> Unit,
    onDeleteSchedule: (ScheduledMedicineEntity) -> Unit,
    onOpenEncyclopediaInfo: (String) -> Unit,
    onOpenSafetyTab: () -> Unit,
    onAddMedicineClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var inspectedDose by remember { mutableStateOf<DailyDoseItem?>(null) }

    val takenCount = dailyDoses.count { it.status == DoseStatus.TAKEN }
    val totalCount = dailyDoses.size
    val progress = if (totalCount == 0) 0f else takenCount.toFloat() / totalCount.toFloat()

    val highAlerts = safetyAlerts.filter { it.severity == SafetySeverity.HIGH || it.severity == SafetySeverity.MODERATE }
    val lowStockCount = refillStatuses.count { it.isLowStock }

    val grouped = remember(dailyDoses, strings) {
        dailyDoses.groupBy { bucketLabel(it.slotTimeHHmm, strings) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Date Navigation Row
        item {
            DateNavigatorCard(
                selectedDate = selectedDate,
                onDateChange = onDateChange
            )
        }

        // Daily Progress Hero Card
        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedDate == LocalDate.now()) strings.todaysPlan
                            else selectedDate.format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                totalCount == 0 -> strings.noMedicinesToday
                                takenCount == totalCount -> strings.allDosesCompleted
                                else -> String.format(
                                    strings.dosesTakenRemaining,
                                    takenCount,
                                    totalCount,
                                    totalCount - takenCount
                                )
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { if (totalCount == 0) 1f else progress },
                            modifier = Modifier.size(56.dp),
                            strokeWidth = 6.dp,
                            trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                        )
                        Text(
                            text = if (totalCount == 0) "0%" else "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Safety / Low Stock Summary Strip
        if (highAlerts.isNotEmpty() || lowStockCount > 0) {
            item {
                Card(
                    onClick = onOpenSafetyTab,
                    colors = CardDefaults.cardColors(
                        containerColor = if (highAlerts.any { it.severity == SafetySeverity.HIGH })
                            CoralContainerLight else AmberContainerLight
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = if (highAlerts.any { it.severity == SafetySeverity.HIGH })
                                CoralAlert else AmberCaution
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val parts = buildList {
                                if (highAlerts.isNotEmpty()) add("${highAlerts.size} interaction/safety alert(s)")
                                if (lowStockCount > 0) add("$lowStockCount medicine(s) low on stock")
                            }
                            Text(
                                text = parts.joinToString(" • "),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F2426)
                            )
                            Text(
                                text = strings.alertsSummaryTap,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF424B4D)
                            )
                        }
                    }
                }
            }
        }

        // Empty State
        if (dailyDoses.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Medication,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = strings.noScheduledDosesYet,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = strings.noScheduledDosesBody,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onAddMedicineClick) {
                            Text(strings.addFirstMedicine)
                        }
                    }
                }
            }
        } else {
            grouped.forEach { (bucket, doses) ->
                item(key = "header_$bucket") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WbSunny,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = bucket,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                items(
                    items = doses,
                    key = { "${it.schedule.id}_${it.slotTimeHHmm}" }
                ) { item ->
                    DoseTimelineCard(
                        item = item,
                        onTake = { onTakeDose(item) },
                        onSnooze = { onSnoozeDose(item) },
                        onSkip = { onSkipDose(item) },
                        onUndo = { onUndoDose(item) },
                        onCardClick = { inspectedDose = item }
                    )
                }
            }
        }
    }

    inspectedDose?.let { dose ->
        val encInfo = MedicineEncyclopedia.findById(dose.schedule.encyclopediaId)
            ?: MedicineEncyclopedia.findByNameOrIngredient(dose.schedule.medicineName)

        AlertDialog(
            onDismissRequest = { inspectedDose = null },
            title = {
                Text(dose.schedule.medicineName, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Dosage: ${dose.schedule.dosageText} (${dose.schedule.form.displayName})",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${strings.howWhenTakeTitle}: ${strings.foodShortLabel(dose.schedule.foodTiming)} — ${strings.foodDetailedInstruction(dose.schedule.foodTiming)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Remaining Stock: ${dose.schedule.remainingPills} ${dose.schedule.form.unitLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    if (dose.schedule.notes.isNotBlank()) {
                        Text(
                            "Notes: ${dose.schedule.notes}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (encInfo != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    strings.missedDoseGuidance,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    encInfo.missedDoseGuidance,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (encInfo != null) {
                        TextButton(onClick = {
                            inspectedDose = null
                            onOpenEncyclopediaInfo(encInfo.id)
                        }) {
                            Text(strings.fullInfo)
                        }
                    }
                    TextButton(onClick = {
                        val sched = dose.schedule
                        inspectedDose = null
                        onEditSchedule(sched)
                    }) {
                        Icon(Icons.Default.Edit, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.edit)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val sched = dose.schedule
                        inspectedDose = null
                        onDeleteSchedule(sched)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.delete)
                }
            }
        )
    }
}

@Composable
private fun DateNavigatorCard(
    selectedDate: LocalDate,
    onDateChange: (LocalDate) -> Unit
) {
    val strings = LocalAppStrings.current
    val today = LocalDate.now()
    val label = when (selectedDate) {
        today -> strings.today
        today.minusDays(1) -> strings.yesterday
        today.plusDays(1) -> strings.tomorrow
        else -> selectedDate.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { onDateChange(selectedDate.minusDays(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day")
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { onDateChange(today) }
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (selectedDate != today) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = strings.tapForToday,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = { onDateChange(selectedDate.plusDays(1)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day")
            }
        }
    }
}

@Composable
private fun DoseTimelineCard(
    item: DailyDoseItem,
    onTake: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onCardClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val status = item.status
    val cardColor = when (status) {
        DoseStatus.TAKEN -> EmeraldContainerLight.copy(alpha = 0.65f)
        DoseStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        DoseStatus.SNOOZED -> AmberContainerLight.copy(alpha = 0.7f)
        DoseStatus.PENDING -> MaterialTheme.colorScheme.surface
    }

    Card(
        onClick = onCardClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (status == DoseStatus.PENDING) 2.dp else 0.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = item.slotTimeHHmm,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    item.profile?.let { prof ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(prof.avatarColorHex))
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = prof.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (!item.schedule.soundEnabled) {
                    Icon(
                        imageVector = Icons.Default.NotificationsOff,
                        contentDescription = "Silent reminder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Text(
                text = item.schedule.medicineName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textDecoration = if (status == DoseStatus.SKIPPED) TextDecoration.LineThrough else TextDecoration.None
            )
            Text(
                text = "${item.schedule.dosageText} • ${item.schedule.form.displayName} • ${item.schedule.remainingPills} ${strings.leftLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FoodTimingBadge(foodTiming = item.schedule.foodTiming)
                if (status != DoseStatus.PENDING) {
                    val statusColor = when (status) {
                        DoseStatus.TAKEN -> EmeraldTaken
                        DoseStatus.SNOOZED -> AmberCaution
                        DoseStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                        DoseStatus.PENDING -> MaterialTheme.colorScheme.primary
                    }
                    Text(
                        text = strings.doseStatusLabel(status),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            if (status == DoseStatus.PENDING || status == DoseStatus.SNOOZED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onTake,
                        modifier = Modifier.weight(1.2f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.take)
                    }
                    FilledTonalButton(
                        onClick = onSnooze,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Snooze, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.snooze15m)
                    }
                    OutlinedButton(
                        onClick = onSkip,
                        modifier = Modifier.weight(0.9f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.skip)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onUndo) {
                        Icon(Icons.Default.Replay, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.undo)
                    }
                }
            }
        }
    }
}

private fun bucketLabel(hhmm: String, strings: AppStrings): String {
    val hour = hhmm.substringBefore(":").toIntOrNull() ?: 8
    return when (hour) {
        in 0..11 -> strings.morning
        in 12..16 -> strings.afternoon
        in 17..20 -> strings.evening
        else -> strings.night
    }
}
