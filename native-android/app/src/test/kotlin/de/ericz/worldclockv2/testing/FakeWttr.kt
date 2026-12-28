package de.ericz.worldclockv2.testing

import de.ericz.worldclockv2.data.HttpClient
import de.ericz.worldclockv2.data.HttpResponse
import java.io.IOException
import java.net.URL
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** In-memory stand-in for a wttr.in server. */
class FakeWttr(
    var status: Int = 200,
    var offline: Boolean = false,
    /**
     * The JSON answer. By default a trimmed real response of
     * `wttr.in/Berlin?format=j1&lang=de` for 2026-10-03, to which the UV
     * indexes and moon phases were added by hand.
     */
    var body: String = resourceText("/fixtures/wttr_berlin_de.json"),
    /** Dates the days of the answer from this one on, as a server would answer then. */
    var today: LocalDate? = null,
) : HttpClient {
    /** When set, requests wait for it before they are answered. */
    var hold: CompletableDeferred<Unit>? = null
    val requests = mutableListOf<URL>()

    override suspend fun get(url: URL): HttpResponse {
        requests += url
        hold?.await()
        if (offline) throw IOException("offline")
        return if (status == 200) HttpResponse(200, (today?.let(::datedFrom) ?: body).encodeToByteArray())
        else HttpResponse(status, "location not found".encodeToByteArray())
    }

    private fun datedFrom(today: LocalDate): String {
        val answer = Json.parseToJsonElement(body).jsonObject
        val days = answer.getValue("weather").jsonArray.mapIndexed { index, day ->
            JsonObject(day.jsonObject + ("date" to JsonPrimitive("${today.plusDays(index.toLong())}")))
        }
        return JsonObject(answer + ("weather" to JsonArray(days))).toString()
    }
}
