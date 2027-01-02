package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.util.readAtMost
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** An answer to a GET request; [location] tells where a redirect leads. */
class HttpResponse(val status: Int, val body: ByteArray = ByteArray(0), val location: String? = null)

/** Sends single GET requests. Tests use one of their own. */
fun interface HttpClient {
    /**
     * Does not follow redirects. Throws an [IOException] if there is no
     * answer and a [WeatherException] if it is far too large; canceling ends
     * the connection.
     */
    suspend fun get(url: URL): HttpResponse
}

/** [HttpClient] with the connections of Android. */
class UrlConnectionClient(private val timeoutMillis: Int = WeatherService.TIMEOUT_MILLIS.toInt()) : HttpClient {
    private val io = Dispatchers.IO.asExecutor()

    override suspend fun get(url: URL): HttpResponse {
        // The first one of a process sets up TLS, which takes time.
        val connection = withContext(Dispatchers.IO) { url.openConnection() as HttpURLConnection }
        connection.instanceFollowRedirects = false
        // Android's own user agent names the model and the build of the phone.
        connection.setRequestProperty("User-Agent", USER_AGENT)
        // Whoever waits is freed by canceling; these end the thread as well,
        // should the connection not notice that.
        // Android tries the addresses of a server one after another, so a
        // second one needs a part of the time.
        connection.connectTimeout = timeoutMillis / 2
        connection.readTimeout = timeoutMillis
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { io.execute(connection::disconnect) }
            io.execute {
                if (!continuation.isActive) return@execute
                try {
                    continuation.resume(connection.read())
                } catch (e: Exception) {
                    continuation.resumeWithException(e)
                }
            }
        }
    }

    private fun HttpURLConnection.read(): HttpResponse {
        val status = responseCode
        val body = (if (status >= HttpURLConnection.HTTP_BAD_REQUEST) errorStream else inputStream)
            ?.use { it.readAtMost(MAX_BODY_BYTES + 1) } ?: ByteArray(0)
        if (body.size > MAX_BODY_BYTES) throw WeatherException(WeatherFailure.Server, "The answer is too large")
        return HttpResponse(status, body, getHeaderField("Location"))
    }

    companion object {
        const val USER_AGENT = "WorldClock"

        /** Once unpacked; wttr.in sends about 50 KB. More could fill the memory of the app. */
        private const val MAX_BODY_BYTES = 1024 * 1024
    }
}
