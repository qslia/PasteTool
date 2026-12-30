package com.example.codereader

import fi.iki.elonen.NanoHTTPD
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Local web admin server: serves the paste-tool web page and the clip API.
 *
 * The webpage posts clips with source "computer" (send to phone). Clips saved by the
 * phone app with source "phone" are returned by GET /api/clips and shown on the webpage.
 * Every request must carry the token generated at start.
 */
class WebAdminServer(
    hostname: String,
    port: Int,
    private val dbHelper: ClipDbHelper,
    private val token: String,
    private val htmlPage: String,
    private val onDataChanged: () -> Unit,
) : NanoHTTPD(hostname, port) {

    private val dbLock = Any()

    override fun serve(session: IHTTPSession): Response {
        if (!isTokenValid(session)) {
            return if (session.uri.startsWith("/api/")) {
                jsonError(Response.Status.UNAUTHORIZED, "Invalid token")
            } else {
                newFixedLengthResponse(Response.Status.UNAUTHORIZED, MIME_PLAINTEXT, "Unauthorized")
            }
        }

        val uri = session.uri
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
                session.method == Method.DELETE && uri == "/api/clips" -> handleClear(session)
                session.method == Method.DELETE && CLIP_ITEM_PATH.matches(uri) ->
                    handleDelete(parseId(uri))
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
        val length = session.headers["content-length"]?.toIntOrNull() ?: 0
        if (length <= 0) {
            return ""
        }
        if (length > MAX_BODY_BYTES) {
            throw ApiException(Response.Status.BAD_REQUEST, "Request body is too large")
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
        return String(bytes, 0, offset, Charsets.UTF_8)
    }

    private fun Clip.toJson(): JSONObject =
        JSONObject()
            .put("id", id)
            .put("content", content)
            .put("source", source)
            .put("createdAt", createdAt)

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

    companion object {
        private const val JSON_MIME = "application/json; charset=utf-8"
        private const val MAX_BODY_BYTES = 1024 * 1024
        private val CLIP_ITEM_PATH = Regex("^/api/clips/\\d+$")
    }
}
