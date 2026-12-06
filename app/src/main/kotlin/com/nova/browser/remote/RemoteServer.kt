package com.nova.browser.remote

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * A tiny LAN-only HTTP server for the pairing page. A phone opens the QR address, submits a
 * URL, and [onLink] gets it on the server's worker thread; the caller hops to the UI thread.
 *
 * Deliberately hand-written around [ServerSocket]: the app needs six routes and no framework,
 * and every request is small, so bounds on the head and body are enough to keep a hostile or
 * broken client from exhausting the process.
 */
class RemoteServer(
    private val onLink: (String) -> Unit,
    private val favorites: () -> List<Pair<String, String>>,
    private val asset: (String) -> ByteArray? = { null }
) {

    /** A server with no saved sites, for callers that only need the send route. */
    constructor(onLink: (String) -> Unit) : this(onLink, { emptyList<Pair<String, String>>() })

    @Volatile private var running = false
    private var serverSocket: ServerSocket? = null
    private var worker: ExecutorService? = null
    @Volatile private var boundPort = 0

    /** Binds the first free port in [port]'s small range, then an ephemeral one. */
    @Synchronized
    fun start(port: Int = DEFAULT_PORT): Int? {
        stop()
        for (candidate in port..port + PORT_TRIES) {
            bind(candidate)?.let { return it }
        }
        return bind(0)
    }

    @Synchronized
    fun stop() {
        running = false
        serverSocket?.closeQuietly()
        serverSocket = null
        worker?.shutdownNow()
        worker = null
        boundPort = 0
    }

    private fun bind(candidate: Int): Int? {
        val socket = ServerSocket()
        try {
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(candidate))
        } catch (e: IOException) {
            socket.closeQuietly()
            return null
        }
        boundPort = socket.localPort
        serverSocket = socket
        running = true
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "remote-link-worker").apply { isDaemon = true }
        }
        worker = executor
        Thread({ acceptLoop(socket, executor) }, "remote-link-server").apply {
            isDaemon = true
            start()
        }
        return boundPort
    }

    private fun acceptLoop(socket: ServerSocket, executor: ExecutorService) {
        while (running) {
            val client = try {
                socket.accept()
            } catch (e: IOException) {
                break
            }
            try {
                executor.execute { serve(client) }
            } catch (e: RejectedExecutionException) {
                client.closeQuietly()
            }
        }
    }

    private fun serve(client: Socket) {
        try {
            client.use { socket ->
                socket.soTimeout = TIMEOUT_MS
                val request = readRequest(BufferedInputStream(socket.getInputStream())) ?: return
                val output = BufferedOutputStream(socket.getOutputStream())
                route(request, output)
            }
        } catch (e: Exception) {
            // A client that disconnects mid-request is normal; the socket is closed by use().
        }
    }

    private fun route(request: Request, output: OutputStream) {
        val path = request.target.substringBefore('?').ifEmpty { "/" }
        when {
            request.method == "GET" && path == "/" -> respondHtml(
                output, 200, "OK", PairingPage.page(pageAddress(request), favorites())
            )
            request.method == "POST" && path == "/send" -> sendLink(request, output)
            request.method == "GET" && path == "/send" -> sendLink(request, output)
            request.method == "GET" && path == "/sent" -> {
                val ok = request.param("ok") == "1"
                respondHtml(
                    output, 200, "OK",
                    PairingPage.sent(ok, request.param("h"), request.param("m") == "1")
                )
            }
            // The page's own font and logo. A fixed name pattern keeps the route away from the
            // rest of the APK's assets. They never change within a build, so the phone may cache them.
            request.method == "GET" && path.startsWith("/a/") -> {
                val name = path.removePrefix("/a/")
                val bytes = if (ASSET_NAME.matches(name)) asset(name) else null
                if (bytes == null) {
                    respond(output, 404, "Not Found", "text/plain; charset=utf-8", "not found")
                } else {
                    respond(
                        output, 200, "OK", assetContentType(name), bytes,
                        listOf("Cache-Control" to "public, max-age=86400")
                    )
                }
            }
            request.method == "GET" && path == "/healthz" ->
                respond(output, 200, "OK", "text/plain; charset=utf-8", "ok")
            request.method == "GET" && path == "/favicon.ico" ->
                respond(output, 204, "No Content", null, "")
            else -> respondHtml(output, 404, "Not Found", "<!doctype html><html><body>404</body></html>")
        }
    }

    private fun sendLink(request: Request, output: OutputStream) {
        val raw = request.param("url") ?: request.param("u")
        val url = RemoteLink.clean(raw)
        if (url == null) {
            redirect(output, "/sent?ok=0")
            return
        }
        try {
            onLink(url)
        } catch (e: Exception) {
            // The app-side handler must not be able to kill the server; the phone still learns
            // that the link arrived.
        }
        // The confirmation can say what is happening: a media URL plays as it is, a page still has
        // to be worked out on the TV, and either way the phone is shown which host it sent.
        val direct = RemoteLink.target(url) == RemoteLink.Target.PLAYER
        val host = try { java.net.URI(url).host.orEmpty() } catch (e: Exception) { "" }
        var location = "/sent?ok=1&m=" + (if (direct) "1" else "0")
        if (host.isNotEmpty()) location += "&h=" + URLEncoder.encode(host, Charsets.UTF_8.name())
        redirect(output, location)
    }

    private fun assetContentType(name: String): String =
        if (name.endsWith(".woff2")) "font/woff2" else "image/png"


    /**
     * The address the phone used to reach this page. The request's Host header is the honest
     * answer (it works for loopback, LAN IPs and port forwarding alike); the device's own LAN
     * address is only a fallback for clients that send no Host header.
     */
    private fun pageAddress(request: Request): String {
        val authority = request.header("host")?.takeIf { HOST_HEADER.matches(it) }
        if (authority != null) {
            // The Host header already carries the port the phone dialled; keep it verbatim.
            return if (authority.contains(':')) "http://$authority/" else "http://$authority:$boundPort/"
        }
        val host = LanAddress.ipv4() ?: "127.0.0.1"
        return "http://$host:$boundPort/"
    }

    private fun respondHtml(output: OutputStream, status: Int, reason: String, html: String) {
        respond(output, status, reason, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun redirect(output: OutputStream, location: String) {
        respond(
            output, 303, "See Other", "text/html; charset=utf-8", ByteArray(0),
            listOf("Location" to location)
        )
    }

    private fun respond(
        output: OutputStream,
        status: Int,
        reason: String,
        contentType: String?,
        body: String,
        extraHeaders: List<Pair<String, String>> = emptyList()
    ) = respond(output, status, reason, contentType, body.toByteArray(Charsets.UTF_8), extraHeaders)

    private fun respond(
        output: OutputStream,
        status: Int,
        reason: String,
        contentType: String?,
        bytes: ByteArray,
        extraHeaders: List<Pair<String, String>> = emptyList()
    ) {
        val head = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Connection: close\r\n")
            if (contentType != null) append("Content-Type: ").append(contentType).append("\r\n")
            extraHeaders.forEach { (name, value) ->
                append(name).append(": ").append(value).append("\r\n")
            }
            append("Content-Length: ").append(bytes.size).append("\r\n")
            append("\r\n")
        }
        output.write(head.toByteArray(Charsets.ISO_8859_1))
        if (bytes.isNotEmpty()) output.write(bytes)
        output.flush()
    }

    private fun readRequest(input: InputStream): Request? {
        val requestLine = readLine(input, MAX_HEADER_BYTES) ?: return null
        if (requestLine.isBlank()) return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) return null
        var used = requestLine.toByteArray(Charsets.UTF_8).size + 2
        val headers = mutableMapOf<String, String>()
        while (true) {
            val remaining = MAX_HEADER_BYTES - used
            if (remaining <= 0) return null
            val line = readLine(input, remaining) ?: return null
            used += line.toByteArray(Charsets.UTF_8).size + 2
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
            }
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        if (length < 0 || length > MAX_BODY_BYTES) return null
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n <= 0) return null
            read += n
        }
        return Request(parts[0].uppercase(), parts[1], String(body, Charsets.UTF_8), headers)
    }

    private fun readLine(input: InputStream, limit: Int): String? {
        if (limit <= 0) return null
        val out = ByteArrayOutputStream()
        while (out.size() < limit) {
            val b = input.read()
            if (b == -1) return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val end = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, end, Charsets.UTF_8)
            }
            out.write(b)
        }
        return null
    }

    private data class Request(
        val method: String,
        val target: String,
        val body: String,
        val headers: Map<String, String> = emptyMap()
    ) {

        /** A request header by lower-case name, or null. */
        fun header(name: String): String? = headers[name.lowercase()]

        /** A URL-encoded parameter from the query string, then from a POST body. */
        fun param(key: String): String? {
            val query = target.substringAfter('?', "")
            return parse(query, key) ?: parse(body, key)
        }

        private fun parse(encoded: String, key: String): String? {
            if (encoded.isEmpty()) return null
            for (part in encoded.split('&')) {
                val equals = part.indexOf('=')
                val name = if (equals < 0) part else part.substring(0, equals)
                if (name != key) continue
                val value = if (equals < 0) "" else part.substring(equals + 1)
                return try {
                    URLDecoder.decode(value, Charsets.UTF_8.name())
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
            return null
        }
    }

    private fun Socket.closeQuietly() {
        try {
            close()
        } catch (e: IOException) {
            // already gone
        }
    }

    private fun ServerSocket.closeQuietly() {
        try {
            close()
        } catch (e: IOException) {
            // already gone
        }
    }

    private companion object {
        const val DEFAULT_PORT = 8899
        const val PORT_TRIES = 10
        const val TIMEOUT_MS = 10_000
        const val MAX_HEADER_BYTES = 8 * 1024
        const val MAX_BODY_BYTES = 8 * 1024

        /** Names the page may fetch: a flat file name with one known extension, no path parts. */
        val ASSET_NAME = Regex("^[a-z0-9][a-z0-9-]*\\.(woff2|png)$")

        /** A Host header the page may echo: a plain host or host:port, nothing injectable. */
        val HOST_HEADER = Regex("^[A-Za-z0-9.\\-]{1,253}(:[0-9]{1,5})?$")
    }
}
