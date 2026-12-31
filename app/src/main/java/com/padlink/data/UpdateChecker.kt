package com.padlink.data

import com.padlink.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class AppUpdateInfo(
    val versionTag: String,
    val releaseNotes: String,
    val downloadUrl: String
)

object UpdateChecker {
    private const val RELEASES_API_URL =
        "https://api.github.com/repos/Pranava19/PadLink/releases/latest"
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 5_000

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(RELEASES_API_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "PadLink/$currentVersion")
            }

            if (conn.responseCode != HttpURLConnection.HTTP_OK) return@withContext null

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val rawTag = json.optString("tag_name").trim()
            if (rawTag.isEmpty()) return@withContext null

            val latestClean = rawTag.removePrefix("v").removePrefix("V")
            val currentClean = currentVersion.removePrefix("v").removePrefix("V")
            if (!isNewerVersion(latestClean, currentClean)) return@withContext null

            val htmlUrl = json.optString("html_url").trim()
            val notes = json.optString("body").trim().take(360)

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    val download = asset.optString("browser_download_url")
                    if (name.endsWith(".apk", ignoreCase = true) && download.isNotBlank()) {
                        apkUrl = download
                        break
                    }
                }
            }

            val finalUrl = apkUrl ?: htmlUrl
            if (finalUrl.isBlank()) return@withContext null

            AppUpdateInfo(
                versionTag = if (rawTag.startsWith("v", ignoreCase = true)) rawTag else "v$rawTag",
                releaseNotes = notes,
                downloadUrl = finalUrl
            )
        } catch (_: Exception) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    internal fun isNewerVersion(latest: String, current: String): Boolean {
        val latestParts = parseVersionParts(latest)
        val currentParts = parseVersionParts(current)
        if (latestParts.isEmpty() || currentParts.isEmpty()) return false
        val maxLen = maxOf(latestParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val l = latestParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        val numericPrefix = version.substringBefore('-').substringBefore('+')
        return numericPrefix.split('.')
            .mapNotNull { it.trim().toIntOrNull() }
    }
}
