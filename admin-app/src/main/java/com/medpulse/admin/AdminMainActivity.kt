package com.medpulse.admin

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val ADMIN_EMAIL = "navaneeth.j1456@gmail.com"
private const val WEB_PORTAL_URL = "https://mediconnect-care-1456.web.app"
private const val DOWNLOAD_PAGE_URL = "https://mediconnect-care-1456.web.app/download"

data class AdminUserRecord(
    val userId: String,
    val fullName: String,
    val email: String,
    val phone: String,
    val createdAtEpochMs: Long,
    val lastLoginAtEpochMs: Long
)

data class AdminFeedbackRecord(
    val id: String,
    val userId: String,
    val userName: String,
    val userEmail: String,
    val rating: Int,
    val topic: String,
    val comment: String,
    val appVersion: String,
    val submittedAtEpochMs: Long
)

class AdminMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val darkTheme = isSystemInDarkTheme()
            val colors = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                    if (darkTheme) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
                }
                darkTheme -> darkColorScheme(primary = Color(0xFF4FD1D5))
                else -> lightColorScheme(primary = Color(0xFF0D7377))
            }
            MaterialTheme(colorScheme = colors) {
                MediConnectAdminRoot()
            }
        }
    }
}

@Composable
private fun MediConnectAdminRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isEmailVerified by remember { mutableStateOf(currentUser?.isEmailVerified == true) }

    DisposableEffect(Unit) {
        val auth = Firebase.auth
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { fbAuth ->
            currentUser = fbAuth.currentUser
            isEmailVerified = fbAuth.currentUser?.isEmailVerified == true
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    when {
        user == null -> AdminAuthScreen(
            onAuthenticated = { fbUser ->
                currentUser = fbUser
                isEmailVerified = fbUser.isEmailVerified
            }
        )
        !isEmailVerified || !user.email.equals(ADMIN_EMAIL, ignoreCase = true) -> AdminVerificationGate(
            user = user,
            onVerified = {
                currentUser = Firebase.auth.currentUser
                isEmailVerified = Firebase.auth.currentUser?.isEmailVerified == true
            },
            onSignOut = {
                Firebase.auth.signOut()
            }
        )
        else -> AdminDashboardScreen(
            adminUser = user,
            onSignOut = { Firebase.auth.signOut() }
        )
    }
}

@Composable
private fun AdminAuthScreen(
    onAuthenticated: (FirebaseUser) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableIntStateOf(0) } // 0 = Sign In, 1 = Create Admin Account
    var email by remember { mutableStateOf(ADMIN_EMAIL) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    var showForgotDialog by remember { mutableStateOf(false) }
    var forgotEmail by remember { mutableStateOf(ADMIN_EMAIL) }
    var forgotBusy by remember { mutableStateOf(false) }
    var forgotError by remember { mutableStateOf<String?>(null) }

    // Complete pending OAuth sign-in if the Activity was recreated during Google Custom Tab flow.
    LaunchedEffect(Unit) {
        val pending = Firebase.auth.pendingAuthResult
        if (pending != null) {
            busy = true
            runCatching { pending.awaitTask() }
                .onSuccess { res ->
                    res.user?.let(onAuthenticated)
                }
                .onFailure { err ->
                    errorMsg = err.message ?: "Google sign-in failed."
                }
            busy = false
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.AdminPanelSettings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "MediConnect Admin",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "View all registered User IDs, Names, Ratings, Feedback & App Hosting",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(18.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == 0,
                    onClick = { mode = 0; errorMsg = null; infoMsg = null },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) { Text("Sign In") }
                SegmentedButton(
                    selected = mode == 1,
                    onClick = { mode = 1; errorMsg = null; infoMsg = null },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) { Text("First-Time Setup") }
            }

            Spacer(Modifier.height(14.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (errorMsg != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (infoMsg != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = infoMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                busy = true
                                errorMsg = null
                                infoMsg = null
                                runCatching {
                                    signInWithGoogleGmail(context)
                                }.onSuccess { user ->
                                    onAuthenticated(user)
                                }.onFailure { err ->
                                    if (err !is GoogleSignInCancelledException) {
                                        errorMsg = err.message ?: "Google sign-in failed."
                                    }
                                }
                                busy = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Continue with Google (Gmail)")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f))
                        Text(
                            text = "or use email & password",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(modifier = Modifier.weight(1f))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Admin Email") },
                        leadingIcon = { Icon(Icons.Default.Email, null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        leadingIcon = { Icon(Icons.Default.Lock, null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    null
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                forgotEmail = email.trim().ifBlank { ADMIN_EMAIL }
                                forgotError = null
                                showForgotDialog = true
                            },
                            enabled = !busy
                        ) {
                            Text("Forgot Password?")
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                errorMsg = null
                                infoMsg = null
                                runCatching {
                                    val cleanEmail = email.trim()
                                    val res = if (mode == 0) {
                                        Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).awaitTask()
                                    } else {
                                        Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).awaitTask()
                                    }
                                    val u = res.user ?: error("No user returned")
                                    if (!u.isEmailVerified) {
                                        runCatching { u.sendEmailVerification().awaitTask() }
                                    }
                                    onAuthenticated(u)
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Authentication failed"
                                }
                                busy = false
                            }
                        },
                        enabled = !busy && email.isNotBlank() && password.length >= 6,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (mode == 0) "Sign In" else "Create Admin Account")
                        }
                    }
                }
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { if (!forgotBusy) showForgotDialog = false },
            title = { Text("Reset Admin Password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your admin Gmail/email address to receive a password reset link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = forgotEmail,
                        onValueChange = { forgotEmail = it; forgotError = null },
                        label = { Text("Admin Email") },
                        leadingIcon = { Icon(Icons.Default.Email, null) },
                        singleLine = true,
                        isError = forgotError != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (forgotError != null) {
                        Text(
                            text = forgotError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = forgotEmail.trim()
                        if (!clean.contains("@") || !clean.contains(".")) {
                            forgotError = "Enter a valid email address."
                            return@Button
                        }
                        scope.launch {
                            forgotBusy = true
                            forgotError = null
                            runCatching {
                                Firebase.auth.sendPasswordResetEmail(clean).awaitTask()
                            }.onSuccess {
                                showForgotDialog = false
                                errorMsg = null
                                infoMsg = "Password reset link sent to $clean. Check your Gmail inbox or spam folder."
                            }.onFailure { err ->
                                forgotError = err.message ?: "Could not send password reset email."
                            }
                            forgotBusy = false
                        }
                    },
                    enabled = !forgotBusy && forgotEmail.isNotBlank()
                ) {
                    if (forgotBusy) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Send Reset Link")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotDialog = false },
                    enabled = !forgotBusy
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun AdminVerificationGate(
    user: FirebaseUser,
    onVerified: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var statusText by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val wrongEmail = !user.email.equals(ADMIN_EMAIL, ignoreCase = true)

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.MarkEmailRead,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(60.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = if (wrongEmail) "Admin Email Required" else "Verify Your Admin Email",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (wrongEmail) {
                    "Signed in as ${user.email}. Please sign in with $ADMIN_EMAIL to access Firestore Admin data."
                } else {
                    "To unlock Firestore read access, tap 'Send Verification Email', click the link sent to $ADMIN_EMAIL, then tap 'I Have Verified'."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (statusText != null) {
                Spacer(Modifier.height(10.dp))
                Text(statusText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            Spacer(Modifier.height(18.dp))

            if (!wrongEmail) {
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            runCatching {
                                user.reload().awaitTask()
                                user.getIdToken(true).awaitTask()
                            }.onSuccess {
                                if (Firebase.auth.currentUser?.isEmailVerified == true) {
                                    onVerified()
                                } else {
                                    statusText = "Not verified yet—check your Gmail inbox/spam and click the link."
                                }
                            }.onFailure {
                                statusText = it.message
                            }
                            busy = false
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("I Have Verified — Refresh")
                }

                Spacer(Modifier.height(8.dp))

                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            runCatching { user.sendEmailVerification().awaitTask() }
                                .onSuccess { statusText = "Verification email sent to ${user.email}." }
                                .onFailure { statusText = it.message }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Send Verification Email")
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(WEB_PORTAL_URL))
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.OpenInBrowser, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Web Admin Portal (Google Sign-In)")
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                Text("Sign Out")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminDashboardScreen(
    adminUser: FirebaseUser,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableIntStateOf(0) } // 0=Feedback, 1=Users, 2=Hosting
    var searchQuery by remember { mutableStateOf("") }
    var ratingFilter by remember { mutableIntStateOf(0) } // 0=All, 1..5

    var users by remember { mutableStateOf<List<AdminUserRecord>>(emptyList()) }
    var feedbackList by remember { mutableStateOf<List<AdminFeedbackRecord>>(emptyList()) }
    var firestoreError by remember { mutableStateOf<String?>(null) }

    var apkUrl by remember { mutableStateOf("") }
    var versionName by remember { mutableStateOf("1.0.0") }
    var releaseNotes by remember { mutableStateOf("Camera tablet scanner, 5 languages, nearby hospital map, reminders") }

    DisposableEffect(adminUser.uid) {
        val db = Firebase.firestore
        val usersReg = db.collection("users")
            .orderBy("createdAtEpochMs", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    firestoreError = err.message
                    return@addSnapshotListener
                }
                if (snap != null) {
                    users = snap.documents.map { d ->
                        AdminUserRecord(
                            userId = d.getString("userId") ?: d.id,
                            fullName = d.getString("fullName") ?: "Unknown",
                            email = d.getString("email") ?: "",
                            phone = d.getString("phone") ?: "",
                            createdAtEpochMs = d.getLong("createdAtEpochMs") ?: 0L,
                            lastLoginAtEpochMs = d.getLong("lastLoginAtEpochMs") ?: 0L
                        )
                    }
                }
            }

        val fbReg = db.collection("feedback")
            .orderBy("submittedAtEpochMs", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    firestoreError = err.message
                    return@addSnapshotListener
                }
                if (snap != null) {
                    feedbackList = snap.documents.map { d ->
                        AdminFeedbackRecord(
                            id = d.id,
                            userId = d.getString("userId") ?: "",
                            userName = d.getString("userName") ?: "User",
                            userEmail = d.getString("userEmail") ?: "",
                            rating = (d.getLong("rating") ?: 0L).toInt(),
                            topic = d.getString("topic") ?: "General",
                            comment = d.getString("comment") ?: "",
                            appVersion = d.getString("appVersion") ?: "1.0.0",
                            submittedAtEpochMs = d.getLong("submittedAtEpochMs") ?: 0L
                        )
                    }
                }
            }

        onDispose {
            usersReg.remove()
            fbReg.remove()
        }
    }

    LaunchedEffect(Unit) {
        runCatching {
            val snap = Firebase.firestore.collection("config").document("appRelease").get().awaitTask()
            if (snap.exists()) {
                apkUrl = snap.getString("apkUrl").orEmpty()
                versionName = snap.getString("versionName")?.ifBlank { "1.0.0" } ?: "1.0.0"
                releaseNotes = snap.getString("releaseNotes").orEmpty()
            }
        }
    }

    val avgRating = if (feedbackList.isEmpty()) "—" else {
        String.format(Locale.US, "%.1f ★", feedbackList.map { it.rating }.average())
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("MediConnect Admin", fontWeight = FontWeight.Bold)
                        Text(
                            text = "${users.size} users • ${feedbackList.size} reviews ($avgRating)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(WEB_PORTAL_URL))
                        runCatching { context.startActivity(intent) }
                    }) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = "Open Web Portal")
                    }
                    IconButton(onClick = onSignOut) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign out")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == 0,
                    onClick = { currentTab = 0 },
                    icon = { Icon(Icons.Default.Star, null) },
                    label = { Text("Feedback") }
                )
                NavigationBarItem(
                    selected = currentTab == 1,
                    onClick = { currentTab = 1 },
                    icon = { Icon(Icons.Default.Groups, null) },
                    label = { Text("Users") }
                )
                NavigationBarItem(
                    selected = currentTab == 2,
                    onClick = { currentTab = 2 },
                    icon = { Icon(Icons.Default.CloudUpload, null) },
                    label = { Text("Hosting") }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (firestoreError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = firestoreError!!,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (currentTab != 2) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search by User ID, Name, Email, or Comment") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            when (currentTab) {
                0 -> {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = ratingFilter == 0,
                            onClick = { ratingFilter = 0 },
                            label = { Text("All (${feedbackList.size})") }
                        )
                        (5 downTo 1).forEach { stars ->
                            FilterChip(
                                selected = ratingFilter == stars,
                                onClick = { ratingFilter = if (ratingFilter == stars) 0 else stars },
                                label = { Text("${stars}★ (${feedbackList.count { it.rating == stars }})") }
                            )
                        }
                    }

                    val filtered = feedbackList.filter { fb ->
                        val matchesRating = ratingFilter == 0 || fb.rating == ratingFilter
                        val q = searchQuery.trim().lowercase()
                        val matchesQuery = q.isEmpty() ||
                            fb.userId.lowercase().contains(q) ||
                            fb.userName.lowercase().contains(q) ||
                            fb.userEmail.lowercase().contains(q) ||
                            fb.topic.lowercase().contains(q) ||
                            fb.comment.lowercase().contains(q)
                        matchesRating && matchesQuery
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (filtered.isEmpty()) {
                            item {
                                Text(
                                    "No feedback entries found yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { fb ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${"★".repeat(fb.rating)}${"☆".repeat((5 - fb.rating).coerceAtLeast(0))} (${fb.rating}/5)",
                                                color = Color(0xFFD97706),
                                                fontWeight = FontWeight.Bold
                                            )
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = fb.topic,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = fb.userName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "User ID: ${fb.userId}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = {
                                                    copyToClipboard(context, "User ID", fb.userId)
                                                    scope.launch { snackbarHostState.showSnackbar("Copied User ID") }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, null, Modifier.size(14.dp))
                                            }
                                        }
                                        if (fb.comment.isNotBlank()) {
                                            Text(fb.comment, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${formatTimestamp(fb.submittedAtEpochMs)} • v${fb.appVersion}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            IconButton(onClick = {
                                                scope.launch {
                                                    runCatching {
                                                        Firebase.firestore.collection("feedback").document(fb.id).delete().awaitTask()
                                                    }
                                                }
                                            }) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Delete",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val q = searchQuery.trim().lowercase()
                    val filteredUsers = users.filter { u ->
                        q.isEmpty() ||
                            u.userId.lowercase().contains(q) ||
                            u.fullName.lowercase().contains(q) ||
                            u.email.lowercase().contains(q) ||
                            u.phone.lowercase().contains(q)
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (filteredUsers.isEmpty()) {
                            item {
                                Text(
                                    "No registered users found yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            items(filteredUsers, key = { it.userId }) { u ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = u.fullName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text("${u.email} • ${u.phone}", style = MaterialTheme.typography.bodySmall)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "ID: ${u.userId}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontFamily = FontFamily.Monospace,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(
                                                onClick = {
                                                    copyToClipboard(context, "User ID", u.userId)
                                                    scope.launch { snackbarHostState.showSnackbar("Copied User ID") }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, null, Modifier.size(14.dp))
                                            }
                                        }
                                        Text(
                                            text = "Joined: ${formatTimestamp(u.createdAtEpochMs)} • Last login: ${formatTimestamp(u.lastLoginAtEpochMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "App Hosting & APK Distribution",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Paste your hosted MediConnect-v1.0.0-release.apk link (GitHub Releases, Google Drive, or Firebase App Distribution) so your live download page serves it:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = apkUrl,
                            onValueChange = { apkUrl = it },
                            label = { Text("APK Direct Download URL") },
                            placeholder = { Text("https://github.com/.../MediConnect-v1.0.0-release.apk") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = versionName,
                            onValueChange = { versionName = it },
                            label = { Text("App Version") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = releaseNotes,
                            onValueChange = { releaseNotes = it },
                            label = { Text("Release Notes") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        Firebase.firestore.collection("config").document("appRelease")
                                            .set(
                                                hashMapOf(
                                                    "apkUrl" to apkUrl.trim(),
                                                    "versionName" to versionName.trim().ifBlank { "1.0.0" },
                                                    "releaseNotes" to releaseNotes.trim(),
                                                    "updatedAtEpochMs" to System.currentTimeMillis()
                                                )
                                            ).awaitTask()
                                    }.onSuccess {
                                        snackbarHostState.showSnackbar("Download page updated!")
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar("Failed: ${err.message}")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Publish Download Link")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val i = Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_PAGE_URL))
                                    runCatching { context.startActivity(i) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open Download Page")
                            }
                            FilledTonalButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Download MediConnect App: $DOWNLOAD_PAGE_URL")
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, "Share Link")) }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share Link")
                            }
                        }
                    }
                }
            }
        }
    }
}

private class GoogleSignInCancelledException : Exception("Google sign-in was cancelled.")

private suspend fun signInWithGoogleGmail(context: Context): FirebaseUser {
    val activity = context.findActivity()
        ?: error("Could not find active screen to launch Google sign-in.")
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    val webClientId = if (resId != 0) context.getString(resId).trim() else ""

    if (webClientId.isNotBlank()) {
        try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(false)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = CredentialManager.create(context).getCredential(activity, request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCred = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = Firebase.auth.signInWithCredential(firebaseCred).awaitTask()
                return authResult.user ?: error("Google sign-in returned no user.")
            }
        } catch (cancelled: GetCredentialCancellationException) {
            throw GoogleSignInCancelledException()
        } catch (_: GetCredentialException) {
            // Fall through to Firebase Web OAuth Custom Tab flow if Credential Manager has no saved account/provider.
        }
    }

    val provider = OAuthProvider.newBuilder("google.com")
        .addCustomParameter("login_hint", ADMIN_EMAIL)
        .addCustomParameter("prompt", "select_account")
        .build()
    val authResult = Firebase.auth
        .startActivityForSignInWithProvider(activity, provider)
        .awaitTask()
    return authResult.user ?: error("Google sign-in returned no user.")
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "—"
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
}

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { if (cont.isActive) cont.resume(it) }
    addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
