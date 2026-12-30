package com.example.codereader

data class Clip(
    val id: Long = 0L,
    val content: String,
    val source: String,
    val createdAt: Long = 0L,
    val type: String = TYPE_TEXT,
    val fileName: String? = null,
    val mimeType: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val displayName: String? = null,
) {
    val isFromPhone: Boolean get() = source == SOURCE_PHONE
    val isImage: Boolean get() = type == TYPE_IMAGE
    val isVideo: Boolean get() = type == TYPE_VIDEO
    val isFile: Boolean get() = type == TYPE_FILE

    companion object {
        const val SOURCE_PHONE = "phone"
        const val SOURCE_COMPUTER = "computer"
        const val TYPE_TEXT = "text"
        const val TYPE_IMAGE = "image"
        const val TYPE_VIDEO = "video"
        const val TYPE_FILE = "file"
    }
}

data class ClipValidation(
    val content: String?,
    val error: String?,
) {
    val isValid: Boolean get() = content != null
}

object ClipValidator {
    const val MAX_CONTENT_LENGTH = 500_000

    /**
     * Normalizes line endings and validates clipboard text. The text itself is kept
     * exactly as pasted (indentation and blank lines are preserved).
     */
    fun validate(raw: String?): ClipValidation {
        val normalized = (raw ?: "").replace("\r\n", "\n").replace('\r', '\n')
        val error = when {
            normalized.trim().isEmpty() -> "Text is required"
            normalized.length > MAX_CONTENT_LENGTH ->
                "Text is too long (max $MAX_CONTENT_LENGTH characters)"
            else -> null
        }
        return if (error != null) {
            ClipValidation(content = null, error = error)
        } else {
            ClipValidation(content = normalized, error = null)
        }
    }
}
