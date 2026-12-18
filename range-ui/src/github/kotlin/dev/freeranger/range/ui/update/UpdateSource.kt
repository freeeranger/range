package dev.freeranger.range.ui.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * One build of an app, as CI describes it in `<app>.json` beside the APK on a GitHub release:
 * a stable release's (tagged `<app>-v1.2.0`) or the single rolling `nightly` pre-release's.
 */
internal data class UpdateManifest(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    /** Recent changes to the app, newest first, each with the version code it arrived in. */
    val changes: List<Pair<Long, String>>,
) {
    /** What's new since [installed], newest first. */
    fun changesSince(installed: Long): List<String> = changes.filter { it.first > installed }.map { it.second }

    companion object {
        fun parse(json: String, base: String): UpdateManifest {
            val root = JSONObject(json)
            val changes = root.optJSONArray("changes") ?: JSONArray()
            return UpdateManifest(
                versionCode = root.getLong("versionCode"),
                versionName = root.getString("versionName"),
                apkUrl = base + root.getString("apk"),
                sha256 = root.getString("sha256"),
                changes = (0 until changes.length()).map { i ->
                    changes.getJSONObject(i).let { it.getLong("code") to it.getString("text") }
                },
            )
        }
    }
}

/** Reads releases from the repository's GitHub page. Plain HTTPS: no account, no library. */
internal object UpdateSource {
    private const val REPO = "freeeranger/range"

    /** The newest build of [app] on [channel], or null if there's none (or the channel is Off). */
    suspend fun latest(app: String, channel: UpdateChannel): UpdateManifest? = withContext(Dispatchers.IO) {
        when (channel) {
            UpdateChannel.Off -> null
            UpdateChannel.Nightly -> manifest(app, tag = "nightly")
            UpdateChannel.Stable -> {
                // Newest first. Every app's releases share the repository, so pick this app's by tag.
                val releases = JSONArray(get("https://api.github.com/repos/$REPO/releases?per_page=100"))
                val tag = (0 until releases.length()).map { releases.getJSONObject(it) }
                    .firstOrNull { !it.optBoolean("draft") && !it.optBoolean("prerelease") && it.getString("tag_name").startsWith("$app-v") }
                    ?.getString("tag_name")
                tag?.let { manifest(app, it) }
            }
        }
    }

    private fun manifest(app: String, tag: String): UpdateManifest {
        val base = "https://github.com/$REPO/releases/download/$tag/"
        return UpdateManifest.parse(get("$base$app.json"), base)
    }

    /** Downloads the APK to [to], reporting whole percents, and checks it is the one CI built. */
    suspend fun download(manifest: UpdateManifest, to: File, onPercent: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val connection = open(manifest.apkUrl)
        try {
            val total = connection.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            to.parentFile?.mkdirs()
            connection.inputStream.use { input ->
                to.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    var percent = -1
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        read += n
                        val now = if (total > 0) (read * 100 / total).toInt() else 0
                        if (now != percent) {
                            percent = now
                            onPercent(now)
                        }
                    }
                }
            }
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!sha.equals(manifest.sha256, ignoreCase = true)) {
                to.delete()
                throw IOException("Downloaded APK doesn't match its checksum")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun get(url: String): String {
        val connection = open(url)
        try {
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** Opens [url], following GitHub's redirects to where release files are stored. */
    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Range")
        connection.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream, */*")
        if (connection.responseCode !in 200..299) {
            val code = connection.responseCode
            connection.disconnect()
            throw IOException("HTTP $code for $url")
        }
        return connection
    }
}
