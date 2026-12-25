package com.slamj.stadig

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A version on GitHub. [number] is the last part of 1.0.x, [url] is where its APK is, [notes] what is new. */
class Release(val number: Int, val url: String, val size: Long, val digest: String, val notes: String) { val name get() = "1.0.$number" }

/** Reads the releases of this app. The repository is private, so it needs a key that may read it. */
class GitHub(private val api: String, private val key: () -> String?) {
    /** The newest version, or null when there is none with an APK. */
    fun newest(): Release? {
        val r = JSONObject(open("$api/repos/SlamJ/workout-app/releases/latest", "application/vnd.github+json").use { String(it.readNBytes(4_000_000)) })
        val number = VERSION.matchEntire(r.getString("tag_name"))?.groupValues?.get(1)?.toInt() ?: return null
        val files = r.getJSONArray("assets")
        return (0 until files.length()).map { files.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }?.let { Release(number, it.getString("url"), it.getLong("size"), it.optString("digest"), if (r.isNull("body")) "" else r.optString("body").trim()) }
    }

    /** Fetches the APK, and leaves no file behind if it isn't exactly what GitHub says it is. */
    fun fetch(r: Release, to: File) {
        if (r.size > BIGGEST) throw WebError("The new version is too big.")
        val sum = MessageDigest.getInstance("SHA-256"); var got = 0L; var whole = false
        try {
            open(r.url, "application/octet-stream").use { from -> to.outputStream().use { out ->
                val part = ByteArray(65536)
                while (got <= r.size) { val n = from.read(part); if (n < 0) break; got += n; sum.update(part, 0, n); out.write(part, 0, n) }
            } }
            whole = got == r.size && (!r.digest.startsWith("sha256:") || r.digest == "sha256:" + sum.digest().joinToString("") { "%02x".format(it) })
        } finally { if (!whole) to.delete() }
        if (!whole) throw WebError("The new version didn't arrive in one piece.")
    }

    /** Follows redirects by hand: the files are on another server, which must never see the key. */
    private fun open(address: String, accept: String): InputStream {
        val home = URL(api); var url = URL(address)
        repeat(5) {
            if (url.protocol != home.protocol) throw WebError("GitHub sent an unsafe address.")
            val c = url.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false; c.connectTimeout = 15_000; c.readTimeout = 30_000
            c.setRequestProperty("Accept", accept); c.setRequestProperty("User-Agent", "stadig-app/1.0")
            if (url.authority == home.authority) c.setRequestProperty("Authorization", "Bearer ${key().orEmpty()}")
            val code = c.responseCode; val next = c.getHeaderField("Location")
            if (code == 200) return c.inputStream
            c.disconnect()
            when {
                code in 300..399 && next != null -> url = URL(url, next)
                code == 401 -> throw WebError("GitHub doesn't accept the key. It may have run out. Make a new one.", code)
                code == 403 || code == 404 -> throw WebError("The key can't see the releases. It needs workout-app under repository access, and Contents set to read-only.", code)
                else -> throw WebError("GitHub doesn't answer right now. Try again later.", code)
            }
        }
        throw WebError("GitHub doesn't answer right now. Try again later.")
    }

    companion object {
        private val VERSION = Regex("v?1\\.0\\.(\\d{1,8})"); private val KEY = Regex("(github_pat_|ghp_)[A-Za-z0-9_]{20,250}")
        private const val BIGGEST = 200_000_000L
        fun isKey(s: String) = KEY.matches(s)
        /** Whether it was the key that was refused, and not the connection. */
        fun refused(e: Exception) = e is WebError && e.code in listOf(401, 403, 404)
    }
}

class WebError(message: String, val code: Int = 0) : java.io.IOException(message)
