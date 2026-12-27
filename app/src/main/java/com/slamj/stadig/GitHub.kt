package com.slamj.stadig

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A version on GitHub. [number] is the last part of 1.0.x, [url] is where its APK is, [notes] what is new. */
class Release(val number: Int, val url: String, val size: Long, val digest: String, val notes: String) { val name get() = "1.0.$number" }

/** Reads the releases of this app. They are public, so it needs no account and sends nothing about you. */
class GitHub(private val api: String) {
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

    /** Android follows redirects by itself, but never from https to http. */
    private fun open(address: String, accept: String): InputStream {
        val url = URL(address)
        if (url.protocol != URL(api).protocol) throw WebError("The new version came from the wrong place.")
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("Accept", accept); c.setRequestProperty("User-Agent", "stadig-app/1.0")
        if (c.responseCode == 200) return c.inputStream
        c.disconnect()
        throw WebError("Can't look for updates right now. Try again later.")
    }

    private companion object {
        val VERSION = Regex("v?1\\.0\\.(\\d{1,8})")
        const val BIGGEST = 200_000_000L
    }
}

class WebError(message: String) : java.io.IOException(message)
