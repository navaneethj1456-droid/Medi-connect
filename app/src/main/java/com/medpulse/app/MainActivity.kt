package com.medpulse.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.medpulse.app.data.auth.AuthSession
import com.medpulse.app.data.encyclopedia.MedicineEncyclopedia
import com.medpulse.app.data.local.FamilyProfileEntity
import com.medpulse.app.data.local.ScheduledMedicineEntity
import com.medpulse.app.domain.i18n.AppLanguage
import com.medpulse.app.domain.i18n.LocalAppStrings
import com.medpulse.app.domain.i18n.stringsFor
import com.medpulse.app.domain.model.MedicineInfo
import com.medpulse.app.domain.model.SafetySeverity
import com.medpulse.app.notifications.NotificationHelper
import com.medpulse.app.ui.MedPulseViewModel
import com.medpulse.app.ui.auth.AuthScreen
import com.medpulse.app.ui.components.AddEditMedicineSheet
import com.medpulse.app.ui.components.AddEditProfileDialog
import com.medpulse.app.ui.components.ProfileSwitcherBar
import com.medpulse.app.ui.maps.NearbyCareMapScreen
import com.medpulse.app.ui.scanner.TabletScannerDialog
import com.medpulse.app.ui.screens.EncyclopediaScreen
import com.medpulse.app.ui.screens.HistoryFamilyScreen
import com.medpulse.app.ui.screens.SafetyRefillsScreen
import com.medpulse.app.ui.screens.TodayScheduleScreen
import com.medpulse.app.ui.theme.MedPulseTheme
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val viewModel: MedPulseViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MedPulseTheme {
                MedPulseApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedPulseApp(viewModel: MedPulseViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val selectedProfileId by viewModel.selectedProfileId.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val dailyDoses by viewModel.dailyDoses.collectAsStateWithLifecycle()
    val adherenceSummary by viewModel.adherenceSummary.collectAsStateWithLifecycle()
    val encyclopediaMeds by viewModel.filteredEncyclopedia.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val safetyAlerts by viewModel.safetyAlerts.collectAsStateWithLifecycle()
    val refillStatuses by viewModel.refillStatuses.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val strings = remember(selectedLanguage) { stringsFor(selectedLanguage) }
    val authSession by viewModel.authSession.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
    val lastFeedback by viewModel.lastFeedback.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }
    var showAddMedicineSheet by remember { mutableStateOf(false) }
    var prefilledMedicine by remember { mutableStateOf<MedicineInfo?>(null) }
    var prefilledCustomName by remember { mutableStateOf<String?>(null) }
    var prefilledDosageText by remember { mutableStateOf<String?>(null) }
    var editingSchedule by remember { mutableStateOf<ScheduledMedicineEntity?>(null) }
    var showTabletScanner by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    var showProfileDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<FamilyProfileEntity?>(null) }
    var inspectedEncyclopediaMed by remember { mutableStateOf<MedicineInfo?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            snackbarHostState.showSnackbar(
                if (granted) "Medication reminders enabled!"
                else "Notifications denied — you can enable them in Android Settings."
            )
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = viewModel.exportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    snackbarHostState.showSnackbar("Backup exported successfully")
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Export failed: ${err.message}")
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader().readText()
                    } ?: error("Could not read file")
                }.onSuccess { rawJson ->
                    viewModel.importBackupJson(rawJson)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar("Import failed: ${err.message}")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val safetyBadgeCount = safetyAlerts.count {
        it.severity == SafetySeverity.HIGH || it.severity == SafetySeverity.MODERATE
    } + refillStatuses.count { it.isLowStock }

    CompositionLocalProvider(LocalAppStrings provides strings) {
    if (authSession is AuthSession.LoggedOut) {
        AuthScreen(
            selectedLanguage = selectedLanguage,
            authError = authError,
            isBusy = authBusy,
            onOpenLanguagePicker = { showLanguageDialog = true },
            onClearError = { viewModel.clearAuthError() },
            onLogin = { identifier, pass -> viewModel.login(identifier, pass) },
            onRegister = { name, email, phone, pass -> viewModel.register(name, email, phone, pass) },
            onResetPassword = { identifier, newPass -> viewModel.resetPassword(identifier, newPass) }
        )
    } else {
    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = strings.appTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.appSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    actions = {
                        Surface(
                            onClick = { showLanguageDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = strings.chooseLanguage,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = selectedLanguage.shortBadge,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        FilledTonalIconButton(onClick = { showTabletScanner = true }) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = strings.scanTitle
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
                if (currentTab != 2) {
                    ProfileSwitcherBar(
                        profiles = profiles,
                        selectedProfileId = selectedProfileId,
                        onSelectProfile = { viewModel.selectProfile(it) },
                        onAddProfileClick = {
                            editingProfile = null
                            showProfileDialog = true
                        }
                    )
                }
            }
        },
        floatingActionButton = {
            if (currentTab == 0 || currentTab == 1) {
                FloatingActionButton(
                    onClick = {
                        prefilledMedicine = null
                        prefilledCustomName = null
                        prefilledDosageText = null
                        editingSchedule = null
                        showAddMedicineSheet = true
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add medicine")
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                    label = { Text(strings.tabToday, maxLines = 1) }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                    label = { Text(strings.tabMedicines, maxLines = 1) }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Default.LocalHospital, contentDescription = null) },
                    label = { Text(strings.tabNearby, maxLines = 1) }
                )
                NavigationBarItem(
                    selected = currentTab == 3,
                    onClick = { currentTab = 3 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (safetyBadgeCount > 0) {
                                    Badge { Text(safetyBadgeCount.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null)
                        }
                    },
                    label = { Text(strings.tabSafety, maxLines = 1) }
                )
                NavigationBarItem(
                    selected = currentTab == 4,
                    onClick = { currentTab = 4 },
                    icon = { Icon(Icons.Default.History, contentDescription = null) },
                    label = { Text(strings.tabFamily, maxLines = 1) }
                )
            }
        }
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        when (currentTab) {
            0 -> TodayScheduleScreen(
                selectedDate = selectedDate,
                dailyDoses = dailyDoses,
                safetyAlerts = safetyAlerts,
                refillStatuses = refillStatuses,
                onDateChange = { viewModel.selectDate(it) },
                onTakeDose = { viewModel.markDoseTaken(it) },
                onSnoozeDose = { viewModel.snoozeDose(it) },
                onSkipDose = { viewModel.markDoseSkipped(it) },
                onUndoDose = { viewModel.undoDoseStatus(it) },
                onEditSchedule = { sched ->
                    editingSchedule = sched
                    prefilledMedicine = null
                    showAddMedicineSheet = true
                },
                onDeleteSchedule = { viewModel.deleteSchedule(it) },
                onOpenEncyclopediaInfo = { medId ->
                    inspectedEncyclopediaMed = MedicineEncyclopedia.findById(medId)
                    currentTab = 1
                },
                onOpenSafetyTab = { currentTab = 3 },
                onAddMedicineClick = {
                    prefilledMedicine = null
                    prefilledCustomName = null
                    prefilledDosageText = null
                    editingSchedule = null
                    showAddMedicineSheet = true
                },
                modifier = contentModifier
            )

            1 -> EncyclopediaScreen(
                medicines = encyclopediaMeds,
                searchQuery = searchQuery,
                selectedCategory = selectedCategory,
                inspectedMedicine = inspectedEncyclopediaMed,
                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                onCategoryChange = { viewModel.setCategory(it) },
                onInspectMedicine = { inspectedEncyclopediaMed = it },
                onAddToSchedule = { med ->
                    prefilledMedicine = med
                    prefilledCustomName = null
                    prefilledDosageText = null
                    editingSchedule = null
                    showAddMedicineSheet = true
                },
                onScanTabletClick = { showTabletScanner = true },
                modifier = contentModifier
            )

            2 -> NearbyCareMapScreen(
                modifier = contentModifier
            )

            3 -> SafetyRefillsScreen(
                safetyAlerts = safetyAlerts,
                refillStatuses = refillStatuses,
                onRefillMedicine = { id, qty -> viewModel.refillSchedule(id, qty) },
                modifier = contentModifier
            )

            4 -> HistoryFamilyScreen(
                authSession = authSession,
                adherenceSummary = adherenceSummary,
                profiles = profiles,
                recentLogs = recentLogs,
                selectedLanguage = selectedLanguage,
                lastFeedback = lastFeedback,
                onSelectLanguage = { viewModel.setLanguage(it) },
                onSubmitFeedback = { rating, topic, comment ->
                    viewModel.submitFeedback(rating, topic, comment)
                },
                onLogout = { viewModel.logout() },
                onAddProfile = {
                    editingProfile = null
                    showProfileDialog = true
                },
                onEditProfile = { prof ->
                    editingProfile = prof
                    showProfileDialog = true
                },
                onDeleteProfile = { viewModel.deleteProfile(it) },
                onSendTestNotification = { viewModel.sendTestNotification() },
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onExportBackup = {
                    exportBackupLauncher.launch("mediconnect-backup-${LocalDate.now()}.json")
                },
                onImportBackup = {
                    importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                },
                modifier = contentModifier
            )
        }
    }
    }

    if (showAddMedicineSheet) {
        val defaultProfileId = selectedProfileId
            ?: profiles.firstOrNull()?.id
            ?: 1L

        AddEditMedicineSheet(
            profiles = profiles,
            defaultProfileId = defaultProfileId,
            initialEncyclopediaMed = prefilledMedicine,
            initialCustomName = prefilledCustomName,
            initialDosageText = prefilledDosageText,
            editingSchedule = editingSchedule,
            onOpenScanner = {
                showAddMedicineSheet = false
                showTabletScanner = true
            },
            onPreviewSafety = { profileId, editId, name, encId, ingredients, times ->
                viewModel.previewSafetyForCandidate(
                    profileId = profileId,
                    editingScheduleId = editId,
                    medicineName = name,
                    encyclopediaId = encId,
                    activeIngredientsCsv = ingredients,
                    reminderTimes = times
                )
            },
            onDismiss = {
                showAddMedicineSheet = false
                editingSchedule = null
                prefilledMedicine = null
                prefilledCustomName = null
                prefilledDosageText = null
            },
            onSave = { existingId, profileId, encId, name, ingredients, dosage, form, foodTiming, times, daysMask, total, remaining, perDose, threshold, notes, sound ->
                viewModel.saveSchedule(
                    existingId = existingId,
                    profileId = profileId,
                    encyclopediaId = encId,
                    medicineName = name,
                    activeIngredientsCsv = ingredients,
                    dosageText = dosage,
                    form = form,
                    foodTiming = foodTiming,
                    reminderTimes = times,
                    daysOfWeekMask = daysMask,
                    totalPills = total,
                    remainingPills = remaining,
                    pillsPerDose = perDose,
                    refillThresholdDays = threshold,
                    notes = notes,
                    soundEnabled = sound
                )
                showAddMedicineSheet = false
                editingSchedule = null
                prefilledMedicine = null
                prefilledCustomName = null
                prefilledDosageText = null
            }
        )
    }

    if (showTabletScanner) {
        TabletScannerDialog(
            onDismiss = { showTabletScanner = false },
            onInspectMedicine = { med ->
                showTabletScanner = false
                inspectedEncyclopediaMed = med
                currentTab = 1
            },
            onUseMatchedMedicine = { med, detectedDosage ->
                showTabletScanner = false
                prefilledMedicine = med
                prefilledCustomName = null
                prefilledDosageText = detectedDosage
                editingSchedule = null
                showAddMedicineSheet = true
            },
            onUseCustomScan = { customName, detectedDosage ->
                showTabletScanner = false
                prefilledMedicine = null
                prefilledCustomName = customName
                prefilledDosageText = detectedDosage
                editingSchedule = null
                showAddMedicineSheet = true
            }
        )
    }

    if (showProfileDialog) {
        AddEditProfileDialog(
            editingProfile = editingProfile,
            onDismiss = {
                showProfileDialog = false
                editingProfile = null
            },
            onSave = { profile ->
                viewModel.saveProfile(profile)
                showProfileDialog = false
                editingProfile = null
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(strings.chooseLanguage, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.setLanguage(lang)
                                    showLanguageDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedLanguage == lang,
                                onClick = {
                                    viewModel.setLanguage(lang)
                                    showLanguageDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (lang != AppLanguage.ENGLISH) {
                                    Text(
                                        text = lang.englishName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (selectedLanguage == lang) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
    }
}
