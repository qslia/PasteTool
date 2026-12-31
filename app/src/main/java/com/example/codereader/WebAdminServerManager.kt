package com.example.codereader

import android.content.Context
import android.content.Intent
import fi.iki.elonen.NanoHTTPD
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

/**
 * Starts, stops and exposes the address of the local web admin server.
 */
object WebAdminServerManager {

    const val ACTION_STATE_CHANGED = "com.example.codereader.WEB_ADMIN_STATE_CHANGED"
    const val ACTION_DATA_CHANGED = "com.example.codereader.WEB_ADMIN_DATA_CHANGED"

    private const val PREFS_NAME = "web_admin_prefs"
    private const val KEY_TOKEN = "token"
    private const val KEY_EASY_USERNAME = "easy_username"
    private const val KEY_EASY_PASSWORD = "easy_password"
    private const val HTML_ASSET = "web_admin.html"
    private const val PORT_START = 8080
    private const val PORT_COUNT = 10

    private val lock = Any()

    @Volatile
    private var server: WebAdminServer? = null

    @Volatile
    private var serverUrl: String? = null

    @Volatile
    private var lastError: String? = null

    fun isRunning(): Boolean = server != null

    fun currentUrl(): String? = serverUrl

    fun currentEasyUrl(): String? = serverUrl?.substringBefore('?')

    fun lastError(): String? = lastError

    fun getEasyCredentials(context: Context): Pair<String, String>? {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val username = prefs.getString(KEY_EASY_USERNAME, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val password = prefs.getString(KEY_EASY_PASSWORD, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return username to password
    }

    fun setEasyCredentials(context: Context, username: String, password: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EASY_USERNAME, username)
            .putString(KEY_EASY_PASSWORD, password)
            .apply()
    }

    fun start(context: Context): Boolean {
        val appContext = context.applicationContext
        synchronized(lock) {
            if (server != null) {
                return true
            }
            lastError = null
            try {
                val ip = findLocalIpv4()
                    ?: throw IllegalStateException(
                        "Not connected to Wi-Fi or hotspot; cannot start Web Admin"
                    )
                val html = appContext.assets.open(HTML_ASSET)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
                val token = getOrCreateToken(appContext)
                val dbHelper = ClipDbHelper(appContext)

                var lastFailure: IOException? = null
                for (offset in 0 until PORT_COUNT) {
                    val port = PORT_START + offset
                    val candidate = WebAdminServer(ip, port, dbHelper, token, html, appContext) {
                        notifyDataChanged(appContext)
                    }
                    try {
                        candidate.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
                        server = candidate
                        serverUrl = "http://$ip:$port/?token=$token"
                        notifyState(appContext)
                        return true
                    } catch (e: IOException) {
                        lastFailure = e
                        runCatching { candidate.stop() }
                    }
                }
                dbHelper.close()
                throw IllegalStateException(
                    "Ports $PORT_START-${PORT_START + PORT_COUNT - 1} are all in use",
                    lastFailure,
                )
            } catch (e: Exception) {
                server = null
                serverUrl = null
                lastError = e.message ?: "Start failed"
                notifyState(appContext)
                return false
            }
        }
    }

    fun stop(context: Context) {
        val appContext = context.applicationContext
        synchronized(lock) {
            val current = server
            server = null
            serverUrl = null
            lastError = null
            if (current != null) {
                runCatching { current.stop() }
                runCatching { current.closeDatabase() }
            }
            notifyState(appContext)
        }
    }

    private fun getOrCreateToken(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString(KEY_TOKEN, null)?.let { return it }
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString(KEY_TOKEN, token).apply()
        return token
    }

    private fun findLocalIpv4(): String? {
        return try {
            val candidates = mutableListOf<Pair<String, String>>()
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val networkInterface = interfaces.nextElement()
                if (!networkInterface.isUp || networkInterface.isLoopback) {
                    continue
                }
                val addresses = networkInterface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val address = addresses.nextElement()
                    if (address is Inet4Address &&
                        !address.isLoopbackAddress &&
                        address.isSiteLocalAddress
                    ) {
                        val host = address.hostAddress ?: continue
                        candidates += networkInterface.name.orEmpty() to host
                    }
                }
            }
            val preferred = candidates.firstOrNull { (name, _) ->
                val lowerName = name.lowercase()
                lowerName.startsWith("wlan") ||
                    lowerName.startsWith("ap") ||
                    lowerName.contains("swlan") ||
                    lowerName.contains("softap")
            } ?: candidates.firstOrNull()
            preferred?.second
        } catch (e: Exception) {
            null
        }
    }

    private fun notifyState(context: Context) {
        context.sendBroadcast(
            Intent(ACTION_STATE_CHANGED).setPackage(context.packageName)
        )
    }

    private fun notifyDataChanged(context: Context) {
        context.sendBroadcast(
            Intent(ACTION_DATA_CHANGED).setPackage(context.packageName)
        )
    }
}
