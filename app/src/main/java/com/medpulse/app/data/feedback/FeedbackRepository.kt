package com.medpulse.app.data.feedback

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.medpulse.app.data.auth.awaitTask

data class UserFeedbackEntry(
    val rating: Int,
    val topic: String,
    val comment: String,
    val submittedAtMillis: Long
)

object FeedbackPreferences {
    private const val PREFS_NAME = "mediconnect_feedback"
    private const val KEY_RATING = "last_rating"
    private const val KEY_TOPIC = "last_topic"
    private const val KEY_COMMENT = "last_comment"
    private const val KEY_TIMESTAMP = "last_timestamp"

    fun getLastFeedback(context: Context): UserFeedbackEntry? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rating = prefs.getInt(KEY_RATING, 0)
        if (rating !in 1..5) return null
        return UserFeedbackEntry(
            rating = rating,
            topic = prefs.getString(KEY_TOPIC, "") ?: "",
            comment = prefs.getString(KEY_COMMENT, "") ?: "",
            submittedAtMillis = prefs.getLong(KEY_TIMESTAMP, 0L)
        )
    }

    fun saveFeedback(
        context: Context,
        rating: Int,
        topic: String,
        comment: String
    ): UserFeedbackEntry {
        val entry = UserFeedbackEntry(
            rating = rating.coerceIn(1, 5),
            topic = topic.trim(),
            comment = comment.trim(),
            submittedAtMillis = System.currentTimeMillis()
        )
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_RATING, entry.rating)
            .putString(KEY_TOPIC, entry.topic)
            .putString(KEY_COMMENT, entry.comment)
            .putLong(KEY_TIMESTAMP, entry.submittedAtMillis)
            .apply()
        return entry
    }

    suspend fun syncFeedbackToFirestore(
        entry: UserFeedbackEntry,
        userName: String,
        userEmail: String
    ): Result<Unit> = runCatching {
        val currentUser = Firebase.auth.currentUser
            ?: error("User must be signed in to sync feedback.")
        val payload = hashMapOf(
            "userId" to currentUser.uid,
            "userName" to userName.ifBlank { currentUser.email?.substringBefore("@") ?: "MediConnect User" },
            "userEmail" to userEmail.ifBlank { currentUser.email.orEmpty() },
            "rating" to entry.rating,
            "topic" to entry.topic.ifBlank { "General" },
            "comment" to entry.comment,
            "appVersion" to "1.0.0",
            "submittedAtEpochMs" to entry.submittedAtMillis
        )
        Firebase.firestore
            .collection("feedback")
            .add(payload)
            .awaitTask()
        Unit
    }
}
