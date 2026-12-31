package com.example.codereader

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Bundle
import android.view.Surface
import android.view.TextureView
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.MediaController
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.WindowInsetsControllerCompat
import java.io.File

/**
 * Full-screen video player opened by double-tapping a video bubble on the phone.
 * Supports pinching to zoom and dragging to pan while playback keeps running.
 */
class VideoPlayerActivity : BaseActivity(), MediaController.MediaPlayerControl {

    private var zoomVideoView: ZoomTextureView? = null
    private var mediaPlayer: MediaPlayer? = null
    private var videoSurface: Surface? = null
    private var mediaController: MediaController? = null
    private var videoFile: File? = null
    private var pendingPosition = 0
    private var playerPrepared = false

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

        val video = findViewById<ZoomTextureView>(R.id.videoPlayerTexture)
        zoomVideoView = video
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
        videoFile = file

        val mediaController = MediaController(this)
        mediaController.setMediaPlayer(this)
        mediaController.setAnchorView(video)
        this.mediaController = mediaController
        video.onTap = { toggleMediaControls() }
        video.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(
                surfaceTexture: SurfaceTexture,
                width: Int,
                height: Int,
            ) {
                preparePlayer(surfaceTexture)
            }

            override fun onSurfaceTextureSizeChanged(
                surfaceTexture: SurfaceTexture,
                width: Int,
                height: Int,
            ) {
                // ZoomTextureView handles its own size changes.
            }

            override fun onSurfaceTextureDestroyed(surfaceTexture: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }

            override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) {
            }
        }
        if (video.isAvailable) {
            video.surfaceTexture?.let { preparePlayer(it) }
        }
        video.requestFocus()
    }

    private fun preparePlayer(surfaceTexture: SurfaceTexture) {
        val file = videoFile ?: return
        releasePlayer()
        val player = MediaPlayer()
        mediaPlayer = player
        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            player.isLooping = true
            val surface = Surface(surfaceTexture)
            videoSurface = surface
            player.setSurface(surface)
            player.setDataSource(file.absolutePath)
            player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT)
            player.setOnVideoSizeChangedListener { _, width, height ->
                zoomVideoView?.setVideoSize(width, height)
            }
            player.setOnPreparedListener { preparedPlayer ->
                if (preparedPlayer !== mediaPlayer) {
                    return@setOnPreparedListener
                }
                zoomVideoView?.setVideoSize(
                    preparedPlayer.videoWidth,
                    preparedPlayer.videoHeight,
                )
                playerPrepared = true
                if (pendingPosition > 0) {
                    preparedPlayer.seekTo(pendingPosition)
                }
                preparedPlayer.start()
                mediaController?.show(0)
            }
            player.setOnErrorListener { failedPlayer, _, _ ->
                if (failedPlayer === mediaPlayer) {
                    Toast.makeText(this, R.string.video_play_failed, Toast.LENGTH_SHORT).show()
                    releasePlayer()
                }
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            releasePlayer()
            Toast.makeText(this, R.string.video_play_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun releasePlayer() {
        playerPrepared = false
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            runCatching { player.stop() }
            runCatching { player.setSurface(null) }
            player.release()
        }
        videoSurface?.release()
        videoSurface = null
    }

    private fun toggleMediaControls() {
        val controller = mediaController ?: return
        if (controller.isShowing) {
            controller.hide()
        } else {
            controller.show(0)
        }
    }

    private fun currentPosition(): Int {
        if (!playerPrepared) {
            return pendingPosition
        }
        return try {
            mediaPlayer?.currentPosition ?: pendingPosition
        } catch (e: IllegalStateException) {
            pendingPosition
        }
    }

    override fun onPause() {
        super.onPause()
        pendingPosition = currentPosition()
        if (playerPrepared) {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.pause()
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_POSITION, currentPosition())
    }

    override fun onDestroy() {
        releasePlayer()
        mediaController = null
        zoomVideoView = null
        super.onDestroy()
    }

    override fun start() {
        if (playerPrepared) {
            mediaPlayer?.start()
        }
    }

    override fun pause() {
        if (playerPrepared) {
            mediaPlayer?.pause()
        }
    }

    override fun getDuration(): Int {
        if (!playerPrepared) {
            return 0
        }
        return try {
            mediaPlayer?.duration ?: 0
        } catch (e: IllegalStateException) {
            0
        }
    }

    override fun getCurrentPosition(): Int {
        if (!playerPrepared) {
            return pendingPosition
        }
        return try {
            mediaPlayer?.currentPosition ?: 0
        } catch (e: IllegalStateException) {
            0
        }
    }

    override fun seekTo(pos: Int) {
        if (playerPrepared) {
            mediaPlayer?.seekTo(pos)
        } else {
            pendingPosition = pos
        }
    }

    override fun isPlaying(): Boolean {
        if (!playerPrepared) {
            return false
        }
        return try {
            mediaPlayer?.isPlaying == true
        } catch (e: IllegalStateException) {
            false
        }
    }

    override fun getBufferPercentage(): Int = if (playerPrepared) 100 else 0

    override fun canPause(): Boolean = true

    override fun canSeekBackward(): Boolean = true

    override fun canSeekForward(): Boolean = true

    override fun getAudioSessionId(): Int = mediaPlayer?.audioSessionId ?: 0

    companion object {
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_SENDER = "sender"
        private const val KEY_POSITION = "position"
    }
}
