package com.nova.browser.remote

import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RemoteServerTest {

    private var server: RemoteServer? = null

    @After
    fun stopServer() {
        server?.stop()
        server = null
    }

    @Test
    fun `pairing flow serves the page, accepts a link and rejects script urls`() {
        val received = mutableListOf<String>()
        val remote = RemoteServer(
            { received += it },
            { listOf("سبيستون" to "https://example.com/cartoon") }
        )
        server = remote
        val port = remote.start() ?: run {
            fail("RemoteServer.start() returned null")
            return
        }
        val base = "http://127.0.0.1:$port"

        val page = get("$base/")
        assertEquals(200, page.status)
        assertNotNull("pairing page should have a Content-Type", page.contentType)
        assertTrue(
            "expected an HTML page, was ${page.contentType}",
            page.contentType!!.startsWith("text/html")
        )
        assertTrue(
            "page should invite the phone to open the link on the TV",
            page.body.contains("افتح على التلفاز")
        )
        assertTrue("page should list the saved site", page.body.contains("سبيستون"))
        assertTrue("page should show the address it was reached on", page.body.contains(base))

        val preview = Paths.get("build", "pairing-preview.html")
        Files.createDirectories(preview.parent)
        Files.write(preview, page.body.toByteArray(StandardCharsets.UTF_8))

        val post = post(
            "$base/send",
            "url=https%3A%2F%2Fexample.com%2Fwatch%3Fv%3D1&x=1"
        )
        assertEquals(303, post.status)
        assertTrue(
            "expected a redirect to the sent page, was ${post.location}",
            post.location!!.endsWith("/sent?ok=1")
        )
        assertEquals(listOf("https://example.com/watch?v=1"), received)

        val rejected = get("$base/send?u=javascript%3Aalert(1)")
        assertEquals(303, rejected.status)
        assertTrue(
            "expected the failure page, was ${rejected.location}",
            rejected.location!!.endsWith("/sent?ok=0")
        )
        assertEquals("a rejected link must not reach the app", 1, received.size)

        val health = get("$base/healthz")
        assertEquals(200, health.status)
        assertEquals("ok", health.body)

        val sent = get("$base/sent?ok=1")
        assertEquals(200, sent.status)
        assertTrue(
            "sent page should offer another link",
            sent.body.contains("إرسال رابط آخر")
        )

        val missing = get("$base/nope")
        assertEquals(404, missing.status)
    }

    private fun get(url: String): Response {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.requestMethod = "GET"
        return read(connection)
    }

    private fun post(url: String, body: String): Response {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty(
            "Content-Type",
            "application/x-www-form-urlencoded"
        )
        connection.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
        return read(connection)
    }

    private fun read(connection: HttpURLConnection): Response {
        return try {
            val status = connection.responseCode
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() } ?: ""
            Response(
                status,
                connection.getHeaderField("Content-Type"),
                connection.getHeaderField("Location"),
                body
            )
        } finally {
            connection.disconnect()
        }
    }

    private data class Response(
        val status: Int,
        val contentType: String?,
        val location: String?,
        val body: String
    )

    private companion object {
        const val TIMEOUT_MS = 5_000
    }
}
