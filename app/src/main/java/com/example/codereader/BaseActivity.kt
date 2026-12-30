package com.example.codereader

import android.content.Context
import androidx.appcompat.app.AppCompatActivity

/**
 * Base activity that applies the saved app language and font size to everything
 * inflated with the activity context (layouts, dialogs and menus).
 */
abstract class BaseActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        val localized = LanguageManager.wrapContext(newBase)
        super.attachBaseContext(FontSizeManager.wrapContext(localized))
    }
}
