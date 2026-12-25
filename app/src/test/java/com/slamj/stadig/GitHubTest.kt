package com.slamj.stadig

import okhttp3.mockwebserver.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** A small stand-in for GitHub and the server that has its files. */
class GitHubTest {
    private val apk = ByteArray(200_000) { (it * 7).toByte() }
    private val sum = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private val files = MockWebServer().apply { dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = MockResponse().setBody(okio.Buffer().write(apk)) }; start() }
    private var tag = "v1.0.15"; private var digest = "sha256:$sum"; private var size = apk.size; private var code = 200; private var name = "stadig.apk"
    private val server = MockWebServer().apply { dispatcher = object : Dispatcher() { override fun dispatch(request: RecordedRequest) = when {
        request.getHeader("Authorization") != "Bearer k" -> MockResponse().setResponseCode(401)
        code != 200 -> MockResponse().setResponseCode(code)
        request.path == "/repos/SlamJ/workout-app/releases/latest" -> MockResponse().setBody("""{"tag_name":"$tag","body":"Now with updates\r\n","assets":[{"name":"notes.txt","url":"x","size":1},{"name":"$name","url":"${url("/asset/1")}","size":$size,"digest":"$digest"}]}""")
        request.path == "/asset/1" && request.getHeader("Accept") == "application/octet-stream" -> MockResponse().setResponseCode(302).setHeader("Location", files.url("/file"))
        else -> MockResponse().setResponseCode(500)
    } }; start() }
    private val hub = GitHub(server.url("").toString().trimEnd('/')) { "k" }
    private val to = File.createTempFile("update", ".apk")
    @After fun stop() { server.shutdown(); files.shutdown(); to.delete() }
    private fun error(f: () -> Unit) = try { f(); throw AssertionError("no error") } catch (e: WebError) { e }

    @Test fun fetches_the_newest_and_keeps_the_key_at_home() {
        val r = hub.newest()!!; assertEquals(15, r.number); assertEquals("Now with updates", r.notes)
        hub.fetch(r, to); assertArrayEquals(apk, to.readBytes())
        assertNull(files.takeRequest().getHeader("Authorization"))
    }
    @Test fun refuses_a_file_that_is_not_right() {
        digest = "sha256:" + "0".repeat(64); error { hub.fetch(hub.newest()!!, to) }; assertFalse(to.exists())
        digest = "sha256:$sum"; size = apk.size - 1; error { hub.fetch(hub.newest()!!, to) }; assertFalse(to.exists())
        size = apk.size + 1; error { hub.fetch(hub.newest()!!, to) }; assertFalse(to.exists())
    }
    @Test fun ignores_releases_it_does_not_know() {
        for (t in listOf("v2.0.1", "1.0.x", "v1.0.15-beta")) { tag = t; assertNull(t, hub.newest()) }
        tag = "v1.0.15"; name = "source.zip"; assertNull(hub.newest())
    }
    @Test fun tells_a_bad_key_from_a_bad_day() {
        assertTrue(GitHub.refused(error { GitHub(server.url("").toString().trimEnd('/')) { "other" }.newest() }))
        code = 404; assertTrue(GitHub.refused(error { hub.newest() }))
        code = 503; assertFalse(GitHub.refused(error { hub.newest() }))
        assertTrue(GitHub.isKey("github_pat_" + "a1B2_".repeat(10))); assertFalse(GitHub.isKey("github_pat_short")); assertFalse(GitHub.isKey("x\nghp_" + "a".repeat(30)))
    }
}
