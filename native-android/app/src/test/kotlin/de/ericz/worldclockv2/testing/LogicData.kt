package de.ericz.worldclockv2.testing

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.time.utcOffset
import de.ericz.worldclockv2.util.PlaceNames
import de.ericz.worldclockv2.util.StrictJson
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.TimeZone
import kotlinx.serialization.json.jsonArray

/** The data the app ships with, read from the repository, so no Android is needed. */
object LogicData {
    val languages = listOf("en", "de", "es", "fr", "pt")

    val timeZones: TimeZones by lazy { TimeZones(repositoryFile("assets/data/timezones.tzf").readBytes()) }

    val cities: List<City> by lazy {
        StrictJson.parseToJsonElement(repositoryFile("assets/data/cities.json").readText())
            .jsonArray.map(City::fromJson)
    }

    private val names = HashMap<String, PlaceNames>()

    fun placeNames(language: String): PlaceNames = names.getOrPut(language) {
        PlaceNames.load(language, timeZones) { path -> File("src/main/assets/$path").readText() }
    }

    fun city(name: String): City = cities.first { it.name == name }
}

/** The UTC offsets of a device in [timeZone], whatever zone the tests run in. */
fun offsetsOf(timeZone: String): (Instant) -> Duration =
    { instant -> LogicData.timeZones.utcOffset(timeZone, instant) }

/** Runs [block] on a device in the zone [id] of Java. */
inline fun <T> withDeviceZone(id: String, block: () -> T): T {
    val before = TimeZone.getDefault()
    TimeZone.setDefault(TimeZone.getTimeZone(id))
    try {
        return block()
    } finally {
        TimeZone.setDefault(before)
    }
}
