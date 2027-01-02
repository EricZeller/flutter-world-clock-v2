package de.ericz.worldclockv2.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLStreamHandler
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The connection itself, against a server on this computer. */
class UrlConnectionClientTest {
    private val server = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
    private val url = URL("http://127.0.0.1:${server.localPort}/Berlin%2C%20Mitte?format=j1&lang=de")
    private val client = UrlConnectionClient(timeoutMillis = 5_000)
    private val requests = LinkedBlockingQueue<List<String>>()

    /** What the server sent, once it is on its way. */
    private val answers = LinkedBlockingQueue<String>()

    /** What the server read last from a connection: -1 once the client ended it. */
    private val ends = LinkedBlockingQueue<Int>()

    @After
    fun tearDown() = server.close()

    /** Answers every connection with [answer] and leaves it open if it is [stalled]. */
    private fun serve(answer: ByteArray, stalled: Boolean = false) {
        thread(isDaemon = true) {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: IOException) {
                    return@thread
                }
                thread(isDaemon = true) { socket.use { it.answer(answer, stalled) } }
            }
        }
    }

    private fun Socket.answer(answer: ByteArray, stalled: Boolean) {
        val input = getInputStream()
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
        requests += head.trim().lines()
        getOutputStream().apply { write(answer) }.flush()
        answers += answer.decodeToString()
        if (stalled) ends += try { input.read() } catch (_: IOException) { -1 }
    }

    private fun answer(status: String, body: ByteArray = ByteArray(0), vararg headers: String): ByteArray {
        val lines = listOf("HTTP/1.1 $status", "Content-Length: ${body.size}", "Connection: close") + headers
        return (lines.joinToString("\r\n") + "\r\n\r\n").encodeToByteArray() + body
    }

    @Test
    fun `sends the address as it is and no trace of the phone`() = runBlocking {
        serve(answer("200 OK", "{\"ä\": 1}".encodeToByteArray()))
        val response = client.get(url)
        assertEquals(200, response.status)
        assertEquals("{\"ä\": 1}", response.body.decodeToString())
        assertNull(response.location)

        val request = requests.poll(5, TimeUnit.SECONDS)!!
        assertEquals("GET /Berlin%2C%20Mitte?format=j1&lang=de HTTP/1.1", request.first())
        assertEquals(listOf("User-Agent: WorldClock"), request.filter { it.startsWith("User-Agent", ignoreCase = true) })
    }

    @Test
    fun `reads the body of an error`() = runBlocking {
        serve(answer("404 Not Found", "unknown".encodeToByteArray()))
        val response = client.get(url)
        assertEquals(404, response.status)
        assertEquals("unknown", response.body.decodeToString())
    }

    @Test
    fun `an error without a body is no failure`() = runBlocking {
        serve(answer("503 Service Unavailable"))
        assertEquals(503, client.get(url).status)
    }

    @Test
    fun `does not follow a redirect`() = runBlocking {
        serve(answer("302 Found", ByteArray(0), "Location: /elsewhere"))
        val response = client.get(url)
        assertEquals(302, response.status)
        assertEquals("/elsewhere", response.location)
        assertEquals(1, requests.size)
    }

    @Test
    fun `no server is a failure`() {
        server.close()
        assertThrows(IOException::class.java) { runBlocking { client.get(url) } }
    }

    /** Cancels a request whose server stops after [answer]. */
    private fun cancelAfter(answer: String) = runBlocking {
        serve(answer.encodeToByteArray(), stalled = true)
        val request = launch { client.get(url) }
        assertEquals(answer, withContext(Dispatchers.IO) { answers.poll(5, TimeUnit.SECONDS) })
        // Until the client has read that as well and waits for more.
        delay(200)
        assertTrue(request.isActive)
        val start = System.nanoTime()
        request.cancelAndJoin()
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 3_000)
        assertEquals("the server sees the end", -1, ends.poll(3, TimeUnit.SECONDS))
    }

    @Test
    fun `canceling frees the caller at once and ends the connection`() = cancelAfter("")

    // The length is left out, since the connection of the computer waits for the
    // rest of a body whose length it knows before it ends.
    @Test
    fun `canceling within the body does so as well`() =
        cancelAfter("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n{\"a")

    @Test
    fun `a server that never answers does not hold the thread forever`() {
        serve(ByteArray(0), stalled = true)
        assertThrows(IOException::class.java) { runBlocking { UrlConnectionClient(timeoutMillis = 200).get(url) } }
    }

    @Test
    fun `an answer that is far too large is an error of the server`() {
        serve(answer("200 OK", ByteArray(1024 * 1024 + 1)))
        val error = assertThrows(WeatherException::class.java) { runBlocking { client.get(url) } }
        assertEquals(WeatherFailure.Server, error.failure)
    }

    @Test
    fun `an answer up to that size is read to its end`() = runBlocking {
        val body = ByteArray(1024 * 1024) { it.toByte() }
        serve(answer("200 OK", body))
        assertArrayEquals(body, client.get(url).body)
    }

    @Test
    fun `leaves gzip to the connection`() = runBlocking {
        // Android unpacks an answer only if the app did not ask for gzip
        // itself; the connection of the computer never asks.
        val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(1) } }.toByteArray()
        serve(answer("200 OK", zipped, "Content-Encoding: gzip"))
        assertArrayEquals(zipped, client.get(url).body)
        val request = requests.poll(5, TimeUnit.SECONDS)!!
        assertTrue(request.none { it.startsWith("Accept-Encoding", ignoreCase = true) })
    }

    /** Answers without any server and notes the [thread] that opened it. */
    private class FakeConnection(url: URL) : HttpURLConnection(url) {
        val thread: Thread = Thread.currentThread()

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy() = false

        override fun getResponseCode() = 200

        override fun getInputStream() = ByteArrayInputStream(ByteArray(0))
    }

    private fun connectionOf(client: UrlConnectionClient): FakeConnection {
        var opened: FakeConnection? = null
        val handler = object : URLStreamHandler() {
            override fun openConnection(url: URL) = FakeConnection(url).also { opened = it }
        }
        runBlocking { client.get(URL(null, "https://example.org/", handler)) }
        return opened!!
    }

    @Test
    fun `connecting to one address only gets half of the time`() {
        val connection = connectionOf(UrlConnectionClient())
        assertEquals(7_500, connection.connectTimeout)
        assertEquals(15_000, connection.readTimeout)
    }

    @Test
    fun `the thread that asks does not open the connection`() {
        // The first one of the app sets up TLS, which takes time.
        assertNotSame(Thread.currentThread(), connectionOf(client).thread)
    }
}
