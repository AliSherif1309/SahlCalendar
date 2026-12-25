package com.sahl.calendar

import android.app.Activity
import android.content.Intent
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.Executors

/** Release metadata is untrusted input. Only the repository's release assets are accepted. */
object Updater {
    private const val REPO = "AliSherif1309/SahlCalendar"
    private const val ENDPOINT = "https://api.github.com/repos/$REPO/releases/latest"
    internal const val WEB_LATEST_URL = "https://github.com/$REPO/releases/latest"
    private val worker = Executors.newSingleThreadExecutor()

    data class Release(val tag: String, val apk: String, val page: String, val notes: String)
    internal data class HttpResponse(val code: Int, val body: String = "", val location: String? = null, val finalUrl: String? = null)

    fun compareVersions(left: String, right: String): Int? {
        fun parse(s: String): List<Int>? {
            if (!s.matches(Regex("[vV]?[0-9]+(?:\\.[0-9]+)*"))) return null
            return s.removePrefix("v").removePrefix("V").split('.').map { it.toIntOrNull() ?: return null }
        }
        val a = parse(left) ?: return null
        val b = parse(right) ?: return null
        for (i in 0 until maxOf(a.size, b.size)) {
            val c = (a.getOrElse(i) { 0 }).compareTo(b.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    fun validAsset(value: String): Boolean = try {
        val u = URI(value)
        u.scheme == "https" && u.host == "github.com" && u.port == -1 && u.userInfo == null &&
            u.query == null && u.fragment == null && u.rawPath.startsWith("/$REPO/releases/download/") &&
            !u.rawPath.contains('%') && !u.rawPath.contains('\\') && u.rawPath.split('/').none { it == "." || it == ".." }
    } catch (_: Exception) {
        false
    }

    fun parseRelease(json: String): Release {
        val o = JSONObject(json)
        val tag = o.getString("tag_name")
        require(compareVersions(tag, tag) != null && !o.optBoolean("draft") && !o.optBoolean("prerelease"))
        val assets = o.getJSONArray("assets")
        val expected = "SahlCalendar-v${tag.removePrefix("v").removePrefix("V")}.apk"
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull {
            it.optString("name") == expected &&
                it.optString("state", "uploaded") == "uploaded" &&
                validAsset(it.optString("browser_download_url"))
        }?.getString("browser_download_url") ?: throw IOException("No signed release asset")
        require(URI(apk).rawPath == "/$REPO/releases/download/$tag/$expected")
        val notes = o.optString("body").lineSequence()
            .firstOrNull { it.isNotBlank() && !it.trim().startsWith("#") }
            ?.trim()?.take(400).orEmpty()
        return Release(tag, apk, "https://github.com/$REPO/releases/tag/$tag", notes)
    }

    internal fun parseTagFromReleaseUrl(url: String): String? {
        val marker = "/releases/tag/"
        val idx = url.indexOf(marker)
        if (idx < 0) return null
        val raw = url.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore('/')
            .trim()
        return raw.takeIf { it.isNotEmpty() && compareVersions(it, it) != null }
    }

    internal fun buildReleaseFromTag(tag: String): Release {
        require(compareVersions(tag, tag) != null)
        val normalized = tag.removePrefix("v").removePrefix("V")
        val expected = "SahlCalendar-v$normalized.apk"
        val apk = "https://github.com/$REPO/releases/download/$tag/$expected"
        require(validAsset(apk))
        return Release(tag, apk, "https://github.com/$REPO/releases/tag/$tag", "")
    }

    private fun connection(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 8000
        readTimeout = 8000
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "SahlCalendar-Android")
    }

    private fun readBodyBounded(c: HttpURLConnection): String {
        val bytes = c.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val b = ByteArray(8192)
            while (true) {
                val n = input.read(b)
                if (n < 0) break
                if (out.size() + n > 1024 * 1024) throw IOException("Response too large")
                out.write(b, 0, n)
            }
            out.toByteArray()
        }
        return String(bytes, Charsets.UTF_8)
    }

    internal fun fetchWithFallback(
        apiRequest: () -> HttpResponse,
        webLatestRequest: () -> HttpResponse,
    ): Release {
        val apiError: Throwable? = try {
            val resp = apiRequest()
            if (resp.code == 200) return parseRelease(resp.body)
            IOException("Release check failed (HTTP ${resp.code})")
        } catch (e: Exception) {
            e
        }

        return try {
            val webResp = webLatestRequest()
            val candidateUrl = when {
                webResp.code in 300..399 -> webResp.location
                webResp.code == 200 -> webResp.finalUrl
                else -> null
            }
            val tag = candidateUrl?.let(::parseTagFromReleaseUrl)
                ?: throw apiError ?: IOException("Release check failed (HTTP ${webResp.code})")
            buildReleaseFromTag(tag)
        } catch (e: Exception) {
            throw apiError ?: e
        }
    }

    private fun fetch(): Release = fetchWithFallback(
        apiRequest = {
            val c = connection(ENDPOINT)
            try {
                val code = c.responseCode
                val body = if (code == 200) readBodyBounded(c) else ""
                HttpResponse(code = code, body = body, location = c.getHeaderField("Location"), finalUrl = c.url?.toString())
            } finally {
                c.disconnect()
            }
        },
        webLatestRequest = {
            val c = (URL(WEB_LATEST_URL).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("User-Agent", "SahlCalendar-Android")
            }
            try {
                HttpResponse(code = c.responseCode, location = c.getHeaderField("Location"), finalUrl = c.url?.toString())
            } finally {
                c.disconnect()
            }
        },
    )

    fun check(activity: Activity, callback: (Result<Release?>) -> Unit) {
        worker.execute {
            val result = runCatching {
                fetch().let { r ->
                    if ((compareVersions(r.tag, BuildConfig.VERSION_NAME) ?: 0) > 0) r else null
                }
            }
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) callback(result)
            }
        }
    }

    fun openPage(activity: Activity, release: Release) {
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.page)))
        }
    }
}
