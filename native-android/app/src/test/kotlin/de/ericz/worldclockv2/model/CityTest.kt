package de.ericz.worldclockv2.model

import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.string
import de.ericz.worldclockv2.util.toDartJson
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Port of test/models/city_test.dart. */
class CityTest {
    private fun berlin(vararg changes: Pair<String, JsonElement>) = JsonObject(City.Berlin.toJson() + mapOf(*changes))

    @Test
    fun `is created from JSON`() {
        val city = City.fromJson(
            StrictJson.parseToJsonElement(
                """{"name": "Berlin", "country": "Germany", "timeZone": "Europe/Berlin", "flag": "de.webp",
                    "utc": "+02:00", "weatherZone": "Berlin"}""",
            ),
        )
        assertEquals("Berlin", city.name)
        assertEquals("Germany", city.country)
        assertEquals("Europe/Berlin", city.timeZone)
        assertEquals("de.webp", city.flag)
        assertEquals("+02:00", city.utc)
        assertEquals("Berlin", city.weatherZone)
        assertNull(city.latitude)
        assertFalse(city.isCustom)
    }

    @Test
    fun `reads population and capital of a bundled city`() {
        val json = berlin("population" to JsonPrimitive(3_426_354), "capital" to JsonPrimitive(true))
        val city = City.fromJson(json)
        assertEquals(3_426_354, city.population)
        assertTrue(city.isCapital)
        assertEquals(json, city.toJson())

        val older = City.fromJson(berlin())
        assertNull(older.population)
        assertFalse(older.isCapital)
        assertFalse("population" in older.toJson())
        assertFalse("capital" in older.toJson())
    }

    @Test
    fun `maps flags of older versions to the bundled WebP files`() {
        assertEquals("de.webp", City.migrateFlag("de.png"))
        assertEquals("de.webp", City.migrateFlag("de.webp"))
        assertEquals("", City.migrateFlag(""))
        val legacy = City.fromJson(berlin("flag" to JsonPrimitive("de.png")))
        assertEquals("de.webp", legacy.flag)
        assertEquals("de.webp", legacy.toJson()["flag"].string)
    }

    @Test
    fun `is converted to the JSON of the Flutter app`() {
        assertEquals(
            """{"name":"Berlin","country":"Germany","timeZone":"Europe/Berlin","flag":"de.webp","utc":"+02:00",""" +
                """"weatherZone":"Berlin","latitude":null,"longitude":null,"isCustom":false}""",
            City.Berlin.toJson().toDartJson(),
        )
        val greenwich = City(
            "Greenwich", "", "Europe/London", "", "+01:00", "Greenwich",
            latitude = 51.0, longitude = -0.0005, population = 1, isCapital = true, isCustom = true, label = "",
        )
        assertEquals(
            """{"name":"Greenwich","country":"","timeZone":"Europe/London","flag":"","utc":"+01:00",""" +
                """"weatherZone":"Greenwich","latitude":51.0,"longitude":-0.0005,"population":1,"capital":true,""" +
                """"isCustom":true,"label":""}""",
            greenwich.toJson().toDartJson(),
        )
    }

    @Test
    fun `survives a JSON round trip including custom fields`() {
        val city = City(
            "Home", "", "Europe/Berlin", "", "+02:00", "Home", latitude = 52.5, longitude = 13.4, isCustom = true,
        )
        val restored = City.fromJson(city.toJson())
        assertEquals(city, restored)
        assertEquals(52.5, restored.latitude!!, 0.0)
        assertEquals(13.4, restored.longitude!!, 0.0)
        assertTrue(restored.isCustom)
    }

    @Test
    fun `keeps the name the user gave it, which does not identify it`() {
        val restored = City.fromJson(City.Berlin.withLabel("Oma").toJson())
        assertEquals("Oma", restored.label)
        assertEquals("Berlin", restored.name)
        assertEquals(City.Berlin, restored)
        assertEquals(City.Berlin.hashCode(), restored.hashCode())
        assertEquals("nothing else is lost or stored", City.Berlin.toJson(), restored.withLabel(null).toJson())
    }

    /** Such a favorite was shown without any name. */
    @Test
    fun `a blank name of the user is none`() {
        for (blank in listOf("", " ", "\n\t ")) {
            assertNull(City.fromJson(berlin("label" to JsonPrimitive(blank))).label)
            assertNull(City.Berlin.withLabel("Oma").withLabel(blank).label)
        }
        assertEquals(" Oma ", City.fromJson(berlin("label" to JsonPrimitive(" Oma "))).label)
        assertEquals(" Oma ", City.Berlin.withLabel(" Oma ").label)
    }

    @Test
    fun `compares by identity fields, not by reference`() {
        val restored = City.fromJson(City.Berlin.toJson())
        assertEquals(City.Berlin, restored)
        assertEquals(City.Berlin.hashCode(), restored.hashCode())
        assertNotEquals(City.Berlin, City.fromJson(berlin("isCustom" to JsonPrimitive(true))))
        for (field in listOf("name", "country", "timeZone")) {
            assertNotEquals(field, City.Berlin, City.fromJson(berlin(field to JsonPrimitive("x"))))
        }
        for (field in listOf("flag", "utc", "weatherZone")) {
            assertEquals(field, City.Berlin, City.fromJson(berlin(field to JsonPrimitive("x"))))
        }
        for (field in listOf("latitude", "longitude")) {
            assertEquals(field, City.Berlin, City.fromJson(berlin(field to JsonPrimitive(1.5))))
        }
    }

    @Test
    fun `the ID tells cities apart by what they are compared by`() {
        assertEquals("Berlin|Germany|Europe/Berlin|false", City.Berlin.id)
        assertEquals(City.Berlin.id, City.fromJson(berlin("flag" to JsonPrimitive("x"))).withLabel("Oma").id)
        for (other in listOf("name", "country", "timeZone").map { berlin(it to JsonPrimitive("x")) } +
            berlin("isCustom" to JsonPrimitive(true))) {
            assertNotEquals("$other", City.Berlin.id, City.fromJson(other).id)
        }
    }

    @Test
    fun `rejects what Dart cannot read as a city either`() {
        val texts = listOf("name", "country", "timeZone", "flag", "utc", "weatherZone").flatMap { key ->
            listOf(berlin(key to JsonNull), berlin(key to JsonPrimitive(1)), JsonObject(berlin() - key))
        }
        val numbers = listOf("latitude", "longitude", "population").map { berlin(it to JsonPrimitive("1")) }
        val others = listOf(berlin("label" to JsonPrimitive(1)), JsonPrimitive("Berlin"), JsonNull)
        for (json in texts + numbers + others) {
            assertThrows("$json", InvalidCityException::class.java) { City.fromJson(json) }
        }
    }

    @Test
    fun `reads numbers of any form, and only true as true`() {
        val city = City.fromJson(
            berlin(
                "latitude" to JsonPrimitive(52),
                "longitude" to JsonPrimitive(13.4),
                "population" to JsonPrimitive(12.7),
                "capital" to JsonPrimitive("true"),
                "isCustom" to JsonPrimitive(1),
                "id" to JsonPrimitive(2_950_159),
            ),
        )
        assertEquals(52.0, city.latitude!!, 0.0)
        assertEquals(12, city.population)
        assertFalse(city.isCapital)
        assertFalse(city.isCustom)
        assertFalse("id" in city.toJson())
    }
}
