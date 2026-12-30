package com.example.codereader

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Paste Tool as a chat-style clipboard bridge between the phone and a computer on the
 * same Wi-Fi network.
 *
 * Messages in the conversation are clips. Messages sent from this phone appear on the
 * right; messages sent from the computer webpage appear on the left with a Copy action
 * that puts them on the phone clipboard. The composer can send typed text or the current
 * phone clipboard.
 */
class MainActivity : BaseActivity() {

    private lateinit var dbHelper: ClipDbHelper
    private lateinit var messageScrollView: ScrollView
    private lateinit var messageList: LinearLayout
    private lateinit var emptyTextView: TextView
    private lateinit var messageInput: EditText
    private lateinit var sendClipboardButton: Button
    private lateinit var sendMessageButton: Button
    private lateinit var sendStatusTextView: TextView

    private val timeFormatToday = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val timeFormatWithDate = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    private val statusHandler = Handler(Looper.getMainLooper())
    private val hideStatusRunnable = Runnable { sendStatusTextView.visibility = View.GONE }

    private val dataChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshClips()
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
        dbHelper = ClipDbHelper(this)

        messageScrollView = findViewById(R.id.messageScrollView)
        messageList = findViewById(R.id.messageList)
        emptyTextView = findViewById(R.id.emptyTextView)
        messageInput = findViewById(R.id.messageInput)
        sendClipboardButton = findViewById(R.id.sendClipboardButton)
        sendMessageButton = findViewById(R.id.sendMessageButton)
        sendStatusTextView = findViewById(R.id.sendStatusTextView)

        val webAdminButton = findViewById<Button>(R.id.webAdminButton)
        val fontButton = findViewById<TextView>(R.id.fontButton)
        val themeButton = findViewById<TextView>(R.id.themeButton)
        val helpButton = findViewById<TextView>(R.id.helpButton)

        webAdminButton.setOnClickListener {
            startActivity(Intent(this, WebAdminActivity::class.java))
        }
        fontButton.setOnClickListener { showFontSizeDialog() }
        themeButton.setOnClickListener { showThemeDialog() }
        helpButton.setOnClickListener { showHelpDialog() }
        sendClipboardButton.setOnClickListener { sendPhoneClipboard() }
        sendMessageButton.setOnClickListener { sendTypedMessage() }

        refreshClips()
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
        refreshClips()
    }

    override fun onStop() {
        unregisterReceiver(dataChangeReceiver)
        super.onStop()
    }

    override fun onDestroy() {
        statusHandler.removeCallbacks(hideStatusRunnable)
        dbHelper.close()
        super.onDestroy()
    }

    private fun refreshClips() {
        // Oldest at the top, newest at the bottom like a chat thread.
        val clips = dbHelper.getAllClips().sortedBy { it.id }
        renderMessages(clips)
    }

    private fun renderMessages(clips: List<Clip>) {
        messageList.removeAllViews()
        val isEmpty = clips.isEmpty()
        emptyTextView.visibility = if (isEmpty) View.VISIBLE else View.GONE
        if (isEmpty) {
            return
        }

        val maxTextWidth = (resources.displayMetrics.widthPixels * 0.62f).toInt()
        val inflater = LayoutInflater.from(this)
        clips.forEach { clip ->
            val itemView = inflater.inflate(R.layout.item_message, messageList, false)
            val row = itemView.findViewById<LinearLayout>(R.id.messageRow)
            val bubble = itemView.findViewById<LinearLayout>(R.id.messageBubble)
            val contentView = itemView.findViewById<TextView>(R.id.messageContentTextView)
            val timeView = itemView.findViewById<TextView>(R.id.messageTimeTextView)
            val copyView = itemView.findViewById<TextView>(R.id.messageCopyButton)

            val fromPhone = clip.isFromPhone
            row.gravity = if (fromPhone) Gravity.END else Gravity.START
            bubble.setBackgroundResource(
                if (fromPhone) R.drawable.bg_bubble_phone else R.drawable.bg_bubble_computer
            )
            val contentColor = if (fromPhone) {
                resolveThemeColor(R.attr.colorOnBubblePhone)
            } else {
                resolveThemeColor(R.attr.colorOnBubbleComputer)
            }

            contentView.text = clip.content
            contentView.setTextColor(contentColor)
            contentView.maxWidth = maxTextWidth

            timeView.text = formatMessageTime(clip.createdAt)
            timeView.setTextColor(contentColor)
            timeView.alpha = 0.72f

            if (fromPhone) {
                copyView.visibility = View.GONE
            } else {
                copyView.visibility = View.VISIBLE
                copyView.setOnClickListener { copyToPhoneClipboard(clip.content) }
            }
            messageList.addView(itemView)
        }
        messageScrollView.post {
            messageScrollView.fullScroll(View.FOCUS_DOWN)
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

    private fun sendPhoneClipboard() {
        val clipboard = getSystemService(ClipboardManager::class.java)
        val primaryClip = clipboard?.primaryClip
        val raw = if (primaryClip != null && primaryClip.itemCount > 0) {
            primaryClip.getItemAt(0).coerceToText(this)?.toString()
        } else {
            null
        }
        if (raw.isNullOrBlank()) {
            showSendStatus(getString(R.string.clipboard_empty), true)
            return
        }

        val validation = ClipValidator.validate(raw)
        val content = validation.content
        if (content == null) {
            showSendStatus(validation.error ?: getString(R.string.clipboard_empty), true)
            return
        }

        val latest = dbHelper.getAllClips(limit = 1).firstOrNull()
        if (latest != null && latest.content == content) {
            showSendStatus(getString(R.string.already_latest_clip), false)
            return
        }

        dbHelper.insertClip(content, Clip.SOURCE_PHONE)
        showSendStatus(getString(R.string.sent_to_computer), false)
        refreshClips()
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

    private fun showHelpDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.help)
            .setMessage(R.string.home_intro_body)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun showFontSizeDialog() {
        val options = FontSizeManager.getOptions()
        val labels = options.map { getString(it.labelRes) }.toTypedArray()
        val checked = FontSizeManager.getIndex(this)
        AlertDialog.Builder(this)
            .setTitle(R.string.font_size_dialog_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                dialog.dismiss()
                if (which != FontSizeManager.getIndex(this)) {
                    FontSizeManager.setIndex(this, which)
                    recreate()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showThemeDialog() {
        val options = ThemeManager.getOptions()
        val labels = options.map { getString(it.labelRes) }.toTypedArray()
        val checked = ThemeManager.indexOf(ThemeManager.getTheme(this))
        AlertDialog.Builder(this)
            .setTitle(R.string.theme_dialog_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                val selected = options[which].id
                dialog.dismiss()
                if (selected != ThemeManager.getTheme(this)) {
                    ThemeManager.setTheme(this, selected)
                    recreate()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
