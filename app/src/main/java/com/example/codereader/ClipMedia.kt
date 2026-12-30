package com.example.codereader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.UUID

data class SavedImage(
    val fileName: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
)

/**
 * Stores images shared through Paste Tool in the app's private files directory
 * (`filesDir/media`). Images are returned to the webpage through the token-protected
 * media endpoint and copied to the phone clipboard through the FileProvider.
 */
object ClipMedia {
    const val MAX_IMAGE_BYTES = 10 * 1024 * 1024
    private const val MEDIA_DIR_NAME = "media"
    private const val MAX_SERVED_FILE_NAME_LENGTH = 120

    private val fileNamePattern = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]*$")

    fun mediaDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, MEDIA_DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun fileFor(context: Context, fileName: String): File = File(mediaDir(context), fileName)

    fun isValidFileName(fileName: String): Boolean =
        fileName.isNotEmpty() &&
            fileName.length <= MAX_SERVED_FILE_NAME_LENGTH &&
            fileNamePattern.matches(fileName) &&
            !fileName.contains("..")

    fun deleteFile(context: Context, fileName: String?) {
        if (fileName.isNullOrEmpty() || !isValidFileName(fileName)) {
            return
        }
        fileFor(context, fileName).delete()
    }

    /**
     * Validates image bytes, stores them in the media directory and returns the stored
     * file name, mime type and decoded dimensions. Throws IllegalArgumentException with
     * a user-readable message when the bytes are not a supported image.
     */
    fun saveImage(context: Context, bytes: ByteArray): SavedImage {
        require(bytes.isNotEmpty()) { "Image is empty" }
        require(bytes.size <= MAX_IMAGE_BYTES) {
            "Image is too large (max ${MAX_IMAGE_BYTES / (1024 * 1024)} MB)"
        }

        val dir = mediaDir(context)
        val tempFile = File(dir, "upload_${UUID.randomUUID()}.tmp")
        tempFile.writeBytes(bytes)
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempFile.absolutePath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            require(width > 0 && height > 0) { "Not a valid image" }
            val mime = bounds.outMimeType
                ?.takeIf { it.startsWith("image/") }
                ?: "image/png"
            val fileName = "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.${extensionForMime(mime)}"
            val target = File(dir, fileName)
            if (!tempFile.renameTo(target)) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }
            return SavedImage(
                fileName = fileName,
                mimeType = mime,
                width = width,
                height = height,
            )
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    /**
     * Decodes a stored image scaled down so neither side exceeds [maxDimension] pixels,
     * keeping memory use small for large screenshots.
     */
    fun decodeBitmap(context: Context, fileName: String, maxDimension: Int = 1280): Bitmap? {
        if (!isValidFileName(fileName)) {
            return null
        }
        val file = fileFor(context, fileName)
        if (!file.exists() || !file.isFile) {
            return null
        }
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null
            }
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension ||
                bounds.outHeight / sampleSize > maxDimension
            ) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Checks common image signatures (PNG, JPEG, GIF, BMP, WebP, HEIF/HEIC) so images
     * can still be recognized when a clipboard reports a generic or missing MIME type.
     */
    fun looksLikeImage(header: ByteArray): Boolean {
        if (header.size < 2) {
            return false
        }
        if (header.size >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()
        ) {
            return true
        }
        if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte()) {
            return true
        }
        if (header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
            return true
        }
        if (header.size >= 6) {
            val gif = String(header, 0, 6, Charsets.US_ASCII)
            if (gif == "GIF87a" || gif == "GIF89a") {
                return true
            }
        }
        if (header.size >= 12) {
            val riff = String(header, 0, 4, Charsets.US_ASCII)
            val webp = String(header, 8, 4, Charsets.US_ASCII)
            if (riff == "RIFF" && webp == "WEBP") {
                return true
            }
            val ftyp = String(header, 4, 4, Charsets.US_ASCII)
            if (ftyp == "ftyp") {
                return true
            }
        }
        return false
    }

    fun mimeTypeForFileName(fileName: String): String = when (
        fileName.substringAfterLast('.', "").lowercase()
    ) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic", "heif" -> "image/heic"
        else -> "application/octet-stream"
    }

    private fun extensionForMime(mime: String): String = when (mime.lowercase()) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "image/bmp" -> "bmp"
        "image/heic", "image/heif" -> "heic"
        else -> "png"
    }
}
