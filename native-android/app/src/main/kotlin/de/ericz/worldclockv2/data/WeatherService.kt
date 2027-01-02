package de.ericz.worldclockv2.data

import android.util.Log
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.time.isWithin
import de.ericz.worldclockv2.util.DartDateTime
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.decodeUtf8
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartJson
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

enum class WeatherFailure {
    /** The server could not be reached, e.g. because the device is offline. */
    Network,

    /**
     * The server answered with an error or unreadable data, e.g. for a city
     * wttr.in does not know.
     */
    Server,
}

/**
 * Outcome of a refresh: the newest available report (possibly from the cache)
 * and why fetching a fresh one failed, if it did.
 */
data class WeatherResult(val report: WeatherReport? = null, val failure: WeatherFailure? = null) {
    val isFresh: Boolean get() = failure == null
}

class WeatherException(
    val failure: WeatherFailure,
    message: String,
    cause: Throwable? = null,
    /** Whether the server took too long. It may still work on the answer. */
    val isTimeout: Boolean = false,
) : Exception(message, cause)

/** What a server is asked for; without a [lang] the descriptions are English. */
data class WeatherRequest(val server: String, val zone: String, val lang: String? = null) {
    /**
     * Reports are cached per server, place and language, so a changed server
     * or app language never shows the old data as current.
     */
    val cacheKey: String get() = "$server|$zone|${lang ?: "en"}"

    val url: String
        get() = "$server/${encodeZone(zone)}?format=j1" + if (lang == null) "" else "&lang=$lang"

    private companion object {
        private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.!~*'()"

        /** Like Dart's `Uri.encodeComponent`: a space is `%20`, a comma `%2C`. */
        fun encodeZone(zone: String): String = buildString {
            for (byte in zone.encodeToByteArray()) {
                val char = Char(byte.toUByte().toInt())
                if (char in UNRESERVED) append(char) else append("%%%02X".format(Locale.ROOT, byte))
            }
        }
    }
}

/**
 * Loads weather from a wttr.in server and caches the last report of each
 * location so it can be shown while offline.
 */
