package com.example.codereader

import android.content.Context
import androidx.annotation.StringRes

object ThemeManager {

    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    const val THEME_MORI_SOFT = "mori_soft"
    const val THEME_MORI_FOREST = "mori_forest"

    private const val PREFS_NAME = "theme_prefs"
    private const val KEY_THEME = "theme"

    data class ThemeOption(
        val id: String,
        @param:StringRes val labelRes: Int,
        val styleRes: Int,
    )

    private val options = listOf(
        ThemeOption(THEME_LIGHT, R.string.theme_light, R.style.Theme_CodeReader),
        ThemeOption(THEME_DARK, R.string.theme_dark, R.style.Theme_CodeReader_Dark),
        ThemeOption(
            THEME_MORI_SOFT,
            R.string.theme_mori_soft,
            R.style.Theme_CodeReader_MoriSoft,
        ),
        ThemeOption(
            THEME_MORI_FOREST,
            R.string.theme_mori_forest,
            R.style.Theme_CodeReader_MoriForest,
        ),
    )

    fun getOptions(): List<ThemeOption> = options

    fun getTheme(context: Context): String {
        val saved = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_THEME, THEME_LIGHT)
        return if (options.any { it.id == saved }) saved!! else THEME_LIGHT
    }

    fun setTheme(context: Context, themeId: String) {
        val validId = options.firstOrNull { it.id == themeId }?.id ?: THEME_LIGHT
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME, validId)
            .apply()
    }

    fun indexOf(themeId: String): Int =
        options.indexOfFirst { it.id == themeId }.coerceAtLeast(0)

    fun isDarkTheme(context: Context): Boolean = getTheme(context) == THEME_DARK

    fun applyTheme(context: Context) {
        val themeId = getTheme(context)
        val styleRes = options.firstOrNull { it.id == themeId }?.styleRes
            ?: R.style.Theme_CodeReader
        context.setTheme(styleRes)
    }
}
