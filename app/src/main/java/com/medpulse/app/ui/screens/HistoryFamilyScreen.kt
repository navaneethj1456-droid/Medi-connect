package com.medpulse.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import com.medpulse.app.data.auth.AuthSession
import com.medpulse.app.data.auth.awaitTask
import com.medpulse.app.data.feedback.UserFeedbackEntry
import com.medpulse.app.data.local.DoseLogEntity
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.domain.i18n.AppLanguage
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.domain.model.AdherenceSummary
import com.medpulse.app.domain.model.DoseStatus
import com.medpulse.app.notifications.NotificationHelper
import com.medpulse.app.notifications.ReminderScheduler
import com.medpulse.app.ui.theme.AmberCaution
import com.medpulse.app.ui.theme.EmeraldTaken
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryFamilyScreen(
    authSession: AuthSession,
    adherenceSummary: AdherenceSummary,
    profiles: List<FamilyProfileEntity>,
    recentLogs: List<DoseLogEntity>,
    selectedLanguage: AppLanguage,
    lastFeedback: UserFeedbackEntry?,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSubmitFeedback: (rating: Int, topic: String, comment: String) -> Unit,
    onLogout: () -> Unit,
    onAddProfile: () -> Unit,
    onEditProfile: (FamilyProfileEntity) -> Unit,
    onDeleteProfile: (FamilyProfileEntity) -> Unit,
    onSendTestNotification: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val hasNotifPerm = NotificationHelper.hasNotificationPermission(context)
    val hasExactAlarm = ReminderScheduler.canScheduleExactAlarms(context)
    val profileMap = profiles.associateBy { it.id }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var showAdminDialog by remember { mutableStateOf(false) }
    val isAdminUser = authSession is AuthSession.Authenticated &&
        authSession.user.email.equals("navaneeth.j1456@gmail.com", ignoreCase = true)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Account Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        when (authSession) {
                            is AuthSession.Authenticated -> {
                                Text(
                                    text = authSession.user.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${authSession.user.email} • ${authSession.user.phone}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (authSession.firebaseUid.isNotBlank()) {
                                    Text(
                                        text = "ID: ${authSession.firebaseUid.take(12)}...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            else -> {
                                Text(
                                    text = strings.accountTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = strings.guestModeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    OutlinedButton(onClick = onLogout) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.signOutButton)
                    }
                }
            }
        }

        // 7-Day Adherence Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.adherenceOverview,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatMetric(
                            value = "${adherenceSummary.adherencePercent}%",
                            label = strings.adherenceLabel
                        )
                        StatMetric(
                            value = "${adherenceSummary.takenCount}/${adherenceSummary.totalScheduled}",
                            label = strings.dosesTakenLabel
                        )
                        StatMetric(
                            value = "${adherenceSummary.currentStreakDays}d",
                            label = strings.streakLabel
                        )
                        StatMetric(
                            value = "${adherenceSummary.skippedCount}",
                            label = strings.skippedLabel
                        )
                    }
                }
            }
        }

        // App Language Selector Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.appLanguageTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = strings.appLanguageSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { onSelectLanguage(lang) },
                                label = {
                                    Text(
                                        if (lang == AppLanguage.ENGLISH) lang.nativeName
                                        else "${lang.nativeName} (${lang.englishName})"
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Reminder Reliability & Permissions
        item {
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
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.reminderDiagnostics,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Notifications: ${if (hasNotifPerm) "Granted" else "Permission Needed"} • Exact Alarms: ${if (hasExactAlarm) "Enabled" else "Standard Mode"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!hasNotifPerm) {
                            Button(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(strings.enableAlerts)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onSendTestNotification,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(strings.testReminder)
                            }
                        }

                        if (!hasExactAlarm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(strings.allowExact)
                            }
                        }
                    }
                }
            }
        }

        // Family Profiles Manager
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${strings.familyProfilesTitle} (${profiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                FilledTonalButton(onClick = onAddProfile) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.addButton)
                }
            }
        }

        items(profiles, key = { it.id }) { profile ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(profile.avatarColorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = profile.name.take(1).uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${profile.name} (${profile.relationship})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${profile.ageGroup}" +
                                if (profile.allergies.isNotBlank()) " • Allergies: ${profile.allergies}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onEditProfile(profile) }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit profile")
                    }
                    if (!profile.isDefault) {
                        IconButton(onClick = { onDeleteProfile(profile) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete profile",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // JSON Backup & Restore
        item {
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
                        Icon(Icons.Default.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.backupTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = strings.backupBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.exportJson)
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.importJson)
                        }
                    }
                }
            }
        }

        // Rating & Feedback Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Star, contentDescription = null, tint = AmberCaution)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.rateFeedbackTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = strings.rateFeedbackSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (lastFeedback != null) {
                        Text(
                            text = "${strings.lastRatedLabel}: ${"★".repeat(lastFeedback.rating)}${"☆".repeat(5 - lastFeedback.rating)} (${lastFeedback.topic})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    FilledTonalButton(
                        onClick = { showFeedbackDialog = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Star, contentDescription = null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.rateAppCta)
                    }
                }
            }
        }

        // Admin Portal Card (only visible for admin email)
        if (isAdminUser) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Admin Portal (Users & Feedback)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showAdminDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("View Data")
                            }
                            OutlinedButton(
                                onClick = {
                                    val urlIntent = Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://mediconnect-care-1456.web.app")
                                    )
                                    runCatching { context.startActivity(urlIntent) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Web Portal")
                            }
                        }
                    }
                }
            }
        }

        // Recent Dose Logs
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = strings.recentDoseActivity,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (recentLogs.isEmpty()) {
            item {
                Text(
                    text = strings.noDoseLogsYet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(recentLogs.take(40), key = { it.id }) { log ->
                val dateLabel = LocalDate.ofEpochDay(log.scheduledDateEpochDay)
                    .format(DateTimeFormatter.ofPattern("MMM d"))
                val actionTime = log.actionTimeMillis?.let {
                    Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                        .toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm"))
                }
                val profName = profileMap[log.profileId]?.name ?: "Me"
                val statusColor = when (log.status) {
                    DoseStatus.TAKEN -> EmeraldTaken
                    DoseStatus.SNOOZED -> AmberCaution
                    DoseStatus.SKIPPED -> MaterialTheme.colorScheme.error
                    DoseStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${log.medicineName} (${log.dosageText})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$profName • $dateLabel at ${log.slotTimeHHmm}" +
                                    if (actionTime != null) " • Logged $actionTime" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = strings.doseStatusLabel(log.status),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                }
            }
        }
    }

    if (showFeedbackDialog) {
        var rating by remember { mutableIntStateOf(lastFeedback?.rating ?: 5) }
        val topics = listOf("General", "Medicine Info", "Tablet Scanner", "Reminders", "Hospital Map")
        var selectedTopic by remember { mutableStateOf(lastFeedback?.topic?.ifBlank { topics.first() } ?: topics.first()) }
        var comment by remember { mutableStateOf(lastFeedback?.comment.orEmpty()) }

        AlertDialog(
            onDismissRequest = { showFeedbackDialog = false },
            title = { Text(strings.feedbackDialogTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        for (star in 1..5) {
                            IconButton(onClick = { rating = star }) {
                                Icon(
                                    imageVector = if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "$star stars",
                                    tint = if (star <= rating) AmberCaution else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    Text(strings.feedbackTopicLabel, style = MaterialTheme.typography.labelMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        topics.forEach { topic ->
                            FilterChip(
                                selected = selectedTopic == topic,
                                onClick = { selectedTopic = topic },
                                label = { Text(topic) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text(strings.feedbackCommentHint) },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSubmitFeedback(rating, selectedTopic, comment)
                    showFeedbackDialog = false
                }) {
                    Text(strings.submitFeedbackButton)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFeedbackDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showAdminDialog) {
        AdminPortalPreviewDialog(
            onDismiss = { showAdminDialog = false },
            onOpenWebPortal = {
                val urlIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://mediconnect-care-1456.web.app"))
                runCatching { context.startActivity(urlIntent) }
            }
        )
    }
}

@Composable
private fun AdminPortalPreviewDialog(
    onDismiss: () -> Unit,
    onOpenWebPortal: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var usersList by remember { mutableStateOf<List<Triple<String, String, String>>>(emptyList()) }
    var feedbackList by remember { mutableStateOf<List<Triple<Int, String, String>>>(emptyList()) }
    var verificationSent by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching {
            val userSnap = Firebase.firestore.collection("users")
                .orderBy("createdAtEpochMs", Query.Direction.DESCENDING)
                .get()
                .awaitTask()
            val fbSnap = Firebase.firestore.collection("feedback")
                .orderBy("submittedAtEpochMs", Query.Direction.DESCENDING)
                .get()
                .awaitTask()

            usersList = userSnap.documents.map { d ->
                Triple(
                    d.getString("userId") ?: d.id,
                    d.getString("fullName") ?: "User",
                    d.getString("email") ?: ""
                )
            }
            feedbackList = fbSnap.documents.map { d ->
                Triple(
                    (d.getLong("rating") ?: 0L).toInt(),
                    d.getString("userName") ?: d.getString("userId") ?: "User",
                    d.getString("comment") ?: ""
                )
            }
        }.onFailure { err ->
            errorMsg = err.message
        }
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("MediConnect Admin Data", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Loading users & feedback...")
                    }
                } else if (errorMsg != null) {
                    Text(
                        text = "Admin access requires verified email or signing in on the Web Portal (${errorMsg}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (Firebase.auth.currentUser?.isEmailVerified == false && !verificationSent) {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { Firebase.auth.currentUser?.sendEmailVerification()?.awaitTask() }
                                verificationSent = true
                            }
                        }) {
                            Text("Send Verification Email")
                        }
                    } else if (verificationSent) {
                        Text("Verification email sent!", style = MaterialTheme.typography.labelSmall)
                    }
                } else {
                    Text(
                        text = "Users (${usersList.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    usersList.take(6).forEach { (uid, name, email) ->
                        Text(
                            text = "• $name ($email)\n  ID: $uid",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Feedback (${feedbackList.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    feedbackList.take(6).forEach { (rating, userName, comment) ->
                        Text(
                            text = "• ${"★".repeat(rating)} by $userName: ${comment.ifBlank { "(No comment)" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onOpenWebPortal) { Text("Open Web Portal") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun StatMetric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        )
    }
}
