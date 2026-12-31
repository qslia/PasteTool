package com.example.codereader

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Paste Tool as a chat-style clipboard bridge between the phone and a computer on the
 * same Wi-Fi network.
 *
 * Messages in the conversation are clips. Messages sent from the computer webpage appear
 * on the right with a Copy action that puts them on the phone clipboard; messages sent
 * from this phone appear on the left. The composer can send typed text or the current
 * phone clipboard.
 */
class MainActivity : BaseActivity() {

    private lateinit var dbHelper: ClipDbHelper
    private lateinit var headerTitle: TextView
    private lateinit var messageScrollView: ScrollView
    private lateinit var messageList: LinearLayout
    private lateinit var composerContainer: LinearLayout
    private lateinit var showComposerButton: ImageButton
    private lateinit var emptyTextView: TextView
    private lateinit var messageInput: EditText
    private lateinit var sendMessageButton: Button
    private lateinit var sendStatusTextView: TextView
    private var activeVideoView: VideoView? = null
    private var activeVideoContainer: FrameLayout? = null
    private var pendingVideoReveal: Runnable? = null
    private var allClips: List<Clip> = emptyList()
    private var renderedStartIndex = 0
    private var readyToLoadEarlier = false
    private var loadingEarlier = false
    private var skipNextResumeRefresh = false
    private var hasRenderedMessages = false
    private var composerVisible = true
    private var composerScrollAccumulator = 0
    private var lastComposerScrollY = 0
    private var suppressComposerAutoHide = false
    private var pendingScrollAnchor: ScrollAnchor? = null

    private data class ScrollAnchor(val clipId: Long, val offsetPx: Int)

    private data class VideoThumbnailCandidate(
        val imageView: ImageView,
        val fileName: String,
        val distancePx: Int,
    )

    private val timeFormatToday = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val timeFormatWithDate = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    private val statusHandler = Handler(Looper.getMainLooper())
    private val thumbnailHandler = Handler(Looper.getMainLooper())
    private val thumbnailExecutor = Executors.newSingleThreadExecutor()
    private val visibleVideoThumbnailRunnable = Runnable { loadVisibleVideoThumbnails() }
    private val hideStatusRunnable = Runnable { sendStatusTextView.visibility = View.GONE }

