package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.resourceText
import java.io.IOException
import java.net.URL
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/** In-memory stand-in for a wttr.in server. */
class FakeWttr(
    var status: Int = 200,
    var offline: Boolean = false,
    /**
     * Trimmed real response of `wttr.in/Berlin?format=j1&lang=de` for
     * 2026-10-03. The UV indexes and moon phases are made up.
     */
    var body: String = resourceText("/fixtures/wttr_berlin_de.json"),
) : HttpClient {
    /** When set, requests wait for it before they are answered. */
    var hold: CompletableDeferred<Unit>? = null
    val requests = mutableListOf<URL>()

    override suspend fun get(url: URL): HttpResponse {
        requests += url
        hold?.await()
        if (offline) throw IOException("offline")
        return if (status == 200) HttpResponse(200, body.encodeToByteArray())
        else HttpResponse(status, "location not found".encodeToByteArray())
    }
}

/** A service that asks this server. */
fun HttpClient.service(
    prefs: FlutterPreferences,
    scope: CoroutineScope,
    io: CoroutineDispatcher,
    clock: () -> Instant = Instant::now,
) = WeatherService(prefs, scope, io, this, clock)
