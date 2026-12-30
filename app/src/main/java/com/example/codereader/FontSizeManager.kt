package com.example.codereader

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes

/**
 * App-wide text size setting. The chosen multiplier is combined with the system font
 * scale and applied to every activity through [BaseActivity], so all screens (reader,
 * problem list and the in-app Web Admin screen) scale together.
 */
object FontSizeManager {

    private const val PREFS_NAME = "font_size_prefs"
    private const val KEY_INDEX = "font_size_index"
    const val DEFAULT_INDEX = 1

    data class FontSizeOption(
        val scale: Float,
        @param:StringRes val labelRes: Int,
    )

    private val options = listOf(
        FontSizeOption(0.85f, R.string.font_size_small),
        FontSizeOption(1.0f, R.string.font_size_default),
        FontSizeOption(1.2f, R.string.font_size_large),
        FontSizeOption(1.4f, R.string.font_size_extra_large),
    )

    fun getOptions(): List<FontSizeOption> = options

    fun getIndex(context: Context): Int {
        val appContext = context.applicationContext ?: context
        val saved = appContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_INDEX, DEFAULT_INDEX)
        return saved.coerceIn(0, options.lastIndex)
    }

    fun setIndex(context: Context, index: Int) {
        val appContext = context.applicationContext ?: context
        val safeIndex = index.coerceIn(0, options.lastIndex)
        appContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_INDEX, safeIndex)
            .apply()
    }

    fun scale(context: Context): Float = options[getIndex(context)].scale

    /**
     * Returns a context whose configuration uses the system font scale multiplied by
     * the selected app font scale.
     */
    fun wrapContext(context: Context): Context {
        val baseScale = context.resources.configuration.fontScale
        val config = Configuration(context.resources.configuration)
        config.fontScale = baseScale * scale(context)
        return context.createConfigurationContext(config)
    }
}
