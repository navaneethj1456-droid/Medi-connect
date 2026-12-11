package com.medpulse.app.data.auth

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import com.medpulse.app.data.local.MedPulseDatabase
import com.medpulse.app.data.local.UserAccountEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface AuthSession {
    data object LoggedOut : AuthSession
    data class Authenticated(
        val user: UserAccountEntity,
        val firebaseUid: String = ""
    ) : AuthSession
}

class AuthRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db = MedPulseDatabase.getInstance(appContext)
    private val userDao = db.userAccountDao()
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _session = MutableStateFlow<AuthSession>(AuthSession.LoggedOut)
    val session: StateFlow<AuthSession> = _session.asStateFlow()

    suspend fun restoreSession() {
        val fbUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val userId = prefs.getLong(KEY_USER_ID, -1L)
        val savedUid = prefs.getString(KEY_FIREBASE_UID, "").orEmpty()
        if (userId > 0L) {
            val user = userDao.getById(userId)
            if (user != null) {
                _session.value = AuthSession.Authenticated(
                    user = user,
                    firebaseUid = fbUser?.uid ?: savedUid
                )
                return
            }
        }
        if (fbUser != null) {
            val profile = fetchOrCreateLocalFromFirebase(fbUser.uid, fbUser.email.orEmpty(), fbUser.displayName.orEmpty())
            if (profile != null) {
                _session.value = AuthSession.Authenticated(profile, fbUser.uid)
                return
            }
        }
        _session.value = AuthSession.LoggedOut
    }

    suspend fun register(
        fullName: String,
        email: String,
        phone: String,
        password: String
    ): Result<UserAccountEntity> = runCatching {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanPhone = phone.trim()

        require(cleanName.length >= 2) { "Please enter your full name." }
        require(cleanEmail.contains("@") && cleanEmail.contains(".")) {
            "Please enter a valid email address."
        }
        require(cleanPhone.length >= 7) { "Please enter a valid phone number." }
        require(password.length >= 6) { "Password must be at least 6 characters." }

        val authResult = Firebase.auth
            .createUserWithEmailAndPassword(cleanEmail, password)
            .awaitTask()
        val fbUser = authResult.user ?: error("Firebase registration returned no user.")
        val uid = fbUser.uid
        val now = System.currentTimeMillis()

        // Sync user document to Cloud Firestore for Admin Portal
        val firestoreUser = hashMapOf(
            "userId" to uid,
            "fullName" to cleanName,
            "email" to cleanEmail,
            "phone" to cleanPhone,
            "createdAtEpochMs" to now,
            "lastLoginAtEpochMs" to now
        )
        Firebase.firestore
            .collection("users")
            .document(uid)
            .set(firestoreUser)
            .awaitTask()

        val saved = upsertLocalUser(
            fullName = cleanName,
            email = cleanEmail,
            phone = cleanPhone,
            password = password
        )

        val profiles = db.familyProfileDao().getAll()
        val defaultProfile = profiles.firstOrNull { it.isDefault }
        if (defaultProfile != null && defaultProfile.name == "Me") {
            db.familyProfileDao().update(defaultProfile.copy(name = cleanName.substringBefore(" ")))
        }

        prefs.edit()
            .putLong(KEY_USER_ID, saved.id)
            .putString(KEY_FIREBASE_UID, uid)
            .apply()
        _session.value = AuthSession.Authenticated(saved, uid)
        saved
    }

    suspend fun login(emailOrPhone: String, password: String): Result<UserAccountEntity> = runCatching {
        val identifier = emailOrPhone.trim()
        require(identifier.isNotEmpty()) { "Please enter your email or phone number." }
        require(password.isNotEmpty()) { "Please enter your password." }

        val resolvedEmail = if (identifier.contains("@")) {
            identifier.lowercase()
        } else {
            userDao.findByEmailOrPhone(identifier)?.email
                ?: throw IllegalArgumentException("Please sign in with your registered email address.")
        }

        val authResult = Firebase.auth
            .signInWithEmailAndPassword(resolvedEmail, password)
            .awaitTask()
        val fbUser = authResult.user ?: error("Firebase sign-in returned no user.")
        val uid = fbUser.uid
        val now = System.currentTimeMillis()

        val localUser = fetchOrCreateLocalFromFirebase(
            uid = uid,
            email = resolvedEmail,
            fallbackName = fbUser.displayName ?: resolvedEmail.substringBefore("@"),
            passwordForLocalCache = password
        ) ?: upsertLocalUser(
            fullName = resolvedEmail.substringBefore("@"),
            email = resolvedEmail,
            phone = "",
            password = password
        )

        // Update lastLoginAtEpochMs in Firestore (non-blocking if offline)
        runCatching {
            val docRef = Firebase.firestore.collection("users").document(uid)
            val snap = docRef.get().awaitTask()
            if (snap.exists()) {
                docRef.update("lastLoginAtEpochMs", now).awaitTask()
            } else {
                docRef.set(
                    hashMapOf(
                        "userId" to uid,
                        "fullName" to localUser.fullName,
                        "email" to localUser.email,
                        "phone" to localUser.phone,
                        "createdAtEpochMs" to localUser.createdAtEpochMs,
                        "lastLoginAtEpochMs" to now
                    ),
                    SetOptions.merge()
                ).awaitTask()
            }
        }

        prefs.edit()
            .putLong(KEY_USER_ID, localUser.id)
            .putString(KEY_FIREBASE_UID, uid)
            .apply()
        _session.value = AuthSession.Authenticated(localUser, uid)
        localUser
    }

    suspend fun resetPassword(emailOrPhone: String, newPassword: String): Result<Unit> = runCatching {
        val identifier = emailOrPhone.trim()
        require(identifier.isNotEmpty()) { "Enter your registered email address." }
        val email = if (identifier.contains("@")) {
            identifier.lowercase()
        } else {
            userDao.findByEmailOrPhone(identifier)?.email
                ?: throw IllegalArgumentException("Enter your registered email address to receive a reset link.")
        }
        Firebase.auth.sendPasswordResetEmail(email).awaitTask()
    }

    fun logout() {
        runCatching { Firebase.auth.signOut() }
        prefs.edit().remove(KEY_USER_ID).remove(KEY_FIREBASE_UID).apply()
        _session.value = AuthSession.LoggedOut
    }

    private suspend fun fetchOrCreateLocalFromFirebase(
        uid: String,
        email: String,
        fallbackName: String,
        passwordForLocalCache: String = ""
    ): UserAccountEntity? {
        val snap = runCatching {
            Firebase.firestore.collection("users").document(uid).get().awaitTask()
        }.getOrNull()

        val name = snap?.getString("fullName")?.takeIf { it.isNotBlank() }
            ?: fallbackName.ifBlank { email.substringBefore("@") }
        val phone = snap?.getString("phone").orEmpty()
        val resolvedEmail = snap?.getString("email")?.takeIf { it.isNotBlank() } ?: email
        if (resolvedEmail.isBlank()) return null

        return upsertLocalUser(
            fullName = name,
            email = resolvedEmail,
            phone = phone,
            password = passwordForLocalCache.ifBlank { uid }
        )
    }

    private suspend fun upsertLocalUser(
        fullName: String,
        email: String,
        phone: String,
        password: String
    ): UserAccountEntity {
        val existing = userDao.findByEmailOrPhone(email)
        val salt = PasswordHasher.generateSaltHex()
        val hash = PasswordHasher.hashPassword(password, salt)
        return if (existing == null) {
            val entity = UserAccountEntity(
                fullName = fullName,
                email = email,
                phone = phone,
                passwordHash = hash,
                salt = salt
            )
            val id = userDao.insert(entity)
            entity.copy(id = id)
        } else {
            val updated = existing.copy(
                fullName = fullName.ifBlank { existing.fullName },
                phone = phone.ifBlank { existing.phone },
                passwordHash = hash,
                salt = salt
            )
            userDao.update(updated)
            updated
        }
    }

    companion object {
        private const val PREFS_NAME = "medpulse_auth"
        private const val KEY_USER_ID = "logged_in_user_id"
        private const val KEY_FIREBASE_UID = "firebase_uid"
    }
}

suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exc ->
        if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