    private val dataChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshClips()
        }
    }

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                sendImageUri(uri)
            }
        }

    private val pickVideoLauncher =
        registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                sendVideoUri(uri)
            }
        }

    private val pickFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                sendFileUri(uri)
            }
        }

    private var pendingSaveClip: Clip? = null

    private val writeStoragePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val clip = pendingSaveClip
            pendingSaveClip = null
            if (granted && clip != null) {
                saveMediaToGallery(clip)
            } else if (!granted) {
                Toast.makeText(this, R.string.storage_permission_denied, Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.applyTheme(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        applyEdgeToEdgeInsets(
            root = findViewById(R.id.mainRoot),
            header = findViewById(R.id.headerBar),
            handleIme = true,
        )
        pendingScrollAnchor = if (savedInstanceState != null &&
            savedInstanceState.containsKey(STATE_SCROLL_ANCHOR_ID)
        ) {
            ScrollAnchor(
                savedInstanceState.getLong(STATE_SCROLL_ANCHOR_ID),
                savedInstanceState.getInt(STATE_SCROLL_ANCHOR_OFFSET),
            )
        } else {
            null
        }
        dbHelper = ClipDbHelper(this)

        headerTitle = findViewById(R.id.headerTitle)
        messageScrollView = findViewById(R.id.messageScrollView)
        messageList = findViewById(R.id.messageList)
        composerContainer = findViewById(R.id.composerContainer)
        showComposerButton = findViewById(R.id.showComposerButton)
        emptyTextView = findViewById(R.id.emptyTextView)
        messageInput = findViewById(R.id.messageInput)
        sendMessageButton = findViewById(R.id.sendMessageButton)
        sendStatusTextView = findViewById(R.id.sendStatusTextView)

        val webAdminButton = findViewById<ImageButton>(R.id.webAdminButton)
        val plusButton = findViewById<Button>(R.id.plusButton)
        val donateButton = findViewById<ImageButton>(R.id.donateButton)
        val settingsButton = findViewById<ImageButton>(R.id.settingsButton)

        webAdminButton.setOnClickListener {
            startActivity(Intent(this, WebAdminActivity::class.java))
        }
        donateButton.setOnClickListener { showDonateDialog() }
        settingsButton.setOnClickListener { showSettingsDialog() }
        sendMessageButton.setOnClickListener { sendTypedMessage() }
        plusButton.setOnClickListener { showAddMediaMenu(plusButton) }
        showComposerButton.setOnClickListener { showComposer(scrollToBottom = true) }
        messageScrollView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            maybeLoadEarlierMessages()
            scheduleVisibleVideoThumbnails()
            updateComposerForScroll(scrollY)
        }
        messageScrollView.post { lastComposerScrollY = messageScrollView.scrollY }
    }

    private fun updateComposerForScroll(scrollY: Int) {
        if (suppressComposerAutoHide) {
            lastComposerScrollY = scrollY
            composerScrollAccumulator = 0
            return
        }
        val contentHeight = messageScrollView.getChildAt(0)?.height ?: 0
        val maxScroll = maxOf(0, contentHeight - messageScrollView.height)
        if (maxScroll <= 0) {
            lastComposerScrollY = scrollY
            composerScrollAccumulator = 0
            return
        }
        val delta = scrollY - lastComposerScrollY
        lastComposerScrollY = scrollY
        if (delta == 0) {
            return
        }
        if ((delta > 0 && composerScrollAccumulator < 0) ||
            (delta < 0 && composerScrollAccumulator > 0)
        ) {
            composerScrollAccumulator = 0
        }
        composerScrollAccumulator += delta
        val density = resources.displayMetrics.density
        val scrollSlop = (COMPOSER_SCROLL_SLOP_DP * density).toInt()
        val distanceFromBottom = maxScroll - scrollY
        if (composerVisible) {
            val hideDistance = messageScrollView.height
            if (delta < 0 &&
                composerScrollAccumulator <= -scrollSlop &&
                distanceFromBottom > hideDistance
            ) {
                hideComposer()
            }
        } else {
            val showDistance = (COMPOSER_SHOW_DISTANCE_DP * density).toInt()
            if (distanceFromBottom <= showDistance) {
                showComposer(scrollToBottom = true)
            }
        }
    }

    private fun hideComposer() {
        if (!composerVisible) {
            return
        }
        composerVisible = false
        hideKeyboard()
        messageInput.clearFocus()
        lastComposerScrollY = messageScrollView.scrollY
        composerScrollAccumulator = 0
        composerContainer.animate().cancel()
        val slideOffset = if (composerContainer.height > 0) {
            composerContainer.height.toFloat()
        } else {
            72f * resources.displayMetrics.density
        }
        composerContainer.animate()
            .translationY(slideOffset)
            .setDuration(COMPOSER_ANIMATION_MS)
            .withEndAction {
                if (!composerVisible) {
                    composerContainer.visibility = View.GONE
                    composerContainer.translationY = 0f
                }
            }
            .start()
        showComposerButton.animate().cancel()
        showComposerButton.alpha = 0f
        showComposerButton.visibility = View.VISIBLE
        showComposerButton.animate()
            .alpha(1f)
            .setDuration(COMPOSER_ANIMATION_MS)
            .start()
    }

    private fun showComposer(scrollToBottom: Boolean) {
        val wasHidden = !composerVisible
        composerVisible = true
        composerContainer.animate().cancel()
        showComposerButton.animate().cancel()
        showComposerButton.visibility = View.GONE
        composerContainer.visibility = View.VISIBLE
        if (wasHidden || composerContainer.translationY != 0f) {
            val slideOffset = if (composerContainer.height > 0) {
                composerContainer.height.toFloat()
            } else {
                72f * resources.displayMetrics.density
            }
            composerContainer.translationY = slideOffset
            composerContainer.animate()
                .translationY(0f)
                .setDuration(COMPOSER_ANIMATION_MS)
                .start()
        }
        if (scrollToBottom && wasHidden) {
            suppressComposerAutoHide = true
            messageScrollView.post {
                messageScrollView.post {
                    val contentHeight = messageScrollView.getChildAt(0)?.height ?: 0
                    val maxScroll = maxOf(0, contentHeight - messageScrollView.height)
                    messageScrollView.scrollTo(0, maxScroll)
                    finishComposerAutoHideSuppression()
                }
            }
        } else {
            lastComposerScrollY = messageScrollView.scrollY
            composerScrollAccumulator = 0
        }
    }

    private fun finishComposerAutoHideSuppression() {
        suppressComposerAutoHide = false
        lastComposerScrollY = messageScrollView.scrollY
        composerScrollAccumulator = 0
    }

    private fun hideKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java) ?: return
        imm.hideSoftInputFromWindow(messageInput.windowToken, 0)
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            dataChangeReceiver,
            IntentFilter(WebAdminServerManager.ACTION_DATA_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onResume() {
        super.onResume()
        if (skipNextResumeRefresh) {
            skipNextResumeRefresh = false
        } else if (!hasRenderedMessages) {
            val anchor = pendingScrollAnchor
            pendingScrollAnchor = null
            refreshClips(anchor)
        } else {
            refreshClipsPreservingScroll()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val anchor = captureScrollAnchor() ?: return
        outState.putLong(STATE_SCROLL_ANCHOR_ID, anchor.clipId)
        outState.putInt(STATE_SCROLL_ANCHOR_OFFSET, anchor.offsetPx)
    }

    override fun onStop() {
        unregisterReceiver(dataChangeReceiver)
        super.onStop()
    }

    override fun onPause() {
        super.onPause()
        activeVideoView?.let { video ->
            if (video.isPlaying) {
                video.pause()
            }
        }
    }

    override fun onDestroy() {
        stopInlineVideo()
        statusHandler.removeCallbacks(hideStatusRunnable)
        thumbnailHandler.removeCallbacks(visibleVideoThumbnailRunnable)
        thumbnailExecutor.shutdownNow()
        dbHelper.close()
        super.onDestroy()
    }

    private fun refreshClips(anchor: ScrollAnchor? = null) {
        // Oldest at the top, newest at the bottom like a chat thread.
        val clips = dbHelper.getAllClips().sortedBy { it.id }
        renderMessages(clips, anchor)
    }

    private fun refreshClipsPreservingScroll() {
        val clips = dbHelper.getAllClips().sortedBy { it.id }
        if (clips == allClips) {
            return
        }
        renderMessages(clips, captureScrollAnchor())
    }

    private fun captureScrollAnchor(): ScrollAnchor? {
        if (allClips.isEmpty() || messageList.childCount == 0) {
            return null
        }
        val scrollY = messageScrollView.scrollY
        val listTop = messageList.top + ((messageList.parent as? View)?.top ?: 0)
        for (i in 0 until messageList.childCount) {
            val child = messageList.getChildAt(i)
            val clipIndex = renderedStartIndex + i
            if (clipIndex !in allClips.indices) {
                continue
            }
            val top = listTop + child.top
            if (top + child.height > scrollY) {
                return ScrollAnchor(allClips[clipIndex].id, top - scrollY)
            }
        }
        return null
    }

    private fun renderMessages(clips: List<Clip>, anchor: ScrollAnchor? = null) {
        stopInlineVideo()
        messageList.removeAllViews()
        readyToLoadEarlier = false
        loadingEarlier = false
        hasRenderedMessages = true
        allClips = clips
        val isEmpty = clips.isEmpty()
        headerTitle.text = if (isEmpty) {
            getString(R.string.app_name)
        } else {
            getString(R.string.header_title_with_count, getString(R.string.app_name), clips.size)
        }
        emptyTextView.visibility = if (isEmpty) View.VISIBLE else View.GONE
        if (isEmpty) {
            renderedStartIndex = 0
            showComposer(scrollToBottom = false)
            return
        }
        val defaultStart = maxOf(0, clips.size - INITIAL_MESSAGE_BATCH)
        val anchorIndex = if (anchor != null) {
            clips.indexOfFirst { it.id == anchor.clipId }
        } else {
            -1
        }
        renderedStartIndex = if (anchorIndex >= 0) {
            minOf(defaultStart, anchorIndex)
        } else {
            defaultStart
        }
        for (index in renderedStartIndex until clips.size) {
            messageList.addView(createMessageView(clips[index]))
        }
        val anchorViewIndex = if (anchorIndex >= 0) anchorIndex - renderedStartIndex else -1
        messageScrollView.post {
            suppressComposerAutoHide = true
            if (anchor != null && anchorViewIndex in 0 until messageList.childCount) {
                val anchorView = messageList.getChildAt(anchorViewIndex)
                val listTop = messageList.top + ((messageList.parent as? View)?.top ?: 0)
                val targetY = (listTop + anchorView.top - anchor.offsetPx).coerceAtLeast(0)
                messageScrollView.scrollTo(0, targetY)
            } else {
                messageScrollView.fullScroll(View.FOCUS_DOWN)
            }
            messageScrollView.post {
                finishComposerAutoHideSuppression()
                readyToLoadEarlier = true
                scheduleVisibleVideoThumbnails()
            }
        }
    }

    private fun maybeLoadEarlierMessages() {
        val threshold = (LOAD_EARLIER_THRESHOLD_DP * resources.displayMetrics.density).toInt()
        if (readyToLoadEarlier && !loadingEarlier &&
            messageScrollView.scrollY <= threshold && renderedStartIndex > 0
        ) {
            loadEarlierMessages()
        }
    }

    private fun loadEarlierMessages() {
        if (loadingEarlier || renderedStartIndex <= 0) {
            return
        }
        loadingEarlier = true
        val newStart = maxOf(0, renderedStartIndex - LOAD_EARLIER_BATCH)
        val oldHeight = messageList.height
        for (index in renderedStartIndex - 1 downTo newStart) {
            val itemView = createMessageView(allClips[index])
            messageList.addView(itemView, 0)
        }
        renderedStartIndex = newStart
        messageList.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    val observer = messageList.viewTreeObserver
                    if (!observer.isAlive) {
                        loadingEarlier = false
                        return true
                    }
                    observer.removeOnPreDrawListener(this)
                    val delta = messageList.height - oldHeight
                    if (delta > 0) {
                        suppressComposerAutoHide = true
                        messageScrollView.scrollBy(0, delta)
                    }
                    messageScrollView.post {
                        finishComposerAutoHideSuppression()
                        loadingEarlier = false
                        maybeLoadEarlierMessages()
                        scheduleVisibleVideoThumbnails()
                    }
                    return true
                }
            }
        )
    }

    private fun createMessageView(clip: Clip): View {
        val maxTextWidth = (resources.displayMetrics.widthPixels * 0.62f).toInt()
        val maxImageWidth = (resources.displayMetrics.widthPixels * 0.68f).toInt()
        val maxImageHeight = (resources.displayMetrics.heightPixels * 0.45f).toInt()
        val inflater = LayoutInflater.from(this)
        val itemView = inflater.inflate(R.layout.item_message, messageList, false)
        val row = itemView.findViewById<LinearLayout>(R.id.messageRow)
        val bubble = itemView.findViewById<LinearLayout>(R.id.messageBubble)
        val senderView = itemView.findViewById<TextView>(R.id.messageSenderTextView)
        val imageView = itemView.findViewById<ImageView>(R.id.messageImageView)
        val contentView = itemView.findViewById<TextView>(R.id.messageContentTextView)
        val fileContainer = itemView.findViewById<LinearLayout>(R.id.messageFileContainer)
        val fileBadge = itemView.findViewById<TextView>(R.id.messageFileBadge)
        val fileNameView = itemView.findViewById<TextView>(R.id.messageFileNameTextView)
        val fileMetaView = itemView.findViewById<TextView>(R.id.messageFileMetaTextView)
        val videoContainer = itemView.findViewById<FrameLayout>(R.id.messageVideoContainer)
        val videoThumbnail = itemView.findViewById<ImageView>(R.id.messageVideoThumbnail)
        val videoMeta = itemView.findViewById<TextView>(R.id.messageVideoMeta)
        val videoView = itemView.findViewById<VideoView>(R.id.messageVideoView)
        val timeView = itemView.findViewById<TextView>(R.id.messageTimeTextView)
        val copyView = itemView.findViewById<TextView>(R.id.messageCopyButton)
        val saveView = itemView.findViewById<TextView>(R.id.messageSaveButton)
        val deleteView = itemView.findViewById<TextView>(R.id.messageDeleteButton)

        val fromPhone = clip.isFromPhone
        row.gravity = if (fromPhone) Gravity.START else Gravity.END
        bubble.setBackgroundResource(
            if (fromPhone) R.drawable.bg_bubble_phone else R.drawable.bg_bubble_computer
        )
        val contentColor = if (fromPhone) {
            resolveThemeColor(R.attr.colorOnBubblePhone)
        } else {
            resolveThemeColor(R.attr.colorOnBubbleComputer)
        }
        senderView.text = getString(
            if (fromPhone) R.string.sender_phone else R.string.sender_computer
        )
        senderView.setTextColor(contentColor)
        senderView.alpha = 0.85f

        if (clip.isVideo) {
            imageView.visibility = View.GONE
            contentView.visibility = View.GONE
            fileContainer.visibility = View.GONE
            videoContainer.visibility = View.VISIBLE
            sizeVideoPreview(videoContainer, clip)
            videoThumbnail.setImageDrawable(null)
            videoThumbnail.tag = null
            clip.fileName?.let { fileName ->
                itemView.tag = fileName
            }
            val duration = formatDuration(clip.durationMs)
            val size = formatFileSize(clip.sizeBytes)
            videoMeta.text = if (size.isEmpty()) {
                duration
            } else {
                getString(R.string.video_meta_format, duration, size)
            }
            val onVideoClick = { toggleInlineVideo(clip, videoContainer, videoView) }
            val onVideoDoubleClick = {
                stopInlineVideo()
                openVideoPlayer(clip)
            }
            setOnSingleOrDoubleClickListener(videoContainer, onVideoClick, onVideoDoubleClick)
            setOnSingleOrDoubleClickListener(videoView, onVideoClick, onVideoDoubleClick)
        } else if (clip.isImage) {
            fileContainer.visibility = View.GONE
            val fileName = clip.fileName
            if (!fileName.isNullOrEmpty()) {
                videoContainer.visibility = View.GONE
                contentView.visibility = View.GONE
                imageView.visibility = View.VISIBLE
                imageView.maxWidth = maxImageWidth
                imageView.maxHeight = maxImageHeight
                imageView.setImageDrawable(null)
                setOnSingleOrDoubleClickListener(
                    imageView,
                    onSingleClick = {},
                    onDoubleClick = { openImageViewer(clip) },
                )
                loadMessageImage(fileName, imageView, contentView, contentColor, maxTextWidth)
            } else {
                imageView.visibility = View.GONE
                videoContainer.visibility = View.GONE
                contentView.visibility = View.VISIBLE
                contentView.text = getString(R.string.image_unavailable)
                contentView.setTextColor(contentColor)
                contentView.maxWidth = maxTextWidth
            }
        } else if (clip.isFile) {
            imageView.visibility = View.GONE
            videoContainer.visibility = View.GONE
            contentView.visibility = View.GONE
            fileContainer.visibility = View.VISIBLE
            fileContainer.setBackgroundResource(
                if (fromPhone) R.drawable.bg_file_card_phone else R.drawable.bg_clip_card
            )
            val displayName = clip.displayName
                ?.takeIf { it.isNotBlank() }
                ?: clip.fileName
                ?: getString(R.string.file_message)
            fileNameView.text = displayName
            fileNameView.setTextColor(contentColor)
            val extension = displayName.substringAfterLast('.', "")
                .uppercase(Locale.ROOT)
            fileBadge.text = if (extension.isEmpty()) "FILE" else extension.take(4)
            fileMetaView.text = formatFileSize(clip.sizeBytes)
                .ifEmpty { getString(R.string.file_unknown_size) }
            fileMetaView.setTextColor(contentColor)
            fileMetaView.alpha = 0.72f
        } else {
            imageView.visibility = View.GONE
            videoContainer.visibility = View.GONE
            fileContainer.visibility = View.GONE
            contentView.visibility = View.VISIBLE
            contentView.text = clip.content
            contentView.setTextColor(contentColor)
            contentView.maxWidth = maxTextWidth
        }

        timeView.text = formatMessageTime(clip.createdAt)
        timeView.setTextColor(contentColor)
        timeView.alpha = 0.72f

        val isMedia = clip.isImage || clip.isVideo || clip.isFile
        if (fromPhone || isMedia) {
            copyView.visibility = View.GONE
        } else {
            copyView.visibility = View.VISIBLE
            copyView.setOnClickListener { copyToPhoneClipboard(clip.content) }
        }
        if (!fromPhone && isMedia) {
            saveView.visibility = View.VISIBLE
            saveView.setOnClickListener { saveMediaToGallery(clip) }
        } else {
            saveView.visibility = View.GONE
        }
        deleteView.visibility = View.VISIBLE
        deleteView.setOnClickListener { deleteMessage(clip, itemView) }
        return itemView
    }

    private fun setOnSingleOrDoubleClickListener(
        view: View,
        onSingleClick: () -> Unit,
        onDoubleClick: () -> Unit,
    ) {
        var pendingSingleClick: Runnable? = null
        view.setOnClickListener {
            val pending = pendingSingleClick
            if (pending != null) {
                statusHandler.removeCallbacks(pending)
                pendingSingleClick = null
                onDoubleClick()
            } else {
                val runnable = Runnable {
                    pendingSingleClick = null
                    if (view.isAttachedToWindow) {
                        onSingleClick()
                    }
                }
                pendingSingleClick = runnable
                statusHandler.postDelayed(
                    runnable,
                    ViewConfiguration.getDoubleTapTimeout().toLong(),
                )
            }
        }
    }

    private fun formatMessageTime(epochMillis: Long): String {
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        return (if (sameDay) timeFormatToday else timeFormatWithDate).format(Date(epochMillis))
    }

    private fun copyToPhoneClipboard(content: String) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        if (clipboard == null) {
            Toast.makeText(this, R.string.clipboard_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        clipboard.setPrimaryClip(
            ClipData.newPlainText(getString(R.string.app_name), content)
        )
        // Android 13+ shows its own clipboard confirmation, so only toast on older versions.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, R.string.copied_to_phone, Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteMessage(clip: Clip, itemView: View) {
        stopInlineVideo()
        val deleted = dbHelper.deleteClip(clip.id)
        if (!deleted) {
            Toast.makeText(this, R.string.message_delete_failed, Toast.LENGTH_SHORT).show()
            refreshClips()
            return
        }
        val deletedIndex = allClips.indexOfFirst { it.id == clip.id }
        allClips = if (deletedIndex >= 0) {
            allClips.toMutableList().apply { removeAt(deletedIndex) }
        } else {
            allClips.filterNot { it.id == clip.id }
        }
        if (deletedIndex in 0 until renderedStartIndex) {
            renderedStartIndex -= 1
        }
        if (itemView.parent === messageList) {
            messageList.removeView(itemView)
        }
        val isEmpty = allClips.isEmpty()
        headerTitle.text = if (isEmpty) {
            getString(R.string.app_name)
        } else {
            getString(R.string.header_title_with_count, getString(R.string.app_name), allClips.size)
        }
        emptyTextView.visibility = if (isEmpty) View.VISIBLE else View.GONE
        if (isEmpty) {
            renderedStartIndex = 0
            readyToLoadEarlier = false
            showComposer(scrollToBottom = false)
            return
        }
        if (renderedStartIndex >= allClips.size) {
            renderMessages(allClips)
        }
    }

    private fun showAddMediaMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, MENU_PICK_IMAGE, 0, R.string.pick_image)
        popup.menu.add(0, MENU_PICK_VIDEO, 1, R.string.pick_video)
        popup.menu.add(0, MENU_PICK_FILE, 2, R.string.pick_file)
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_PICK_IMAGE -> {
                    pickImageLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                    true
                }
                MENU_PICK_VIDEO -> {
                    pickVideoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                    true
                }
                MENU_PICK_FILE -> {
                    pickFileLauncher.launch(arrayOf("*/*"))
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun sendTypedMessage() {
        val validation = ClipValidator.validate(messageInput.text?.toString())
        val content = validation.content
        if (content == null) {
            showSendStatus(validation.error ?: getString(R.string.message_required), true)
            return
        }
        dbHelper.insertClip(content, Clip.SOURCE_PHONE)
        messageInput.setText("")
        hideSendStatus()
        refreshClips()
    }

    private fun openImageViewer(clip: Clip) {
        val fileName = clip.fileName ?: return
        val sender = getString(
            if (clip.isFromPhone) R.string.sender_phone else R.string.sender_computer
        )
        startActivity(
            Intent(this, ImageViewerActivity::class.java)
                .putExtra(ImageViewerActivity.EXTRA_FILE_NAME, fileName)
                .putExtra(ImageViewerActivity.EXTRA_SENDER, sender)
        )
    }

    /**
     * Plays a video directly inside its chat bubble by replacing the preview frame in
     * place. Only one inline video plays at a time; double-tapping the bubble opens
     * [VideoPlayerActivity] instead.
     */
    private fun toggleInlineVideo(clip: Clip, container: FrameLayout, videoView: VideoView) {
        val active = activeVideoView
        if (active === videoView && videoView.visibility == View.VISIBLE) {
            toggleVideoPlayback(videoView)
            return
        }
        stopInlineVideo()

        val fileName = clip.fileName
        if (fileName.isNullOrEmpty()) {
            Toast.makeText(this, R.string.video_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        val file = ClipMedia.fileFor(this, fileName)
        if (!file.exists()) {
            Toast.makeText(this, R.string.video_unavailable, Toast.LENGTH_SHORT).show()
            return
        }

        sizeVideoPreview(container, clip)
        // Keep the thumbnail on top of the video until the first frame is rendered,
        // so there is no black flash while the player prepares.
        setVideoPreviewStarting(container)
        // No MediaController for inline playback: tapping the video toggles pause/resume
        // instead of showing a playback bar. Double-tap for the full-screen player.
        videoView.setMediaController(null)
        videoView.setOnPreparedListener { player ->
            player.isLooping = true
            videoView.start()
            scheduleVideoReveal(container, videoView)
        }
        videoView.setOnInfoListener { _, what, _ ->
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                revealInlineVideo(container, videoView)
            }
            false
        }
        videoView.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, R.string.video_play_failed, Toast.LENGTH_SHORT).show()
            stopInlineVideo()
            true
        }
        videoView.visibility = View.VISIBLE
        videoView.setVideoPath(file.absolutePath)
        videoView.requestFocus()
        activeVideoView = videoView
        activeVideoContainer = container
    }

    /**
     * First-frame callbacks are not delivered on every device/codec; this fallback
     * reveals the video shortly after playback starts if no info callback arrives.
     */
    private fun scheduleVideoReveal(container: FrameLayout, videoView: VideoView) {
        pendingVideoReveal?.let { thumbnailHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (activeVideoView === videoView) {
                setVideoPreviewVisible(container, false)
            }
            pendingVideoReveal = null
        }
        pendingVideoReveal = runnable
        thumbnailHandler.postDelayed(runnable, VIDEO_REVEAL_FALLBACK_MS)
    }

    private fun revealInlineVideo(container: FrameLayout, videoView: VideoView) {
        pendingVideoReveal?.let { thumbnailHandler.removeCallbacks(it) }
        pendingVideoReveal = null
        if (activeVideoView === videoView) {
            setVideoPreviewVisible(container, false)
        }
    }

    private fun toggleVideoPlayback(videoView: VideoView) {
        if (videoView.isPlaying) {
            videoView.pause()
        } else {
            val duration = videoView.duration
            if (duration > 0 && videoView.currentPosition >= duration - 250) {
                videoView.seekTo(0)
            }
            videoView.start()
        }
    }

    private fun setVideoPreviewStarting(container: FrameLayout) {
        // Keep the thumbnail visible; only remove the play badge and duration pill so
        // the tap has immediate feedback.
        container.findViewById<View>(R.id.messageVideoThumbnail)?.visibility = View.VISIBLE
        container.findViewById<View>(R.id.messageVideoIcon)?.visibility = View.GONE
        container.findViewById<View>(R.id.messageVideoMeta)?.visibility = View.GONE
    }

    private fun setVideoPreviewVisible(container: FrameLayout, visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        container.findViewById<View>(R.id.messageVideoThumbnail)?.visibility = visibility
        container.findViewById<View>(R.id.messageVideoIcon)?.visibility = visibility
        container.findViewById<View>(R.id.messageVideoMeta)?.visibility = visibility
    }

    private fun loadMessageImage(
        fileName: String,
        imageView: ImageView,
        contentView: TextView,
        contentColor: Int,
        maxTextWidth: Int,
    ) {
        imageView.tag = fileName
        thumbnailExecutor.execute {
            val bitmap = ClipMedia.decodeBitmap(applicationContext, fileName, maxDimension = 720)
            thumbnailHandler.post {
                if (imageView.tag != fileName) {
                    return@post
                }
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap)
                } else {
                    imageView.visibility = View.GONE
                    contentView.visibility = View.VISIBLE
                    contentView.text = getString(R.string.image_unavailable)
                    contentView.setTextColor(contentColor)
                    contentView.maxWidth = maxTextWidth
                }
            }
        }
    }

    private fun scheduleVisibleVideoThumbnails(delayMs: Long = 80L) {
        thumbnailHandler.removeCallbacks(visibleVideoThumbnailRunnable)
        if (delayMs <= 0L) {
            thumbnailHandler.post(visibleVideoThumbnailRunnable)
        } else {
            thumbnailHandler.postDelayed(visibleVideoThumbnailRunnable, delayMs)
        }
    }

    private fun loadVisibleVideoThumbnails() {
        if (messageScrollView.height <= 0 ||
            messageList.childCount == 0 ||
            !messageScrollView.isAttachedToWindow
        ) {
            return
        }
        val viewportTop = messageScrollView.scrollY
        val viewportBottom = viewportTop + messageScrollView.height
        val preloadMargin = messageScrollView.height
        val listTop = messageList.top + ((messageList.parent as? View)?.top ?: 0)
        val candidates = ArrayList<VideoThumbnailCandidate>()
        for (i in 0 until messageList.childCount) {
            val itemView = messageList.getChildAt(i)
            val fileName = itemView.tag as? String ?: continue
            val imageView = itemView.findViewById<ImageView>(R.id.messageVideoThumbnail)
            if (imageView.tag == fileName) {
                continue
            }
            val itemTop = listTop + itemView.top
            val itemBottom = itemTop + itemView.height
            val distance = when {
                itemBottom < viewportTop -> viewportTop - itemBottom
                itemTop > viewportBottom -> itemTop - viewportBottom
                else -> 0
            }
            if (distance <= preloadMargin) {
                candidates.add(VideoThumbnailCandidate(imageView, fileName, distance))
            }
        }
        candidates.sortBy { it.distancePx }
        for (candidate in candidates) {
            if (candidate.imageView.tag != candidate.fileName) {
                loadVideoThumbnail(candidate.fileName, candidate.imageView)
            }
        }
    }

    private fun loadVideoThumbnail(fileName: String, imageView: ImageView) {
        imageView.tag = fileName
        thumbnailExecutor.execute {
            val bitmap = ClipMedia.videoThumbnail(applicationContext, fileName)
            thumbnailHandler.post {
                if (imageView.tag == fileName &&
                    imageView.isAttachedToWindow &&
                    bitmap != null
                ) {
                    imageView.setImageBitmap(bitmap)
                }
            }
        }
    }

    private fun sizeVideoPreview(container: View, clip: Clip) {
        val (width, height) = videoDisplaySize(clip)
        val params = container.layoutParams
        params.width = width
        params.height = height
        container.layoutParams = params
    }

    private fun videoDisplaySize(clip: Clip): Pair<Int, Int> {
        val metrics = resources.displayMetrics
        val maxWidth = (metrics.widthPixels * 0.68f).toInt()
        val maxHeight = (metrics.heightPixels * 0.32f).toInt()
        var width = clip.width
        var height = clip.height
        if (width <= 0 || height <= 0) {
            width = 16
            height = 9
        }
        val scale = minOf(maxWidth.toFloat() / width, maxHeight.toFloat() / height)
        return Pair(
            (width * scale).toInt().coerceAtLeast(1),
            (height * scale).toInt().coerceAtLeast(1),
        )
    }

    private fun stopInlineVideo() {
        pendingVideoReveal?.let { thumbnailHandler.removeCallbacks(it) }
        pendingVideoReveal = null
        activeVideoView?.let { video ->
            runCatching { video.stopPlayback() }
            video.visibility = View.GONE
        }
        activeVideoContainer?.let { container ->
            setVideoPreviewVisible(container, true)
        }
        activeVideoView = null
        activeVideoContainer = null
    }

    private fun openVideoPlayer(clip: Clip) {
        val fileName = clip.fileName ?: return
        val sender = getString(
            if (clip.isFromPhone) R.string.sender_phone else R.string.sender_computer
        )
        skipNextResumeRefresh = true
        startActivity(
            Intent(this, VideoPlayerActivity::class.java)
                .putExtra(VideoPlayerActivity.EXTRA_FILE_NAME, fileName)
                .putExtra(VideoPlayerActivity.EXTRA_SENDER, sender)
        )
    }

    private fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) {
            return ""
        }
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L ->
                String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else ->
                String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    /**
     * Saves a received image/video into the phone's gallery under Pictures/PasteTool or
     * Movies/PasteTool, or a generic file under Downloads/PasteTool. Android 10+ uses
     * MediaStore (no permission); Android 7-9 asks for WRITE_EXTERNAL_STORAGE and
     * writes to the public media/downloads directory.
     */
    private fun saveMediaToGallery(clip: Clip) {
        val isVideo = clip.isVideo
        val isFile = clip.isFile
        val unavailableRes = when {
            isVideo -> R.string.video_unavailable
            isFile -> R.string.file_unavailable
            else -> R.string.image_unavailable
        }
        val fileName = clip.fileName
        if (fileName.isNullOrEmpty()) {
            Toast.makeText(this, unavailableRes, Toast.LENGTH_SHORT).show()
            return
        }
        val sourceFile = ClipMedia.fileFor(this, fileName)
        if (!sourceFile.exists()) {
            Toast.makeText(this, unavailableRes, Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingSaveClip = clip
            writeStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            return
        }

        val appContext = applicationContext
        val defaultExtension = when {
            isVideo -> "mp4"
            isFile -> "bin"
            else -> "png"
        }
        val extension = fileName.substringAfterLast('.', defaultExtension)
            .takeIf { it.matches(Regex("^[a-z0-9]{1,10}$")) } ?: defaultExtension
        val displayName = if (isFile) {
            val requested = ClipMedia.sanitizeDisplayName(clip.displayName ?: fileName)
            if (requested.contains('.')) requested else "$requested.$extension"
        } else {
            "paste_" +
                SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) +
                "." + extension
        }
        val mimeType = clip.mimeType
            ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: ClipMedia.mimeTypeForFileName(fileName)

        Thread {
            val saved = try {
                when {
                    isVideo -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            saveVideoWithMediaStore(appContext, sourceFile, displayName, mimeType)
                        } else {
                            saveVideoLegacy(appContext, sourceFile, displayName, mimeType)
                        }
                    }
                    isFile -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            saveFileWithMediaStore(appContext, sourceFile, displayName, mimeType)
                        } else {
                            saveFileLegacy(appContext, sourceFile, displayName, mimeType)
                        }
                    }
                    else -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            saveImageWithMediaStore(appContext, sourceFile, displayName, mimeType)
                        } else {
                            saveImageLegacy(appContext, sourceFile, displayName, mimeType)
                        }
                    }
                }
            } catch (e: Exception) {
                false
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    return@runOnUiThread
                }
                val messageRes = when {
                    isVideo -> if (saved) R.string.video_saved else R.string.video_save_failed
                    isFile -> if (saved) R.string.file_saved else R.string.file_save_failed
                    else -> if (saved) R.string.image_saved else R.string.image_save_failed
                }
                Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
            }
        }.start()
    }

    private fun saveImageWithMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mimeType)
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/" + SAVE_ALBUM,
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, values) ?: return false
        return try {
            val output = resolver.openOutputStream(uri)
            if (output == null) {
                runCatching { resolver.delete(uri, null, null) }
                return false
            }
            output.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun saveImageLegacy(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
    ): Boolean {
        val picturesDir =
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val albumDir = File(picturesDir, SAVE_ALBUM)
        if (!albumDir.exists() && !albumDir.mkdirs()) {
            return false
        }
        val target = File(albumDir, displayName)
        sourceFile.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(target.absolutePath),
            arrayOf(mimeType),
            null,
        )
        return true
    }

    private fun saveVideoWithMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, mimeType)
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MOVIES + "/" + SAVE_ALBUM,
            )
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, values) ?: return false
        return try {
            val output = resolver.openOutputStream(uri)
            if (output == null) {
                runCatching { resolver.delete(uri, null, null) }
                return false
            }
            output.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun saveVideoLegacy(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
    ): Boolean {
        val moviesDir =
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
        val albumDir = File(moviesDir, SAVE_ALBUM)
        if (!albumDir.exists() && !albumDir.mkdirs()) {
            return false
        }
        val target = File(albumDir, displayName)
        sourceFile.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(target.absolutePath),
            arrayOf(mimeType),
            null,
        )
        return true
    }

    private fun saveFileWithMediaStore(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
    ): Boolean {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/" + SAVE_ALBUM,
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, values) ?: return false
        return try {
            val output = resolver.openOutputStream(uri)
            if (output == null) {
                runCatching { resolver.delete(uri, null, null) }
                return false
            }
            output.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            true
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun saveFileLegacy(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
    ): Boolean {
        val downloadsDir =
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val albumDir = File(downloadsDir, SAVE_ALBUM)
        if (!albumDir.exists() && !albumDir.mkdirs()) {
            return false
        }
        var target = File(albumDir, displayName)
        if (target.exists()) {
            val base = displayName.substringBeforeLast('.', displayName)
            val ext = displayName.substringAfterLast('.', "")
            val unique = if (ext.isEmpty()) {
                "${base}_${System.currentTimeMillis()}"
            } else {
                "${base}_${System.currentTimeMillis()}.$ext"
            }
            target = File(albumDir, unique)
        }
        sourceFile.inputStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(target.absolutePath),
            arrayOf(mimeType),
            null,
        )
        return true
    }

    private fun sendImageUri(uri: Uri) {
        val input = try {
            contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            val reason = e.localizedMessage ?: e.javaClass.simpleName
            showSendStatus(getString(R.string.image_read_failed_with_reason, reason), true)
            return
        }
        if (input == null) {
            showSendStatus(getString(R.string.image_read_failed), true)
            return
        }
        showSendStatus(getString(R.string.sending_image), false)

        val appContext = applicationContext
        Thread {
            var saved: SavedImage? = null
            var error: String? = null
            try {
                saved = input.use { stream -> ClipMedia.saveImage(appContext, stream) }
            } catch (e: Exception) {
                error = e.localizedMessage ?: e.message ?: e.javaClass.simpleName
            }
            val result = saved
            val failure = error
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    return@runOnUiThread
                }
                if (result == null) {
                    val reason = failure ?: getString(R.string.image_read_failed)
                    showSendStatus(
                        getString(R.string.image_send_failed_with_reason, reason),
                        true,
                    )
                } else {
                    dbHelper.insertClip(
                        content = "",
                        source = Clip.SOURCE_PHONE,
                        type = Clip.TYPE_IMAGE,
                        fileName = result.fileName,
                        mimeType = result.mimeType,
                        width = result.width,
                        height = result.height,
                        sizeBytes = result.sizeBytes,
                    )
                    showSendStatus(getString(R.string.sent_image_to_computer), false)
                    refreshClips()
                }
            }
        }.start()
    }

    private fun sendVideoUri(uri: Uri) {
        val input = try {
            contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            val reason = e.localizedMessage ?: e.javaClass.simpleName
            showSendStatus(getString(R.string.video_read_failed_with_reason, reason), true)
            return
        }
        if (input == null) {
            showSendStatus(getString(R.string.video_read_failed), true)
            return
        }
        val mimeHint = try {
            contentResolver.getType(uri)
        } catch (e: Exception) {
            null
        }
        showSendStatus(getString(R.string.sending_video), false)

        val appContext = applicationContext
        Thread {
            var saved: SavedVideo? = null
            var error: String? = null
            try {
                saved = input.use { stream -> ClipMedia.saveVideo(appContext, stream, mimeHint) }
            } catch (e: Exception) {
                error = e.localizedMessage ?: e.message ?: e.javaClass.simpleName
            }
            val result = saved
            val failure = error
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    return@runOnUiThread
                }
                if (result == null) {
                    val reason = failure ?: getString(R.string.video_read_failed)
                    showSendStatus(
                        getString(R.string.video_send_failed_with_reason, reason),
                        true,
                    )
                } else {
                    dbHelper.insertClip(
                        content = "",
                        source = Clip.SOURCE_PHONE,
                        type = Clip.TYPE_VIDEO,
                        fileName = result.fileName,
                        mimeType = result.mimeType,
                        width = result.width,
                        height = result.height,
                        durationMs = result.durationMs,
                        sizeBytes = result.sizeBytes,
                    )
                    showSendStatus(getString(R.string.sent_video_to_computer), false)
                    refreshClips()
                }
            }
        }.start()
    }

    private fun queryDisplayName(uri: Uri): String? {
        try {
            contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && !cursor.isNull(index)) {
                        val name = cursor.getString(index)
                        if (!name.isNullOrBlank()) {
                            return name
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Fall back to the URI path below.
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    private fun sendFileUri(uri: Uri) {
        val displayName = queryDisplayName(uri) ?: "file"
        val input = try {
            contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            val reason = e.localizedMessage ?: e.javaClass.simpleName
            showSendStatus(getString(R.string.file_read_failed_with_reason, reason), true)
            return
        }
        if (input == null) {
            showSendStatus(getString(R.string.file_read_failed), true)
            return
        }
        val mimeHint = try {
            contentResolver.getType(uri)
        } catch (e: Exception) {
            null
        }
        showSendStatus(getString(R.string.sending_file), false)

        val appContext = applicationContext
        Thread {
            var saved: SavedFile? = null
            var error: String? = null
            try {
                saved = input.use { stream ->
                    ClipMedia.saveFile(appContext, stream, displayName, mimeHint)
                }
            } catch (e: Exception) {
                error = e.localizedMessage ?: e.message ?: e.javaClass.simpleName
            }
            val result = saved
            val failure = error
            runOnUiThread {
                if (isFinishing || isDestroyed) {
                    return@runOnUiThread
                }
                if (result == null) {
                    val reason = failure ?: getString(R.string.file_read_failed)
                    showSendStatus(
                        getString(R.string.file_send_failed_with_reason, reason),
                        true,
                    )
                } else {
                    dbHelper.insertClip(
                        content = "",
                        source = Clip.SOURCE_PHONE,
                        type = Clip.TYPE_FILE,
                        fileName = result.fileName,
                        mimeType = result.mimeType,
                        sizeBytes = result.sizeBytes,
                        displayName = result.displayName,
                    )
                    showSendStatus(getString(R.string.sent_file_to_computer), false)
                    refreshClips()
                }
            }
        }.start()
    }

    private fun showSendStatus(message: String, isError: Boolean) {
        statusHandler.removeCallbacks(hideStatusRunnable)
        sendStatusTextView.text = message
        sendStatusTextView.setTextColor(
            if (isError) {
                resolveThemeColor(R.attr.colorDelete)
            } else {
                resolveThemeColor(android.R.attr.textColorPrimary)
            }
        )
        sendStatusTextView.visibility = View.VISIBLE
        statusHandler.postDelayed(hideStatusRunnable, 4000)
    }

    private fun hideSendStatus() {
        statusHandler.removeCallbacks(hideStatusRunnable)
        sendStatusTextView.visibility = View.GONE
    }

    private fun resolveThemeColor(attrRes: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attrRes, value, true)
        return if (value.resourceId != 0) {
            ContextCompat.getColor(this, value.resourceId)
        } else {
            value.data
        }
    }

    private fun showDonateDialog() {
        val content = layoutInflater.inflate(R.layout.dialog_donate, null)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.donate_title)
            .setView(content)
            .setPositiveButton(R.string.close, null)
            .show()
    }

    private fun showSettingsDialog() {
        val themeOptions = ThemeManager.getOptions()
        val themeLabel = getString(
            themeOptions[ThemeManager.indexOf(ThemeManager.getTheme(this))].labelRes
        )
        val fontOptions = FontSizeManager.getOptions()
        val fontLabel = getString(
            fontOptions[FontSizeManager.getIndex(this)].labelRes
        )
        val languageOptions = LanguageManager.getOptions()
        val languageLabel = getString(
            languageOptions
                .firstOrNull { it.code == LanguageManager.getLanguage(this) }
                ?.labelRes
                ?: R.string.language_english
        )
        val appLockLabel = getString(
            if (AppLockManager.isEnabled(this)) R.string.app_lock_on else R.string.app_lock_off
        )
        val items = arrayOf(
            getString(R.string.settings_theme, themeLabel),
            getString(R.string.settings_font_size, fontLabel),
            getString(R.string.settings_language, languageLabel),
            getString(R.string.settings_app_lock, appLockLabel),
            getString(R.string.settings_help),
        )
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.settings)
            .setItems(items) { dialog, which ->
                dialog.dismiss()
                when (which) {
                    0 -> showThemeDialog()
                    1 -> showFontSizeDialog()
                    2 -> showLanguageDialog()
                    3 -> showAppLockDialog()
                    4 -> showHelpDialog()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showAppLockDialog() {
        val labels = arrayOf(
            getString(R.string.app_lock_on),
            getString(R.string.app_lock_off),
        )
        val current = if (AppLockManager.isEnabled(this)) 0 else 1
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.app_lock_dialog_title)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                dialog.dismiss()
                val enabled = which == 0
                if (enabled != AppLockManager.isEnabled(this)) {
                    AppLockManager.setEnabled(this, enabled)
                    val messageRes = if (enabled) {
                        R.string.app_lock_enabled_next_launch
                    } else {
                        R.string.app_lock_disabled
                    }
                    Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showLanguageDialog() {
        val options = LanguageManager.getOptions()
        val labels = options.map { getString(it.labelRes) }.toTypedArray()
        val current = options.indexOfFirst {
            it.code == LanguageManager.getLanguage(this)
        }.coerceAtLeast(0)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.language_dialog_title)
            .setSingleChoiceItems(labels, current) { dialog, which ->
                val selected = options[which].code
                dialog.dismiss()
                if (selected != LanguageManager.getLanguage(this)) {
                    LanguageManager.setLanguage(this, selected)
                    recreate()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showHelpDialog() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.help)
            .setMessage(R.string.home_intro_body)
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private fun showFontSizeDialog() {
        val options = FontSizeManager.getOptions()
        val labels = options.map { getString(it.labelRes) }.toTypedArray()
        val checked = FontSizeManager.getIndex(this)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.font_size_dialog_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                dialog.dismiss()
                if (which != FontSizeManager.getIndex(this)) {
                    FontSizeManager.setIndex(this, which)
                    recreate()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showThemeDialog() {
        val options = ThemeManager.getOptions()
        val labels = options.map { getString(it.labelRes) }.toTypedArray()
        val checked = ThemeManager.indexOf(ThemeManager.getTheme(this))
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.theme_dialog_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                val selected = options[which].id
                dialog.dismiss()
                if (selected != ThemeManager.getTheme(this)) {
                    ThemeManager.setTheme(this, selected)
                    recreate()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    companion object {
        private const val SAVE_ALBUM = "PasteTool"
        private const val MENU_PICK_IMAGE = 1
        private const val MENU_PICK_VIDEO = 2
        private const val MENU_PICK_FILE = 3
        private const val VIDEO_REVEAL_FALLBACK_MS = 300L
        private const val INITIAL_MESSAGE_BATCH = 20
        private const val LOAD_EARLIER_BATCH = 20
        private const val LOAD_EARLIER_THRESHOLD_DP = 200f
        private const val COMPOSER_SCROLL_SLOP_DP = 24f
        private const val COMPOSER_SHOW_DISTANCE_DP = 96f
        private const val COMPOSER_ANIMATION_MS = 180L
        private const val STATE_SCROLL_ANCHOR_ID = "scroll_anchor_clip_id"
        private const val STATE_SCROLL_ANCHOR_OFFSET = "scroll_anchor_offset_px"
    }
}
