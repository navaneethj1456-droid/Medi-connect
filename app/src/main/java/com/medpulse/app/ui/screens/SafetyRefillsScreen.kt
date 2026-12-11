package com.medpulse.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.domain.model.RefillStatus
import com.medpulse.app.domain.model.SafetyAlert
import com.medpulse.app.domain.safety.InteractionSafetyEngine
import com.medpulse.app.ui.components.SafetyAlertCard
import com.medpulse.app.ui.theme.AmberCaution
import com.medpulse.app.ui.theme.AmberContainerLight
import com.medpulse.app.ui.theme.CoralAlert
import com.medpulse.app.ui.theme.EmeraldContainerLight
import com.medpulse.app.ui.theme.EmeraldTaken

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafetyRefillsScreen(
    safetyAlerts: List<SafetyAlert>,
    refillStatuses: List<RefillStatus>,
    onRefillMedicine: (scheduleId: Long, addedQuantity: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var medAIndex by remember { mutableStateOf(0) }
    var medBIndex by remember { mutableStateOf(1) }
    var expandedA by remember { mutableStateOf(false) }
    var expandedB by remember { mutableStateOf(false) }
    var refillTarget by remember { mutableStateOf<RefillStatus?>(null) }

    val encyclopedia = MedicineEncyclopedia.allMedicines
    val pairAlerts = remember(medAIndex, medBIndex) {
        if (encyclopedia.size >= 2) {
            InteractionSafetyEngine.checkTwoEncyclopediaMedicines(
                encyclopedia[medAIndex].id,
                encyclopedia[medBIndex].id
            )
        } else {
            emptyList()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Section 1: Active Schedule Safety Analysis
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.safetyTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (safetyAlerts.isEmpty()) {
            item {
                Surface(
                    color = EmeraldContainerLight,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldTaken
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = strings.noConflictsTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0E4930)
                            )
                            Text(
                                text = strings.noConflictsBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF1F5D42)
                            )
                        }
                    }
                }
            }
        } else {
            items(safetyAlerts, key = { it.id }) { alert ->
                SafetyAlertCard(alert = alert)
            }
        }

        // Section 2: Quick Two-Medicine Interaction Checker
        item {
            Spacer(Modifier.height(4.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.quickCheckerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = strings.quickCheckerBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    ExposedDropdownMenuBox(
                        expanded = expandedA,
                        onExpandedChange = { expandedA = it }
                    ) {
                        OutlinedTextField(
                            value = encyclopedia.getOrNull(medAIndex)?.genericName.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.firstMedicine) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedA) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedA,
                            onDismissRequest = { expandedA = false }
                        ) {
                            encyclopedia.forEachIndexed { idx, med ->
                                DropdownMenuItem(
                                    text = { Text(med.genericName) },
                                    onClick = {
                                        medAIndex = idx
                                        expandedA = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = expandedB,
                        onExpandedChange = { expandedB = it }
                    ) {
                        OutlinedTextField(
                            value = encyclopedia.getOrNull(medBIndex)?.genericName.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.secondMedicine) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedB) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedB,
                            onDismissRequest = { expandedB = false }
                        ) {
                            encyclopedia.forEachIndexed { idx, med ->
                                DropdownMenuItem(
                                    text = { Text(med.genericName) },
                                    onClick = {
                                        medBIndex = idx
                                        expandedB = false
                                    }
                                )
                            }
                        }
                    }

                    if (pairAlerts.isEmpty()) {
                        Surface(
                            color = EmeraldContainerLight,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No known direct interaction in our curated ruleset. Still confirm with a pharmacist for personal conditions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF134D34),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else {
                        pairAlerts.forEach { alert ->
                            SafetyAlertCard(alert = alert)
                        }
                    }
                }
            }
        }

        // Section 3: Refill Tracker
        item {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.refillTrackerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (refillStatuses.isEmpty()) {
            item {
                Text(
                    text = "Add scheduled medicines to track remaining supply and get low-stock alerts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(refillStatuses, key = { it.scheduleId }) { stock ->
                val ratio = if (stock.totalPills <= 0) 0f
                else (stock.remainingPills.toFloat() / stock.totalPills.toFloat()).coerceIn(0f, 1f)
                val barColor = when {
                    stock.remainingPills <= stock.pillsPerDose * 2 -> CoralAlert
                    stock.isLowStock -> AmberCaution
                    else -> MaterialTheme.colorScheme.primary
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(14.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stock.medicineName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${stock.remainingPills} of ${stock.totalPills} left • ~${stock.estimatedDaysRemaining} day(s) remaining",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (stock.isLowStock) barColor else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(onClick = { refillTarget = stock }) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.refillButton)
                            }
                        }

                        LinearProgressIndicator(
                            progress = { ratio },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )

                        if (stock.isLowStock) {
                            Surface(
                                color = AmberContainerLight,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = strings.lowStockWarning,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF7A4807),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    refillTarget?.let { target ->
        var amountText by remember { mutableStateOf("30") }
        AlertDialog(
            onDismissRequest = { refillTarget = null },
            title = { Text("Refill ${target.medicineName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Current stock: ${target.remainingPills} units")
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter(Char::isDigit) },
                        label = { Text("Quantity to Add") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 30, 60).forEach { preset ->
                            TextButton(onClick = { amountText = preset.toString() }) {
                                Text("+$preset")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val qty = amountText.toIntOrNull() ?: 0
                        if (qty > 0) {
                            onRefillMedicine(target.scheduleId, qty)
                        }
                        refillTarget = null
                    },
                    enabled = (amountText.toIntOrNull() ?: 0) > 0
                ) {
                    Text("Add Stock")
                }
            },
            dismissButton = {
                TextButton(onClick = { refillTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
