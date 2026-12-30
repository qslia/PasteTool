package com.example.codereader

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class WebAdminActivity : BaseActivity() {

    private lateinit var statusTextView: TextView
    private lateinit var urlTextView: TextView
    private lateinit var copyButton: Button
    private lateinit var toggleButton: Button
    private lateinit var errorTextView: TextView
    private var pendingStart = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            startWebService()
        }

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            pendingStart = false
            refreshUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_web_admin)
        applyEdgeToEdgeInsets(
            root = findViewById(R.id.webAdminRoot),
            header = findViewById(R.id.headerBar),
        )

        statusTextView = findViewById(R.id.statusTextView)
        urlTextView = findViewById(R.id.urlTextView)
        copyButton = findViewById(R.id.copyButton)
        toggleButton = findViewById(R.id.toggleButton)
        errorTextView = findViewById(R.id.errorTextView)

        findViewById<ImageButton>(R.id.backButton).setOnClickListener { finish() }
        copyButton.setOnClickListener {
            val url = WebAdminServerManager.currentUrl() ?: return@setOnClickListener
            val clipboard = getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText(getString(R.string.web_admin), url))
            Toast.makeText(this, R.string.web_admin_copied, Toast.LENGTH_SHORT).show()
        }
        toggleButton.setOnClickListener {
            if (WebAdminServerManager.isRunning()) {
                WebAdminService.stop(this)
            } else {
                startWithPermission()
            }
        }
        refreshUi()
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            stateReceiver,
            IntentFilter(WebAdminServerManager.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refreshUi()
    }

    override fun onStop() {
        unregisterReceiver(stateReceiver)
        super.onStop()
    }

    private fun startWithPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        startWebService()
    }

    private fun startWebService() {
        pendingStart = true
        WebAdminService.start(this)
        refreshUi()
    }

    private fun refreshUi() {
        val running = WebAdminServerManager.isRunning()
        val url = WebAdminServerManager.currentUrl()
        val error = WebAdminServerManager.lastError()

        statusTextView.setText(
            when {
                pendingStart && !running -> R.string.web_admin_starting
                running -> R.string.web_admin_running
                else -> R.string.web_admin_stopped
            }
        )
        if (running && !url.isNullOrEmpty()) {
            urlTextView.text = url
            urlTextView.visibility = View.VISIBLE
            copyButton.visibility = View.VISIBLE
        } else {
            urlTextView.visibility = View.GONE
            copyButton.visibility = View.GONE
        }
        toggleButton.setText(
            if (running) R.string.web_admin_stop else R.string.web_admin_start
        )
        if (!running && !pendingStart && !error.isNullOrEmpty()) {
            errorTextView.text = error
            errorTextView.visibility = View.VISIBLE
        } else {
            errorTextView.visibility = View.GONE
        }
    }
}
