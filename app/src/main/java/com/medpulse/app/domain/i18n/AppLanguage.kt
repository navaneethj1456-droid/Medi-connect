package com.medpulse.app.domain.i18n

import android.content.Context

enum class AppLanguage(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val shortBadge: String
) {
    ENGLISH("en", "English", "English", "EN"),
    KANNADA("kn", "Kannada", "ಕನ್ನಡ", "ಕ"),
    HINDI("hi", "Hindi", "हिन्दी", "हि"),
    TAMIL("ta", "Tamil", "தமிழ்", "த"),
    TELUGU("te", "Telugu", "తెలుగు", "తె");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

object LanguagePreferences {
    private const val PREFS_NAME = "medpulse_settings"
    private const val KEY_LANGUAGE = "app_language_code"

    fun getLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.ENGLISH.code))
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.code)
            .apply()
    }
}