class WeatherService(
    private val prefs: FlutterPreferences,
    /**
     * Downloads run in it instead of in the page that asked, which may be gone
     * when they finish; the report is then cached for the next time.
     */
    private val scope: CoroutineScope,
    /** Runs one task after another, so no report is lost in the cache. */
    private val io: CoroutineDispatcher,
    private val http: HttpClient,
    private val clock: () -> Instant = Instant::now,
) {
    // Requests that are running, so callers asking for the same place share one.
    private val inFlight = mutableMapOf<WeatherRequest, Deferred<WeatherResult>>()

    private class ServerFailure(val at: Instant, val result: WeatherResult)

    // Requests the server answered last with an error, such as one for too
    // many requests, or not in time, and when.
    private val serverFailures = ConcurrentHashMap<WeatherRequest, ServerFailure>()

    /** Fetches a fresh report, throwing a [WeatherException] on failure. */
    suspend fun fetch(request: WeatherRequest): WeatherReport {
        val body = try {
            withTimeoutOrNull(TIMEOUT_MILLIS) { download(URL(request.url)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: WeatherException) {
            throw e
        } catch (e: Exception) {
            // The connection has limits of its own and can be first.
            throw WeatherException(WeatherFailure.Network, "$e", e, isTimeout = e is SocketTimeoutException)
        } ?: throw WeatherException(WeatherFailure.Network, "timeout", isTimeout = true)
        return withContext(io) {
            try {
                WeatherReport.fromWttr(StrictJson.parseToJsonElement(body.decodeUtf8()), clock(), request.lang)
            } catch (e: IllegalArgumentException) {
                throw WeatherException(WeatherFailure.Server, "invalid data: $e", e)
            }
        }
    }

    /**
     * The body of the answer to a GET request for [start]. Only encrypted
     * servers are asked, and like those of the Flutter app the request follows
     * up to five redirects.
     */
    private suspend fun download(start: URL): ByteArray {
        if (start.protocol != "https") throw IOException("$start is not encrypted")
        var url = start
        val visited = mutableListOf<String>()
        while (true) {
            val response = http.get(url)
            if (response.status == 200) return response.body
            if (response.status !in redirects) {
                throw WeatherException(WeatherFailure.Server, "HTTP ${response.status}")
            }
            val location = response.location ?: throw IOException("Redirect without a location")
            if (visited.size == MAX_REDIRECTS) throw IOException("Too many redirects")
            if (location in visited) throw IOException("Redirect loop")
            visited += location
            url = URL(url, location)
            if (url.protocol == "http") throw WeatherException(WeatherFailure.Server, "$url is not encrypted")
            if (url.protocol != "https") throw IOException("Redirect to $url")
        }
    }

    /**
     * Fetches a fresh report and caches it; falls back to the cached report.
     * Concurrent calls for the same request share one download. Never throws.
     */
    suspend fun refresh(request: WeatherRequest): WeatherResult {
        val download = synchronized(inFlight) {
            inFlight.getOrPut(request) {
                // Started once it is in the map, from which it removes itself.
                scope.async(start = CoroutineStart.LAZY) {
                    try {
                        load(request)
                    } finally {
                        synchronized(inFlight) { inFlight.remove(request) }
                    }
                }
            }
        }
        return download.await()
    }

    /**
     * The result of [request] if the server answered it with an error or not in
     * time less than [RETRY_INTERVAL] ago. Until then only the user may ask it
     * again. A failed connection does not count, since retrying it costs the
     * server nothing.
     */
    fun recentServerFailure(request: WeatherRequest): WeatherResult? =
        serverFailures[request]?.takeIf { isWithin(RETRY_INTERVAL, since = it.at, now = clock()) }?.result

    /**
     * Lets every request be sent again at once, e.g. to a server the user just
     * changed to.
     */
    fun forgetServerFailures() = serverFailures.clear()

    /**
     * The cached report while it is younger than [REFRESH_INTERVAL], otherwise
     * the [recentServerFailure] or a [refresh]. Never throws.
     */
    suspend fun current(request: WeatherRequest): WeatherResult {
        val cached = loadCached(request)
        if (cached != null && cached.isYoungerThan(REFRESH_INTERVAL, clock())) return WeatherResult(cached)
        return recentServerFailure(request) ?: refresh(request)
    }

    private suspend fun load(request: WeatherRequest): WeatherResult {
        serverFailures.remove(request)
        val report = try {
            fetch(request)
        } catch (e: WeatherException) {
            // Offline, an older report in another language beats none at all.
            val result = WeatherResult(loadCached(request) ?: loadAnyCached(request.zone), e.failure)
            if (e.failure == WeatherFailure.Server || e.isTimeout) {
                serverFailures[request] = ServerFailure(clock(), result)
            }
            return result
        }
        store(request.cacheKey, report)
        return WeatherResult(report)
    }

    /** The last cached report for this request, or `null` if none can be read. */
    suspend fun loadCached(request: WeatherRequest): WeatherReport? = withContext(io) {
        readCache()[request.cacheKey]?.let(::readReport)
    }

    /**
     * The newest cached report of [zone] that can be read, from any server or
     * language, including those of version 1.10, which cached them by zone alone.
     */
    private suspend fun loadAnyCached(zone: String): WeatherReport? = withContext(io) {
        readCache().entries
            .filter { (key) -> key == zone || zoneIn(key) == zone }
            .sortedByDescending { (_, entry) -> fetchedAt(entry) }
            .firstNotNullOfOrNull { (_, entry) -> readReport(entry) }
    }

    /**
     * What a [WeatherRequest.cacheKey] has between the server and the language.
     * The name of a custom city can have a `|` in it.
     */
    private fun zoneIn(cacheKey: String): String? {
        val start = cacheKey.indexOf('|') + 1
        val end = cacheKey.lastIndexOf('|')
        return if (start <= end) cacheKey.substring(start, end) else null
    }

    private suspend fun store(key: String, report: WeatherReport) = withContext(io) {
        try {
            val cache = readCache() + (key to report.toJson())
            // Keep only the most recently fetched locations.
            val stale = cache.map { (location, entry) -> location to fetchedAt(entry) }
                .sortedByDescending { (_, time) -> time }
                .drop(MAX_CACHED_LOCATIONS)
                .map { (location) -> location }
            prefs.setString(CACHE_KEY, JsonObject(cache - stale.toSet()).toDartJson())
        } catch (e: IllegalArgumentException) {
            // A failing cache must not hide the fresh report.
            Log.w(TAG, "Could not cache weather", e)
        }
    }

    /**
     * The stored text of the cache and what was read from it last, as parsing
     * all reports to get at one takes a while. Only used on [io].
     */
    private var lastRead: Pair<String, Map<String, JsonElement>>? = null

    internal fun readCache(): Map<String, JsonElement> {
        val stored = prefs.getString(CACHE_KEY) ?: return emptyMap()
        lastRead?.let { (text, cache) -> if (text == stored) return cache }
        return try {
            StrictJson.parseToJsonElement(stored).jsonObject.also { lastRead = stored to it }
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Unreadable weather cache", e)
            emptyMap()
        }
    }

    private fun readReport(entry: JsonElement): WeatherReport? = try {
        WeatherReport.fromJson(entry)
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Unreadable weather report", e)
        null
    }

    /** An unreadable time counts as the oldest. */
    private fun fetchedAt(entry: JsonElement): Instant = try {
        (entry as? JsonObject)?.get("fetchedAt").string?.let { DartDateTime.parse(it).toInstant() }
    } catch (_: IllegalArgumentException) {
        null
    } ?: Instant.MIN

    companion object {
        private const val TAG = "WeatherService"
        const val CACHE_KEY = "weatherCache"

        /**
         * Reports kept in the cache, one per server, place and language.
         * Enough for many favorites and widget cities, so swiping through them
         * does not evict reports needed offline; a report takes about 3 KB.
         */
        const val MAX_CACHED_LOCATIONS = 50

        /** How long a report counts as current. */
        val REFRESH_INTERVAL: Duration = Duration.ofMinutes(15)

        /** How long to wait after a failure before asking again unprompted. */
        val RETRY_INTERVAL: Duration = Duration.ofMinutes(2)

        /** For the whole request, with all redirects. */
        const val TIMEOUT_MILLIS = 15_000L
        private const val MAX_REDIRECTS = 5
        private val redirects = setOf(301, 302, 303, 307, 308)
    }
}
