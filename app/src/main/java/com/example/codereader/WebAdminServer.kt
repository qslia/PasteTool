package com.example.codereader

import android.content.Context
import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.HashMap

/**
 * Local web admin server: serves the paste-tool web page, the clip API and stored media.
 *
 * - POST /api/clips sends text from the computer to the phone (source "computer").
 * - POST /api/clips/image uploads an image from the computer to the phone.
 * - POST /api/clips/video uploads a video from the computer to the phone.
 * - POST /api/clips/file uploads a generic file from the computer to the phone.
 * - Clips saved by the phone app with source "phone" (text, image, video or file) are
 *   returned by GET /api/clips; media/file clips point at GET /api/media/{fileName},
 *   which supports byte ranges so the webpage's video player can seek. Videos also
 *   point at GET /api/thumb/{fileName} for a cached JPEG poster frame.
 * Every API/media request must carry the token generated at start. A browser opening
 * GET / or /index.html without a token gets a login page guarded by the account and
 * password set on the phone, then is redirected to the tokenized conversation URL.
 */
class WebAdminServer(
    hostname: String,
    port: Int,
    private val dbHelper: ClipDbHelper,
    private val token: String,
    private val htmlPage: String,
    private val context: Context,
    private val onDataChanged: () -> Unit,
) : NanoHTTPD(hostname, port) {

    private val dbLock = Any()

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri
        if (!isTokenValid(session)) {
            if (session.method == Method.GET && (uri == "/" || uri == "/index.html")) {
                // Easy no-token entry: ask for the account/password set on the phone
                // before revealing the tokenized private conversation link.
                return handleLoginPage(session, null)
            }
            if (session.method == Method.POST && uri == "/login") {
                return handleLogin(session)
            }
            return if (uri.startsWith("/api/")) {
                jsonError(Response.Status.UNAUTHORIZED, "Invalid token")
            } else {
                newFixedLengthResponse(Response.Status.UNAUTHORIZED, MIME_PLAINTEXT, "Unauthorized")
            }
        }

        return try {
            when {
                session.method == Method.GET && (uri == "/" || uri == "/index.html") -> {
                    val response = newFixedLengthResponse(
                        Response.Status.OK,
                        "text/html; charset=utf-8",
                        htmlPage,
                    )
                    response.addHeader("Cache-Control", "no-store")
                    response
                }
                session.method == Method.GET && uri == "/api/clips" -> handleList()
                session.method == Method.POST && uri == "/api/clips" -> handleCreate(session)
                session.method == Method.POST && uri == "/api/clips/image" ->
                    handleImageCreate(session)
                session.method == Method.POST && uri == "/api/clips/video" ->
                    handleVideoCreate(session)
                session.method == Method.POST && uri == "/api/clips/file" ->
                    handleFileCreate(session)
                session.method == Method.DELETE && uri == "/api/clips" -> handleClear(session)
                session.method == Method.DELETE && CLIP_ITEM_PATH.matches(uri) ->
                    handleDelete(parseId(uri))
                session.method == Method.GET && MEDIA_PATH.matches(uri) ->
                    handleMedia(session, uri)
                session.method == Method.GET && THUMB_PATH.matches(uri) ->
                    handleVideoThumbnail(uri)
                else -> jsonError(Response.Status.NOT_FOUND, "API not found")
            }
        } catch (e: ApiException) {
            jsonError(e.status, e.message ?: "Request failed")
        } catch (e: Exception) {
            jsonError(
                Response.Status.INTERNAL_ERROR,
                "Server error: ${e.message ?: e.javaClass.simpleName}",
            )
        }
    }

    fun closeDatabase() {
        synchronized(dbLock) {
            dbHelper.close()
        }
    }

    private fun isTokenValid(session: IHTTPSession): Boolean {
        val provided = session.parameters["token"]?.firstOrNull() ?: return false
        return MessageDigest.isEqual(
            provided.toByteArray(Charsets.UTF_8),
            token.toByteArray(Charsets.UTF_8),
        )
    }

    private fun handleLoginPage(session: IHTTPSession, errorMessage: String?): Response {
        val zh = session.headers["accept-language"]?.lowercase()?.startsWith("zh") == true
        val configured = WebAdminServerManager.getEasyCredentials(context) != null
        val title = if (zh) "粘贴工具 · 登录" else "Paste Tool · Login"
        val heading = if (zh) "粘贴工具" else "Paste Tool"
        val description = when {
            !configured && zh ->
                "简易入口尚未启用。请先在手机上的 Web Admin 页面设置账号和密码。"
            !configured ->
                "Easy access is not enabled. Set an account and password in Web Admin on the phone first."
            zh -> "请输入手机上设置的账号和密码，登录后会进入带令牌的私密对话链接。"
            else -> "Enter the account and password set in Web Admin on the phone to open the private tokenized conversation link."
        }
        val usernameLabel = if (zh) "账号" else "Account"
        val passwordLabel = if (zh) "密码" else "Password"
        val loginLabel = if (zh) "登录" else "Log in"
        val errorHtml = if (errorMessage.isNullOrEmpty()) {
            ""
        } else {
            "<p class=\"error\">${htmlEscape(errorMessage)}</p>"
        }
        val formHtml = if (configured) {
            """
            <form method="post" action="/login" autocomplete="on">
                <label>$usernameLabel<input name="username" type="text" autocomplete="username" required autofocus></label>
                <label>$passwordLabel<input name="password" type="password" autocomplete="current-password" required></label>
                <button type="submit">$loginLabel</button>
            </form>
            """.trimIndent()
        } else {
            ""
        }
        val html = """
            <!DOCTYPE html>
            <html lang="${if (zh) "zh-CN" else "en"}">
            <head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>$title</title>
            <style>
                body { margin: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif; background: #f5f5f7; color: #222; }
                .card { max-width: 360px; margin: 12vh auto 0; padding: 24px; background: #fff; border: 1px solid #e0e0e0; border-radius: 12px; box-shadow: 0 1px 2px rgba(0,0,0,.04); }
                h1 { margin: 0 0 10px; font-size: 21px; }
                p { margin: 0 0 16px; color: #666; font-size: 14px; line-height: 1.5; }
                label { display: block; margin-bottom: 12px; font-size: 13px; color: #444; }
                input { display: block; width: 100%; box-sizing: border-box; margin-top: 5px; padding: 10px 12px; border: 1px solid #e0e0e0; border-radius: 8px; font-size: 15px; }
                input:focus { outline: 2px solid rgba(98,0,238,.25); border-color: #6200ee; }
                button { width: 100%; height: 42px; border: 0; border-radius: 8px; background: #6200ee; color: #fff; font-size: 15px; cursor: pointer; }
                button:hover { background: #4a00b0; }
                .error { color: #d32f2f; }
            </style>
            </head>
            <body>
            <div class="card">
                <h1>$heading</h1>
                <p>$description</p>
                $errorHtml
                $formHtml
            </div>
            </body>
            </html>
        """.trimIndent()
        return htmlResponse(Response.Status.OK, html)
    }

    private fun handleLogin(session: IHTTPSession): Response {
        val zh = session.headers["accept-language"]?.lowercase()?.startsWith("zh") == true
        val credentials = WebAdminServerManager.getEasyCredentials(context)
        if (credentials == null) {
            val message = if (zh) {
                "简易入口尚未启用。请先在手机上的 Web Admin 页面设置账号和密码。"
            } else {
                "Easy access is not enabled. Set an account and password in Web Admin on the phone first."
            }
            return handleLoginPage(session, message)
        }
        try {
            session.parseBody(HashMap<String, String>())
        } catch (e: Exception) {
            val message = if (zh) "登录请求无效" else "Invalid login request"
            return handleLoginPage(session, message)
        }
        val username = session.parameters["username"]?.firstOrNull().orEmpty()
        val password = session.parameters["password"]?.firstOrNull().orEmpty()
        val userMatches = MessageDigest.isEqual(
            username.toByteArray(Charsets.UTF_8),
            credentials.first.toByteArray(Charsets.UTF_8),
        )
        val passMatches = MessageDigest.isEqual(
            password.toByteArray(Charsets.UTF_8),
            credentials.second.toByteArray(Charsets.UTF_8),
        )
        if (!userMatches || !passMatches) {
            val message = if (zh) "账号或密码错误" else "Incorrect account or password"
            return handleLoginPage(session, message)
        }
        val response = newFixedLengthResponse(Response.Status.FOUND, MIME_PLAINTEXT, "")
        response.addHeader("Location", "/?token=$token")
        response.addHeader("Cache-Control", "no-store")
        return response
    }

    private fun htmlEscape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun htmlResponse(status: Response.IStatus, html: String): Response {
        val response = newFixedLengthResponse(status, "text/html; charset=utf-8", html)
        response.addHeader("Cache-Control", "no-store")
        response.addHeader("X-Frame-Options", "DENY")
        return response
    }

    private fun handleList(): Response {
        val clips = synchronized(dbLock) { dbHelper.getAllClips() }
        val array = JSONArray()
        clips.forEach { array.put(it.toJson()) }
        val response = newFixedLengthResponse(Response.Status.OK, JSON_MIME, array.toString())
        response.addHeader("Cache-Control", "no-store")
        return response
    }

    private fun handleCreate(session: IHTTPSession): Response {
        val json = parseJsonBody(session)
        val validation = ClipValidator.validate(json.stringOrEmpty("content"))
        val content = validation.content
            ?: throw ApiException(
                Response.Status.BAD_REQUEST,
                validation.error ?: "Text is required",
            )
        val created = synchronized(dbLock) {
            dbHelper.insertClip(content, Clip.SOURCE_COMPUTER)
        }
        onDataChanged()
        return jsonResponse(
            Response.Status.OK,
            JSONObject().put("success", true).put("clip", created.toJson()),
        )
    }

    private fun handleImageCreate(session: IHTTPSession): Response {
        val contentType = session.headers["content-type"]
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (!contentType.startsWith("image/")) {
            throw ApiException(Response.Status.BAD_REQUEST, "Only image uploads are supported")
        }
        val length = session.headers["content-length"]?.toLongOrNull() ?: -1L
        if (length <= 0L) {
            throw ApiException(Response.Status.BAD_REQUEST, "Image is empty")
        }
        if (length > ClipMedia.MAX_IMAGE_BYTES) {
            val maxGb = ClipMedia.MAX_IMAGE_BYTES / (1024L * 1024L * 1024L)
            throw ApiException(Response.Status.BAD_REQUEST, "Image is too large (max $maxGb GB)")
        }
        val saved = try {
            // Read exactly Content-Length bytes so HTTP keep-alive connections do not
            // block waiting for the next request.
            val bounded = BoundedInputStream(session.inputStream, length)
            ClipMedia.saveImage(context, bounded)
        } catch (e: IllegalArgumentException) {
            throw ApiException(Response.Status.BAD_REQUEST, e.message ?: "Invalid image")
        }
        val created = try {
            synchronized(dbLock) {
                dbHelper.insertClip(
                    content = "",
                    source = Clip.SOURCE_COMPUTER,
                    type = Clip.TYPE_IMAGE,
                    fileName = saved.fileName,
                    mimeType = saved.mimeType,
                    width = saved.width,
                    height = saved.height,
                    sizeBytes = saved.sizeBytes,
                )
            }
        } catch (e: Exception) {
            ClipMedia.deleteFile(context, saved.fileName)
            throw e
        }
        onDataChanged()
        return jsonResponse(
            Response.Status.OK,
            JSONObject().put("success", true).put("clip", created.toJson()),
        )
    }

    private fun handleVideoCreate(session: IHTTPSession): Response {
        val contentType = session.headers["content-type"]
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (!contentType.startsWith("video/")) {
            throw ApiException(Response.Status.BAD_REQUEST, "Only video uploads are supported")
        }
        val length = session.headers["content-length"]?.toLongOrNull() ?: -1L
        if (length <= 0L) {
            throw ApiException(Response.Status.BAD_REQUEST, "Video is empty")
        }
        if (length > ClipMedia.MAX_VIDEO_BYTES) {
            val maxGb = ClipMedia.MAX_VIDEO_BYTES / (1024L * 1024L * 1024L)
            throw ApiException(Response.Status.BAD_REQUEST, "Video is too large (max $maxGb GB)")
        }
        val saved = try {
            // Read exactly Content-Length bytes: the browser keeps the HTTP/1.1
            // connection alive, so reading until EOF would block forever.
            val bounded = BoundedInputStream(session.inputStream, length)
            ClipMedia.saveVideo(context, bounded, contentType)
        } catch (e: IllegalArgumentException) {
            throw ApiException(Response.Status.BAD_REQUEST, e.message ?: "Invalid video")
        }
        val created = try {
            synchronized(dbLock) {
                dbHelper.insertClip(
                    content = "",
                    source = Clip.SOURCE_COMPUTER,
                    type = Clip.TYPE_VIDEO,
                    fileName = saved.fileName,
                    mimeType = saved.mimeType,
                    width = saved.width,
                    height = saved.height,
                    durationMs = saved.durationMs,
                    sizeBytes = saved.sizeBytes,
                )
            }
        } catch (e: Exception) {
            ClipMedia.deleteFile(context, saved.fileName)
            throw e
        }
        onDataChanged()
        return jsonResponse(
            Response.Status.OK,
            JSONObject().put("success", true).put("clip", created.toJson()),
        )
    }

    private fun handleFileCreate(session: IHTTPSession): Response {
        val contentType = session.headers["content-type"]
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        val rawName = session.parameters["name"]?.firstOrNull()
        val length = session.headers["content-length"]?.toLongOrNull() ?: -1L
        if (length <= 0L) {
            throw ApiException(Response.Status.BAD_REQUEST, "File is empty")
        }
        if (length > ClipMedia.MAX_FILE_BYTES) {
            val maxGb = ClipMedia.MAX_FILE_BYTES / (1024L * 1024L * 1024L)
            throw ApiException(
                Response.Status.BAD_REQUEST,
                "File is too large (max $maxGb GB)",
            )
        }
        val saved = try {
            // Read exactly Content-Length bytes so HTTP keep-alive connections do not
            // block waiting for the next request.
            val bounded = BoundedInputStream(session.inputStream, length)
            ClipMedia.saveFile(context, bounded, rawName, contentType)
        } catch (e: IllegalArgumentException) {
            throw ApiException(Response.Status.BAD_REQUEST, e.message ?: "Invalid file")
        }
        val created = try {
            synchronized(dbLock) {
                dbHelper.insertClip(
                    content = "",
                    source = Clip.SOURCE_COMPUTER,
                    type = Clip.TYPE_FILE,
                    fileName = saved.fileName,
                    mimeType = saved.mimeType,
                    sizeBytes = saved.sizeBytes,
                    displayName = saved.displayName,
                )
            }
        } catch (e: Exception) {
            ClipMedia.deleteFile(context, saved.fileName)
            throw e
        }
        onDataChanged()
        return jsonResponse(
            Response.Status.OK,
            JSONObject().put("success", true).put("clip", created.toJson()),
        )
    }

    private fun handleMedia(session: IHTTPSession, uri: String): Response {
        val fileName = uri.substringAfterLast('/')
        if (!ClipMedia.isValidFileName(fileName)) {
            throw ApiException(Response.Status.BAD_REQUEST, "Invalid file name")
        }
        val file = ClipMedia.fileFor(context, fileName)
        if (!file.exists() || !file.isFile) {
            throw ApiException(Response.Status.NOT_FOUND, "Media not found")
        }
        val mime = ClipMedia.mimeTypeForFileName(fileName)
        val totalLength = file.length()
        val rangeHeader = session.headers["range"]
        val range = parseRange(rangeHeader, totalLength)

        if (rangeHeader != null && range == null) {
            val response = newFixedLengthResponse(
                Response.Status.RANGE_NOT_SATISFIABLE,
                MIME_PLAINTEXT,
                "",
            )
            response.addHeader("Content-Range", "bytes */$totalLength")
            return response
        }

        return if (range != null) {
            val (start, end) = range
            val length = end - start + 1
            val input = FileInputStream(file)
            skipFully(input, start)
            val response = newFixedLengthResponse(
                Response.Status.PARTIAL_CONTENT,
                mime,
                input,
                length,
            )
            response.addHeader("Content-Range", "bytes $start-$end/$totalLength")
            response.addHeader("Accept-Ranges", "bytes")
            response.addHeader("Cache-Control", "private, max-age=3600")
            response.addHeader("Content-Disposition", "inline; filename=\"$fileName\"")
            response
        } else {
            val response = newFixedLengthResponse(
                Response.Status.OK,
                mime,
                FileInputStream(file),
                totalLength,
            )
            response.addHeader("Accept-Ranges", "bytes")
            response.addHeader("Cache-Control", "private, max-age=3600")
            response.addHeader("Content-Disposition", "inline; filename=\"$fileName\"")
            response
        }
    }

    private fun handleVideoThumbnail(uri: String): Response {
        val fileName = uri.substringAfterLast('/')
        if (!ClipMedia.isValidFileName(fileName)) {
            throw ApiException(Response.Status.BAD_REQUEST, "Invalid file name")
        }
        val thumbFile = ClipMedia.videoThumbnailFile(context, fileName)
            ?: throw ApiException(Response.Status.NOT_FOUND, "Thumbnail not found")
        val response = newFixedLengthResponse(
            Response.Status.OK,
            "image/jpeg",
            FileInputStream(thumbFile),
            thumbFile.length(),
        )
        response.addHeader("Cache-Control", "private, max-age=3600")
        return response
    }

    /**
     * Parses a single "bytes=start-end" / "bytes=start-" / "bytes=-suffix" range.
     * Returns null when the header is absent, malformed or unsatisfiable.
     */
    private fun parseRange(rangeHeader: String?, totalLength: Long): Pair<Long, Long>? {
        if (rangeHeader == null || totalLength <= 0L) {
            return null
        }
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=")) {
            return null
        }
        val spec = trimmed.removePrefix("bytes=").substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) {
            return null
        }
        val startPart = spec.substring(0, dash).trim()
        val endPart = spec.substring(dash + 1).trim()
        if (startPart.isEmpty()) {
            val suffix = endPart.toLongOrNull() ?: return null
            if (suffix <= 0L) {
                return null
            }
            val start = (totalLength - suffix).coerceAtLeast(0L)
            return start to (totalLength - 1)
        }
        val start = startPart.toLongOrNull() ?: return null
        if (start < 0L || start >= totalLength) {
            return null
        }
        val end = if (endPart.isEmpty()) {
            totalLength - 1
        } else {
            endPart.toLongOrNull() ?: return null
        }
        if (end < start) {
            return null
        }
        return start to end.coerceAtMost(totalLength - 1)
    }

    private fun skipFully(input: FileInputStream, bytes: Long) {
        var remaining = bytes
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
                continue
            }
            if (input.read() < 0) {
                break
            }
            remaining -= 1L
        }
    }

    private fun handleClear(session: IHTTPSession): Response {
        val source = session.parameters["source"]?.firstOrNull()
        val count = synchronized(dbLock) {
            when (source) {
                null -> dbHelper.deleteAllClips()
                Clip.SOURCE_PHONE -> dbHelper.deleteClipsBySource(Clip.SOURCE_PHONE)
                Clip.SOURCE_COMPUTER -> dbHelper.deleteClipsBySource(Clip.SOURCE_COMPUTER)
                else -> throw ApiException(Response.Status.BAD_REQUEST, "Invalid source")
            }
        }
        onDataChanged()
        return jsonResponse(
            Response.Status.OK,
            JSONObject().put("success", true).put("count", count),
        )
    }

    private fun handleDelete(id: Long): Response {
        val deleted = synchronized(dbLock) { dbHelper.deleteClip(id) }
        if (!deleted) {
            throw ApiException(Response.Status.NOT_FOUND, "Clip not found")
        }
        onDataChanged()
        return jsonResponse(Response.Status.OK, JSONObject().put("success", true))
    }

    private fun parseId(uri: String): Long =
        uri.substringAfterLast('/').toLongOrNull()
            ?: throw ApiException(Response.Status.BAD_REQUEST, "Invalid id")

    private fun parseJsonBody(session: IHTTPSession): JSONObject {
        val body = readBody(session)
        if (body.isBlank()) {
            throw ApiException(Response.Status.BAD_REQUEST, "Request body is empty")
        }
        return try {
            JSONObject(body)
        } catch (e: JSONException) {
            throw ApiException(Response.Status.BAD_REQUEST, "Request body is not valid JSON")
        }
    }

    private fun readBody(session: IHTTPSession): String {
        val bytes = readBodyBytes(session, MAX_JSON_BODY_BYTES)
        return String(bytes, Charsets.UTF_8)
    }

    private fun readBodyBytes(session: IHTTPSession, maxBytes: Int): ByteArray {
        val length = session.headers["content-length"]?.toIntOrNull() ?: 0
        if (length <= 0) {
            return ByteArray(0)
        }
        if (length > maxBytes) {
            val maxMb = maxBytes / (1024 * 1024)
            throw ApiException(
                Response.Status.BAD_REQUEST,
                "Request body is too large (max $maxMb MB)",
            )
        }
        val bytes = ByteArray(length)
        var offset = 0
        val input = session.inputStream
        while (offset < length) {
            val read = input.read(bytes, offset, length - offset)
            if (read < 0) {
                break
            }
            offset += read
        }
        return if (offset == length) bytes else bytes.copyOf(offset)
    }

    private fun Clip.toJson(): JSONObject {
        val json = JSONObject()
            .put("id", id)
            .put("content", content)
            .put("source", source)
            .put("createdAt", createdAt)
            .put("type", type)
        if (isFile && !fileName.isNullOrEmpty()) {
            json.put("name", displayName?.takeIf { it.isNotEmpty() } ?: "file")
            json.put("mimeType", mimeType.orEmpty())
            json.put("sizeBytes", sizeBytes)
            json.put("fileUrl", "/api/media/$fileName")
        } else if ((isImage || isVideo) && !fileName.isNullOrEmpty()) {
            json.put("mimeType", mimeType.orEmpty())
            json.put("width", width)
            json.put("height", height)
            if (isVideo) {
                json.put("durationMs", durationMs)
                json.put("sizeBytes", sizeBytes)
                json.put("mediaUrl", "/api/media/$fileName")
                json.put("thumbnailUrl", "/api/thumb/$fileName")
            } else {
                json.put("imageUrl", "/api/media/$fileName")
            }
        }
        return json
    }

    private fun JSONObject.stringOrEmpty(key: String): String =
        if (isNull(key)) "" else optString(key, "")

    private fun jsonResponse(status: Response.IStatus, body: JSONObject): Response {
        val response = newFixedLengthResponse(status, JSON_MIME, body.toString())
        response.addHeader("Cache-Control", "no-store")
        return response
    }

    private fun jsonError(status: Response.IStatus, message: String): Response =
        jsonResponse(status, JSONObject().put("success", false).put("error", message))

    private class ApiException(
        val status: Response.IStatus,
        message: String,
    ) : Exception(message)

    /**
     * Limits reads to the request's Content-Length so streaming a request body never
     * waits for the next keep-alive request. Closing this wrapper leaves the underlying
     * connection to NanoHTTPD.
     */
    private class BoundedInputStream(
        private val source: InputStream,
        private var remaining: Long,
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) {
                return -1
            }
            val value = source.read()
            if (value >= 0) {
                remaining -= 1L
            }
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (remaining <= 0L) {
                return -1
            }
            val toRead = minOf(length.toLong(), remaining).toInt()
            val read = source.read(buffer, offset, toRead)
            if (read > 0) {
                remaining -= read.toLong()
            }
            return read
        }

        override fun available(): Int =
            minOf(source.available().toLong(), remaining).toInt()

        override fun close() {
            // Do not close the underlying HTTP session stream.
        }
    }

    companion object {
        private const val JSON_MIME = "application/json; charset=utf-8"
        private const val MAX_JSON_BODY_BYTES = 1024 * 1024
        private val CLIP_ITEM_PATH = Regex("^/api/clips/\\d+$")
        private val MEDIA_PATH = Regex("^/api/media/[A-Za-z0-9][A-Za-z0-9_.-]*$")
        private val THUMB_PATH = Regex("^/api/thumb/[A-Za-z0-9][A-Za-z0-9_.-]*$")
    }
}
