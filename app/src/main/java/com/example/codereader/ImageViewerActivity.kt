package com.example.codereader

import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Full-screen image viewer opened by tapping an image bubble on the phone.
 * Supports pinch-to-zoom, double-tap zoom and drag-to-pan.
 */
class ImageViewerActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_image_viewer)
        applyEdgeToEdgeInsets(
            root = findViewById(R.id.viewerRoot),
            header = findViewById(R.id.viewerTopBar),
        )
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val imageView = findViewById<ZoomImageView>(R.id.viewerImage)
        val progress = findViewById<ProgressBar>(R.id.viewerProgress)
        val title = findViewById<TextView>(R.id.viewerTitle)
        findViewById<ImageButton>(R.id.viewerBackButton).setOnClickListener { finish() }

        val fileName = intent.getStringExtra(EXTRA_FILE_NAME)
        val sender = intent.getStringExtra(EXTRA_SENDER)
        if (!sender.isNullOrEmpty()) {
            title.text = getString(R.string.viewer_title_from, sender)
        } else {
            title.setText(R.string.image_message)
        }

        if (fileName.isNullOrEmpty()) {
            Toast.makeText(this, R.string.image_unavailable, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val appContext = applicationContext
        Thread {
            val bitmap = ClipMedia.decodeBitmap(appContext, fileName, VIEWER_MAX_DIMENSION)
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    return@runOnUiThread
                }
                progress.visibility = View.GONE
                if (bitmap == null) {
                    Toast.makeText(this, R.string.image_unavailable, Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    imageView.setImageBitmap(bitmap)
                }
            }
        }.start()
    }

    companion object {
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_SENDER = "sender"
        private const val VIEWER_MAX_DIMENSION = 3072
    }
}
