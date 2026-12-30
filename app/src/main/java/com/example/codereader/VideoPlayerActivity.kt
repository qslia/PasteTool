package com.example.codereader

import android.os.Bundle
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.MediaController
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.core.view.WindowInsetsControllerCompat

/**
 * Full-screen video player opened by tapping a video bubble on the phone.
 */
class VideoPlayerActivity : BaseActivity() {

    private var videoView: VideoView? = null
    private var pendingPosition = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_player)
        applyEdgeToEdgeInsets(
            root = findViewById(R.id.videoPlayerRoot),
            header = findViewById(R.id.videoPlayerTopBar),
        )
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val video = findViewById<VideoView>(R.id.videoView)
        videoView = video
        val title = findViewById<TextView>(R.id.videoPlayerTitle)
        findViewById<ImageButton>(R.id.videoPlayerBackButton).setOnClickListener { finish() }

        pendingPosition = savedInstanceState?.getInt(KEY_POSITION, 0) ?: 0

        val fileName = intent.getStringExtra(EXTRA_FILE_NAME)
        val sender = intent.getStringExtra(EXTRA_SENDER)
        if (!sender.isNullOrEmpty()) {
            title.text = getString(R.string.viewer_title_from, sender)
        } else {
            title.setText(R.string.video_message)
        }

        if (fileName.isNullOrEmpty()) {
            Toast.makeText(this, R.string.video_unavailable, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val file = ClipMedia.fileFor(this, fileName)
        if (!file.exists()) {
            Toast.makeText(this, R.string.video_unavailable, Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val mediaController = MediaController(this)
        mediaController.setAnchorView(video)
        video.setMediaController(mediaController)
        video.setOnPreparedListener { player ->
            player.isLooping = false
            if (pendingPosition > 0) {
                video.seekTo(pendingPosition)
            }
            video.start()
        }
        video.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, R.string.video_play_failed, Toast.LENGTH_SHORT).show()
            true
        }
        video.setVideoPath(file.absolutePath)
        video.requestFocus()
    }

    override fun onPause() {
        super.onPause()
        videoView?.let { video ->
            pendingPosition = video.currentPosition
            if (video.isPlaying) {
                video.pause()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_POSITION, videoView?.currentPosition ?: pendingPosition)
    }

    override fun onDestroy() {
        videoView?.stopPlayback()
        videoView = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_SENDER = "sender"
        private const val KEY_POSITION = "position"
    }
}
