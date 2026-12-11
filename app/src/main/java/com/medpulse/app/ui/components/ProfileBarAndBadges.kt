package com.medpulse.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.domain.model.FoodTimingRule
import com.medpulse.app.domain.model.SafetyAlert
import com.medpulse.app.domain.model.SafetySeverity
import com.medpulse.app.ui.theme.AmberCaution
import com.medpulse.app.ui.theme.AmberContainerLight
import com.medpulse.app.ui.theme.CoralAlert
import com.medpulse.app.ui.theme.CoralContainerLight
import com.medpulse.app.ui.theme.TealContainerLight
import com.medpulse.app.ui.theme.TealOnContainerLight

@Composable
fun ProfileSwitcherBar(
    profiles: List<FamilyProfileEntity>,
    selectedProfileId: Long?,
    onSelectProfile: (Long?) -> Unit,
    onAddProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (profiles.size > 1) {
            val allSelected = selectedProfileId == null
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onSelectProfile(null) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = null,
                        tint = if (allSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = strings.allFamily,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (allSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        profiles.forEach { profile ->
            val selected = selectedProfileId == profile.id || (profiles.size == 1 && selectedProfileId == null)
            val avatarColor = Color(profile.avatarColorHex)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .border(
                        width = if (selected) 1.5.dp else 0.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .clickable { onSelectProfile(profile.id) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(avatarColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.name.take(1).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AssistChip(
            onClick = onAddProfileClick,
            label = { Text(strings.addMember) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add family member",
                    modifier = Modifier.size(16.dp)
                )
            }
        )
    }
}

@Composable
fun FoodTimingBadge(
    foodTiming: FoodTimingRule,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val bgColor = when (foodTiming) {
        FoodTimingRule.EMPTY_STOMACH -> AmberContainerLight
        FoodTimingRule.AFTER_FOOD, FoodTimingRule.WITH_FOOD -> TealContainerLight
        FoodTimingRule.BEFORE_FOOD -> MaterialTheme.colorScheme.secondaryContainer
        FoodTimingRule.ANYTIME -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when (foodTiming) {
        FoodTimingRule.EMPTY_STOMACH -> Color(0xFF7A4807)
        FoodTimingRule.AFTER_FOOD, FoodTimingRule.WITH_FOOD -> TealOnContainerLight
        FoodTimingRule.BEFORE_FOOD -> MaterialTheme.colorScheme.onSecondaryContainer
        FoodTimingRule.ANYTIME -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Restaurant,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = strings.foodShortLabel(foodTiming),
                style = MaterialTheme.typography.labelSmall,
                color = textColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun SafetyAlertCard(
    alert: SafetyAlert,
    modifier: Modifier = Modifier
) {
    val (bg, accent, icon) = when (alert.severity) {
        SafetySeverity.HIGH -> Triple(CoralContainerLight, CoralAlert, Icons.Default.Warning)
        SafetySeverity.MODERATE -> Triple(AmberContainerLight, AmberCaution, Icons.Default.Warning)
        SafetySeverity.INFO -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.primary,
            Icons.Default.Info
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bg),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${alert.severity.label} • ${alert.category.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = alert.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1A1F20)
                    )
                }
            }
            Text(
                text = alert.description,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF2E383A),
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                text = "Guidance: ${alert.recommendation}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF102022),
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}
