package com.checkpointalerts.app

import com.checkpointalerts.app.data.TennesseeSource
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * The v1.1/v1.2 list stayed empty on the phone because every download of
 * the THP PDF failed — tn.gov's edge blocks bare automated fetches (HTTP
 * 403 / dropped connections). The download must therefore look like a
 * current Chrome on Android: modern UA plus normal browser headers.
 * These tests run the download against a tiny hand-rolled local HTTP
 * server (plain ServerSocket — no extra modules) and assert the exact
 * request headers the app sends, plus the 403 behavior.
 */
class TennesseeFetchTest {

    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var port: Int = 0
    private val seenHeaders = ConcurrentHashMap<String, String>()

    /** What the next request gets: 200 with a fake PDF, or 403. */
    @Volatile
    private var nextResponseCode: Int = 200

    @Before
    fun startServer() {
        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        port = serverSocket!!.localPort
        acceptThread = thread(start = true, isDaemon = true) {
            try {
                while (!serverSocket!!.isClosed) {
                    val socket = serverSocket!!.accept()
                    socket.use { s ->
                        val reader = BufferedReader(
                            InputStreamReader(s.getInputStream(), Charsets.UTF_8)
                        )
                        // Read the request line + headers until the blank line.
                        var line: String?
                        while (reader.readLine().also { line = it } != null && line!!.isNotEmpty()) {
                            val idx = line!!.indexOf(':')
                            if (idx > 0) {
                                seenHeaders[line!!.substring(0, idx).trim().lowercase()] =
                                    line!!.substring(idx + 1).trim()
                            }
                        }
                        val out = s.getOutputStream()
                        if (nextResponseCode == 200) {
                            val pdf = fakePdfBytes()
                            val head = "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: application/pdf\r\n" +
                                "Content-Length: ${pdf.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            out.write(head.toByteArray(Charsets.UTF_8))
                            out.write(pdf)
                        } else {
                            out.write(
                                ("HTTP/1.1 403 Forbidden\r\n" +
                                    "Content-Length: 0\r\n" +
                                    "Connection: close\r\n\r\n")
                                    .toByteArray(Charsets.UTF_8)
                            )
                        }
                        out.flush()
                    }
                }
            } catch (_: IOException) {
                // Socket closed on teardown.
            }
        }
    }

    @After
    fun stopServer() {
        try {
            serverSocket?.close()
        } catch (_: IOException) {
            // Already closed.
        }
        acceptThread?.join(2000)
    }

    private fun fakePdfBytes(): ByteArray {
        // Just needs to pass the downloader's %PDF + size checks.
        return "%PDF-1.4\n".toByteArray() + ByteArray(2048) { 'x'.code.toByte() }
    }

    @Test
    fun sendsBrowserHeadersAndDownloadsPdf() {
        nextResponseCode = 200
        val bytes = TennesseeSource().downloadUrl("http://127.0.0.1:$port/november.pdf")
        assertNotNull(bytes)
        assertTrue(bytes!!.size > 1000)
        val ua = seenHeaders["user-agent"] ?: ""
        assertTrue("UA should be a current Chrome: $ua", ua.contains("Chrome/142"))
        assertTrue("UA should look mobile: $ua", ua.contains("Mobile Safari"))
        assertTrue(
            "Accept should be browser-like",
            (seenHeaders["accept"] ?: "").contains("text/html")
        )
        assertTrue(
            "Accept-Language should be present",
            (seenHeaders["accept-language"] ?: "").contains("en-US")
        )
        // Note: Sec-Fetch-* / Upgrade-Insecure-Requests are forbidden
        // headers — HttpURLConnection refuses to send them, so they are
        // not set and not asserted here.
    }

    @Test
    fun returnsNullOn403() {
        nextResponseCode = 403
        val bytes = TennesseeSource().downloadUrl("http://127.0.0.1:$port/forbidden.pdf")
        assertNull(bytes)
    }
}
