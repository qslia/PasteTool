package com.example.codereader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.UUID

data class SavedImage(
    val fileName: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
)

data class SavedVideo(
    val fileName: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val sizeBytes: Long,
)

data class SavedFile(
    val fileName: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

/**
 * Stores images, videos and generic files shared through Paste Tool in the app's
 * private files directory (`filesDir/media`). Stored media/files are returned to the
 * webpage through the token-protected media endpoint and copied to the phone clipboard
 * through the FileProvider.
 */
object ClipMedia {
    const val MAX_UPLOAD_BYTES = 4L * 1024 * 1024 * 1024
    const val MAX_IMAGE_BYTES = MAX_UPLOAD_BYTES
    const val MAX_VIDEO_BYTES = MAX_UPLOAD_BYTES
    const val MAX_FILE_BYTES = MAX_UPLOAD_BYTES
    private const val BYTES_PER_GB = 1024L * 1024 * 1024
    private const val MEDIA_DIR_NAME = "media"
    private const val MAX_SERVED_FILE_NAME_LENGTH = 120
    private const val MAX_DISPLAY_NAME_LENGTH = 200

    private val genericFileExtensions = mapOf(
        "application/pdf" to "pdf",
        "application/zip" to "zip",
        "application/vnd.rar" to "rar",
        "application/x-7z-compressed" to "7z",
        "application/x-tar" to "tar",
        "application/gzip" to "gz",
        "application/vnd.android.package-archive" to "apk",
        "text/plain" to "txt",
        "text/markdown" to "md",
        "text/csv" to "csv",
        "application/json" to "json",
        "application/xml" to "xml",
        "text/html" to "html",
        "application/msword" to "doc",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.ms-powerpoint" to "ppt",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
    )

    private val fileNamePattern = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]*$")

    private val heifBrands = setOf(
        "heic", "heix", "hevc", "hevx", "heim", "heis", "hevm", "hevs",
        "heif", "mif1", "msf1", "avif", "avis",
    )

    private val videoExtensions = mapOf(
        "video/mp4" to "mp4",
        "video/webm" to "webm",
        "video/quicktime" to "mov",
        "video/x-matroska" to "mkv",
        "video/matroska" to "mkv",
        "video/3gpp" to "3gp",
        "video/x-msvideo" to "avi",
        "video/avi" to "avi",
        "video/x-m4v" to "m4v",
    )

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
        thumbnailFileFor(context, fileName).delete()
    }

    private fun thumbnailFileFor(context: Context, fileName: String): File =
        File(mediaDir(context), "thumb_$fileName.jpg")

    /**
     * Returns a cached preview frame for a stored video (created from the first key
     * frame and saved as a JPEG next to the video), or null when no frame is available.
     */
    @Synchronized
    fun videoThumbnail(context: Context, fileName: String, maxWidth: Int = 720): Bitmap? {
        if (!isValidFileName(fileName)) {
            return null
        }
        val file = fileFor(context, fileName)
        if (!file.exists() || !file.isFile) {
            return null
        }
        val thumbFile = thumbnailFileFor(context, fileName)
        if (thumbFile.exists() && thumbFile.length() > 0L) {
            BitmapFactory.decodeFile(thumbFile.absolutePath)?.let { return it }
        }

        val retriever = MediaMetadataRetriever()
        val frame: Bitmap? = try {
            retriever.setDataSource(file.absolutePath)
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime()
        } catch (e: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
        if (frame == null) {
            return null
        }
        val scaled = if (frame.width > maxWidth && frame.width > 0) {
            val ratio = maxWidth.toFloat() / frame.width
            val targetHeight = (frame.height * ratio).toInt().coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(frame, maxWidth, targetHeight, true)
            if (resized !== frame) {
                frame.recycle()
            }
            resized
        } else {
            frame
        }
        runCatching {
            thumbFile.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            }
        }
        return scaled
    }

    /**
     * Returns the cached JPEG preview file for a stored video, generating it on first use.
     */
    fun videoThumbnailFile(context: Context, fileName: String): File? {
        videoThumbnail(context, fileName) ?: return null
        val thumbFile = thumbnailFileFor(context, fileName)
        return thumbFile.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    /**
     * Streams an image from [input] into the media directory (up to [maxBytes]), validates
     * its dimensions with BitmapFactory and returns the stored file name, mime type and
     * decoded dimensions. Throws IllegalArgumentException with a user-readable message
     * when the image is empty, too large or not a supported image.
     */
    fun saveImage(
        context: Context,
        input: InputStream,
        maxBytes: Long = MAX_IMAGE_BYTES,
    ): SavedImage {
        val dir = mediaDir(context)
        val tempFile = File(dir, "upload_${UUID.randomUUID()}.tmp")
        var total = 0L
        try {
            tempFile.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) {
                        break
                    }
                    total += read
                    if (total > maxBytes) {
                        throw IllegalArgumentException(
                            "Image is too large (max ${maxSizeLabel(maxBytes)})"
                        )
                    }
                    output.write(buffer, 0, read)
                }
            }
            require(total > 0L) { "Image is empty" }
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
                sizeBytes = total,
            )
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    /**
     * Streams a video from [input] into the media directory (up to [maxBytes]) and reads
     * its metadata with [MediaMetadataRetriever]. Throws IllegalArgumentException with a
     * user-readable message when the video is too large or not playable.
     */
    fun saveVideo(
        context: Context,
        input: InputStream,
        mimeHint: String? = null,
        maxBytes: Long = MAX_VIDEO_BYTES,
    ): SavedVideo {
        val dir = mediaDir(context)
        val tempFile = File(dir, "upload_${UUID.randomUUID()}.tmp")
        var total = 0L
        try {
            tempFile.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) {
                        break
                    }
                    total += read
                    if (total > maxBytes) {
                        throw IllegalArgumentException(
                            "Video is too large (max ${maxSizeLabel(maxBytes)})"
                        )
                    }
                    output.write(buffer, 0, read)
                }
            }
            require(total > 0L) { "Video is empty" }
            return finalizeVideo(context, tempFile, total, mimeHint)
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    /**
     * Streams a generic file from [input] into the media directory (up to [maxBytes]),
     * preserving its original display name for the conversation and keeping a safe
     * generated name on disk. Throws IllegalArgumentException when the file is empty
     * or too large.
     */
    fun saveFile(
        context: Context,
        input: InputStream,
        displayName: String? = null,
        mimeHint: String? = null,
        maxBytes: Long = MAX_FILE_BYTES,
    ): SavedFile {
        val dir = mediaDir(context)
        val tempFile = File(dir, "upload_${UUID.randomUUID()}.tmp")
        var total = 0L
        try {
            tempFile.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) {
                        break
                    }
                    total += read
                    if (total > maxBytes) {
                        throw IllegalArgumentException(
                            "File is too large (max ${maxSizeLabel(maxBytes)})"
                        )
                    }
                    output.write(buffer, 0, read)
                }
            }
            require(total > 0L) { "File is empty" }
            val safeName = sanitizeDisplayName(displayName)
            val ext = fileExtensionFor(safeName, mimeHint)
            val fileName = "file_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
            val target = File(dir, fileName)
            if (!tempFile.renameTo(target)) {
                tempFile.copyTo(target, overwrite = true)
                tempFile.delete()
            }
            return SavedFile(
                fileName = fileName,
                displayName = safeName,
                mimeType = resolveFileMimeType(mimeHint, safeName),
                sizeBytes = total,
            )
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    private fun maxSizeLabel(maxBytes: Long): String =
        if (maxBytes >= BYTES_PER_GB && maxBytes % BYTES_PER_GB == 0L) {
            "${maxBytes / BYTES_PER_GB} GB"
        } else {
            "${maxBytes / (1024L * 1024L)} MB"
        }

    fun sanitizeDisplayName(raw: String?): String {
        val base = raw.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
        val cleaned = base
            .filter { it >= ' ' && it != '\u007f' }
            .take(MAX_DISPLAY_NAME_LENGTH)
            .trim()
        return cleaned.ifEmpty { "file" }
    }

    private fun normalizeMime(hint: String?): String? =
        hint
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.takeIf { mime ->
                mime.matches(Regex("^[a-z0-9!#&^_.+-]+/[a-z0-9!#&^_.+-]+$")) &&
                    mime != "application/octet-stream"
            }

    private fun resolveFileMimeType(hint: String?, displayName: String): String {
        normalizeMime(hint)?.let { return it }
        return mimeTypeForFileName(displayName)
    }

    private fun fileExtensionFor(displayName: String, mimeHint: String?): String {
        if (displayName.contains('.')) {
            val fromName = displayName.substringAfterLast('.', "")
                .lowercase(Locale.ROOT)
                .takeIf { it.matches(Regex("^[a-z0-9]{1,10}$")) }
            if (fromName != null) {
                return fromName
            }
        }
        val normalized = normalizeMime(mimeHint) ?: return "bin"
        return genericFileExtensions[normalized] ?: "bin"
    }

    private fun finalizeVideo(
        context: Context,
        tempFile: File,
        sizeBytes: Long,
        mimeHint: String?,
    ): SavedVideo {
        val retriever = MediaMetadataRetriever()
        val duration: Long
        val width: Int
        val height: Int
        try {
            retriever.setDataSource(tempFile.absolutePath)
            duration = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a valid video", e)
        } finally {
            runCatching { retriever.release() }
        }
        // Some containers/codecs do not expose every metadata key; accept the file if
        // at least one of duration or dimensions was read.
        if (duration <= 0L && width <= 0 && height <= 0) {
            throw IllegalArgumentException("Not a valid video")
        }
        val mime = mimeHint
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.startsWith("video/") }
            ?: "video/mp4"
        val ext = videoExtensions[mime] ?: "mp4"
        val fileName = "vid_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
        val target = File(mediaDir(context), fileName)
        if (!tempFile.renameTo(target)) {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
        }
        return SavedVideo(
            fileName = fileName,
            mimeType = mime,
            width = width,
            height = height,
            durationMs = duration,
            sizeBytes = sizeBytes,
        )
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
     * Checks common image signatures (PNG, JPEG, GIF, BMP, WebP, HEIF/HEIC, AVIF) so
     * images can still be recognized when a clipboard reports a generic or missing MIME
     * type.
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
            val box = String(header, 4, 4, Charsets.US_ASCII)
            if (box == "ftyp") {
                val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
                if (brand in heifBrands) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Checks common video container signatures (MP4/MOV/3GP, WebM/Matroska, AVI).
     */
    fun looksLikeVideo(header: ByteArray): Boolean {
        if (header.size < 12) {
            return false
        }
        // WebM / Matroska: EBML header.
        if (header[0] == 0x1A.toByte() &&
            header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() &&
            header[3] == 0xA3.toByte()
        ) {
            return true
        }
        // AVI: RIFF....AVI
        val riff = String(header, 0, 4, Charsets.US_ASCII)
        if (riff == "RIFF" && String(header, 8, 4, Charsets.US_ASCII) == "AVI ") {
            return true
        }
        // MP4 / MOV / 3GP / M4V: ....ftyp box (but not HEIF/AVIF images).
        val box = String(header, 4, 4, Charsets.US_ASCII)
        if (box == "ftyp" && !looksLikeImage(header)) {
            return true
        }
        return false
    }

    fun mimeTypeForFileName(fileName: String): String = when (
        fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    ) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic", "heif" -> "image/heic"
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "mkv" -> "video/x-matroska"
        "3gp" -> "video/3gpp"
        "avi" -> "video/x-msvideo"
        "pdf" -> "application/pdf"
        "zip" -> "application/zip"
        "rar" -> "application/vnd.rar"
        "7z" -> "application/x-7z-compressed"
        "tar" -> "application/x-tar"
        "gz" -> "application/gzip"
        "apk" -> "application/vnd.android.package-archive"
        "txt", "log" -> "text/plain"
        "md" -> "text/markdown"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js" -> "application/javascript"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "epub" -> "application/epub+zip"
        else -> "application/octet-stream"
    }

    private fun extensionForMime(mime: String): String = when (mime.lowercase(Locale.ROOT)) {
        "image/png" -> "png"
        "image/jpeg", "image/jpg" -> "jpg"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "image/bmp" -> "bmp"
        "image/heic", "image/heif" -> "heic"
        else -> "png"
    }
}
