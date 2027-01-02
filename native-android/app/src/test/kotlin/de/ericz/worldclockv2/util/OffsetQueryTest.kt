package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.time.utcOffset
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.text
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OffsetQueryTest {
    private val winter = Instant.parse("2026-12-24T00:00:00Z")

    /** What the search of the Flutter app makes of punctuation. */
    private fun plain(text: String) = foldForSearch(text.replace(Regex("[,()-]"), " ").replace(".", ""))

    @Test
    fun `finds the cities of an offset that the Flutter app finds`() {
        val cities = LogicData.cities.map { city ->
            val offset = LogicData.timeZones.utcOffset(city.timeZone, winter)
            offset to plain("${city.name} ${city.country} ${city.timeZone}")
        }
        val searches = designReference("calmer_design").getValue("offsets").jsonArray.map { it.jsonArray }
        assertEquals(116, searches.size)
        for ((query, count, minutes) in searches) {
            val search = offsetQueryOf(query.text)
            val words = plain(search?.rest ?: query.text).split(' ').filter { it.isNotEmpty() }
            val found = cities.filter { (offset, text) ->
                (search == null || offset == search.offset) && words.all { it in text }
            }
            assertEquals(query.text, count.jsonPrimitive.int, found.size)
            assertEquals(
                query.text,
                minutes.jsonArray.map { it.jsonPrimitive.int.toLong() },
                found.map { (offset, _) -> offset.toMinutes() }.distinct().sorted(),
            )
        }
    }

    @Test
    fun `takes the offset out of what is typed`() {
        fun search(query: String) = offsetQueryOf(query)?.let { it.offset to it.rest.trim() }
        val hour = Duration.ofHours(1)
        assertEquals(hour to "", search("utc +01:00"))
        assertEquals(hour to "Germany,", search("Germany, UTC+1"))
        assertEquals(Duration.ofMinutes(-330) to "", search("\u22125:30"))
        assertEquals(Duration.ofHours(-4) to "", search("GMT - 4"))
        assertEquals(Duration.ZERO to "London", search("gmt London"))
        assertEquals("only the first one", hour to "+2", search("+1 +2"))
    }

    @Test
    fun `what only looks like an offset is none`() {
        for (query in listOf(
            "+1:75", "UTC -", "+", "germany+1", "+1x", "utcx", "+ 1", "berlin", "", "\u20134", "+١",
        )) {
            assertNull(query, offsetQueryOf(query))
        }
    }
}
