package com.example.codereader

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale

/**
 * App-wide language setting (English or Simplified Chinese). The chosen locale is
 * applied to every activity through [BaseActivity], so layouts, dialogs and menus use
 * the selected language regardless of the system language.
 */
object LanguageManager {

    const val LANGUAGE_ENGLISH = "en"
    const val LANGUAGE_CHINESE = "zh-CN"

    private const val PREFS_NAME = "language_prefs"
    private const val KEY_LANGUAGE = "language"

    data class LanguageOption(
        val code: String,
        @param:StringRes val labelRes: Int,
    )

    private val options = listOf(
        LanguageOption(LANGUAGE_ENGLISH, R.string.language_english),
        LanguageOption(LANGUAGE_CHINESE, R.string.language_chinese),
    )

    fun getOptions(): List<LanguageOption> = options

    fun getLanguage(context: Context): String {
        val appContext = context.applicationContext ?: context
        val saved = appContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, LANGUAGE_ENGLISH)
        return options.firstOrNull { it.code == saved }?.code ?: LANGUAGE_ENGLISH
    }

    fun setLanguage(context: Context, code: String) {
        val appContext = context.applicationContext ?: context
        val safeCode = options.firstOrNull { it.code == code }?.code ?: LANGUAGE_ENGLISH
        appContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, safeCode)
            .apply()
    }

    fun localeFor(code: String): Locale = when (code) {
        LANGUAGE_CHINESE -> Locale.SIMPLIFIED_CHINESE
        else -> Locale.ENGLISH
    }

    /**
     * Returns a context whose configuration uses the saved app language.
     */
    fun wrapContext(context: Context): Context {
        val locale = localeFor(getLanguage(context))
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }
}
