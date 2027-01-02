package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.compareNames
import de.ericz.worldclockv2.util.double
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.string
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The bundled cities as tool/generate_cities.dart writes them. If one of these
 * fails after editing cities.json by hand, run the generator.
 */
class CitiesTest {
    private val cities = StrictJson.parseToJsonElement(repositoryFile("assets/data/cities.json").readText())
        .jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String): String = get(key).string!!

    private fun describe(city: JsonObject) = "${city.text("name")}, ${city.text("country")}"

    /** What City's equals compares, and so what tells favorites apart. */
    private fun identity(city: JsonObject) =
        "${city.text("name")}|${city.text("country")}|${city.text("timeZone")}"

    private fun <T> repeated(values: List<T>) =
        values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys

    @Test
    fun `are hundreds of cities in nearly every country`() {
        assertTrue(cities.size > 700)
        assertTrue(cities.distinctBy { it.text("flag") }.size > 180)
    }

    @Test
    fun `have a GeoNames id each, no two the same`() {
        for (city in cities) assertNotNull(describe(city), city["id"].int)
        assertEquals(emptySet<Long>(), repeated(cities.map { it["id"].int }))
    }

    @Test
    fun `are told apart by name, country and time zone`() {
        assertEquals(emptySet<String>(), repeated(cities.map(::identity)))
    }

    @Test
    fun `have coordinates, which the weather is looked up by`() {
        for (city in cities) {
            val latitude = city["latitude"].double!!
            val longitude = city["longitude"].double!!
            assertTrue(describe(city), latitude in -90.0..90.0)
            assertTrue(describe(city), longitude in -180.0..180.0)
            assertEquals(
                describe(city),
                "%.2f,%.2f".format(Locale.ROOT, latitude, longitude),
                city.text("weatherZone"),
            )
        }
    }

    /** GeoNames gives Ngerulmud, the capital of Palau, none. */
    @Test
    fun `have a population`() {
        for (city in cities) assertTrue(describe(city), city["population"].int!! >= 0)
    }

    @Test
    fun `include the capital of every country`() {
        val capitals = cities.filter { it["capital"].boolean == true }.map { it.text("flag") }.toSet()
        val countries = cities.map { it.text("flag") }.toSet()
        assertEquals(
            "GeoNames marks no capital of Israel and Palestine",
            setOf("il.webp", "ps.webp"),
            countries - capitals,
        )
        for (city in cities) {
            assertTrue(describe(city), city["capital"].isAbsent || city["capital"].boolean == true)
        }
    }

    @Test
    fun `have names in English, not in a transliteration`() {
        val marks = Regex("[āēīōūĀĒĪŌŪ\u2019\u2018]|'$")
        for (city in cities) {
            assertFalse(describe(city), marks.containsMatchIn(city.text("name")))
            assertEquals(describe(city), city.text("name").trim(), city.text("name"))
        }
    }

    @Test
    fun `name their country like the other cities of the country`() {
        val countries = cities.groupBy({ CountryZone.countryCode(it.text("flag")) }) { it.text("country") }
        assertEquals(emptyMap<String, Any>(), countries.filterValues { it.distinct().size > 1 })
    }

    @Test
    fun `are sorted by country, then by name`() {
        val sorted = cities.sortedWith(
            Comparator<JsonObject> { a, b -> compareNames(a.text("country"), b.text("country")) }
                .then { a, b -> compareNames(a.text("name"), b.text("name")) },
        )
        assertEquals(sorted.map(::describe), cities.map(::describe))
    }

    /** Favorites saved with them keep matching the bundled city. */
    @Test
    fun `keep the cities of earlier versions`() {
        val earlier = setOf(
            "Berlin|Germany|Europe/Berlin",
            "Furtwangen|Germany|Europe/Berlin",
            "New York|United States|America/New_York",
            "Washington, D.C.|United States|America/New_York",
            "Kyiv|Ukraine|Europe/Kiev",
            "Hanoi|Vietnam|Asia/Ho_Chi_Minh",
            "Manila|Philippines|Asia/Manila",
            "Canberra|Australia|Australia/Sydney",
        )
        assertEquals(emptySet<String>(), earlier - cities.map(::identity).toSet())
    }
}
