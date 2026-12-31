package com.example.codereader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

/**
 * Base activity that applies the saved app language and font size to everything
 * inflated with the activity context (layouts, dialogs and menus), and gates access to
 * every screen with the phone's biometric or device credential lock.
 */
abstract class BaseActivity : AppCompatActivity() {

    private var lockOverlay: View? = null
    private var authenticating = false

    private val biometricPrompt: BiometricPrompt by lazy {
        BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult,
                ) {
                    authenticating = false
                    unlockedInProcess = true
                    hideLockOverlay()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authenticating = false
                    if (unlockedInProcess || isFinishing || isDestroyed) {
                        return
                    }
                    val canceled = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    if (!canceled) {
                        Toast.makeText(this@BaseActivity, errString, Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onAuthenticationFailed() {
                    // The prompt stays visible so the user can retry.
                }
            },
        )
    }

    override fun attachBaseContext(newBase: Context) {
        val localized = LanguageManager.wrapContext(newBase)
        super.attachBaseContext(FontSizeManager.wrapContext(localized))
    }

    override fun onStart() {
        super.onStart()
        startedActivityCount++
        backgroundLockHandler.removeCallbacks(backgroundLockRunnable)
        if (!AppLockManager.isEnabled(this)) {
            unlockedInProcess = true
            hideLockOverlay()
        } else if (!unlockedInProcess) {
            showLockOverlay()
            window.decorView.post {
                if (!unlockedInProcess && !authenticating && !isFinishing && !isDestroyed &&
                    AppLockManager.isEnabled(this@BaseActivity)
                ) {
                    promptUnlock()
                }
            }
        } else {
            hideLockOverlay()
        }
    }

    override fun onStop() {
        authenticating = false
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
        if (!isChangingConfigurations && startedActivityCount == 0) {
            backgroundLockHandler.removeCallbacks(backgroundLockRunnable)
            backgroundLockHandler.postDelayed(backgroundLockRunnable, BACKGROUND_LOCK_DELAY_MS)
        }
        super.onStop()
    }

    private fun showLockOverlay() {
        val contentRoot = findViewById<ViewGroup>(android.R.id.content) ?: return
        val existing = lockOverlay
        if (existing != null) {
            for (i in 0 until contentRoot.childCount) {
                val child = contentRoot.getChildAt(i)
                if (child !== existing) {
                    child.visibility = View.INVISIBLE
                }
            }
            existing.visibility = View.VISIBLE
            return
        }
        val overlay = layoutInflater.inflate(R.layout.view_app_lock, contentRoot, false)
        overlay.findViewById<Button>(R.id.appLockUnlockButton).setOnClickListener {
            promptUnlock()
        }
        for (i in 0 until contentRoot.childCount) {
            contentRoot.getChildAt(i).visibility = View.INVISIBLE
        }
        contentRoot.addView(
            overlay,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        applyEdgeToEdgeInsets(root = overlay, header = overlay)
        lockOverlay = overlay
    }

    private fun hideLockOverlay() {
        val overlay = lockOverlay ?: return
        overlay.visibility = View.GONE
        val contentRoot = findViewById<ViewGroup>(android.R.id.content) ?: return
        for (i in 0 until contentRoot.childCount) {
            val child = contentRoot.getChildAt(i)
            if (child !== overlay) {
                child.visibility = View.VISIBLE
            }
        }
    }

    private fun promptUnlock() {
        if (unlockedInProcess || authenticating) {
            return
        }
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(authenticators) !=
            BiometricManager.BIOMETRIC_SUCCESS
        ) {
            Toast.makeText(this, R.string.app_lock_no_credentials, Toast.LENGTH_LONG).show()
            return
        }
        authenticating = true
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.app_lock_title))
            .setSubtitle(getString(R.string.app_lock_prompt_subtitle))
            .setAllowedAuthenticators(authenticators)
            .build()
        try {
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Exception) {
            authenticating = false
            Toast.makeText(this, R.string.app_lock_no_credentials, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val BACKGROUND_LOCK_DELAY_MS = 700L
        private var startedActivityCount = 0
        private var unlockedInProcess = false
        private val backgroundLockHandler = Handler(Looper.getMainLooper())
        private val backgroundLockRunnable = Runnable {
            if (startedActivityCount == 0) {
                unlockedInProcess = false
            }
        }
    }
}
