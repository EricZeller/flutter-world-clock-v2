package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceNamesTest {
    private val english = LogicData.placeNames("en")
    private val german = LogicData.placeNames("de")
    private val french = LogicData.placeNames("fr")
    private val portuguese = LogicData.placeNames("pt")

    private val munich = city("Munich", "Germany", "de.webp")
    private val hongKong = city("Hong Kong", "China", "hk.webp")

    private val summer = Instant.parse("2026-07-01T00:00:00Z")
    private val winter = Instant.parse("2026-12-24T00:00:00Z")

    private fun city(name: String, country: String, flag: String, isCustom: Boolean = false) = City(
        name = name,
        country = country,
        timeZone = "Europe/Berlin",
        flag = flag,
        utc = "+02:00",
        weatherZone = name,
        isCustom = isCustom,
    )

    // country

    @Test
    fun `a country is translated by the flag`() {
        assertEquals("Deutschland", german.country(munich))
        assertEquals("Chine", french.country(hongKong))
        assertEquals("Alemanha", portuguese.country(munich))
    }

    @Test
    fun `a country stays as it is in English`() {
        assertEquals("Germany", english.country(munich))
        assertEquals("China", english.country(hongKong))
    }

    @Test
    fun `falls back to English for other languages`() {
        val italian = LogicData.placeNames("it")
        assertEquals("Germany", italian.country(munich))
        assertEquals("Munich", italian.name(munich))
        assertEquals(emptyList<String>(), italian.otherNames(munich))
    }

    @Test
    fun `the country of a custom city with a bundled country is translated`() {
        assertEquals("Deutschland", german.country(city("Zuhause", "Germany", "de.webp", isCustom = true)))
    }

    /** Older versions saved any text with any flag. */
    @Test
    fun `the country of an older custom city is shown as entered`() {
        assertEquals("Bayern", german.country(city("Zuhause", "Bayern", "de.webp", isCustom = true)))
        assertEquals("Atlantis", german.country(city("Zuhause", "Atlantis", "xx.webp", isCustom = true)))
        assertEquals("Atlantis", german.country(city("Zuhause", "Atlantis", "", isCustom = true)))
        assertEquals("", german.country(city("Zuhause", "", "", isCustom = true)))
    }

    // name

    @Test
    fun `the name is the one of the language`() {
        assertEquals("München", german.name(munich))
        assertEquals("Munique", portuguese.name(munich))
        assertEquals("Munich", french.name(munich))
        assertEquals("Munich", english.name(munich))
    }

    @Test
    fun `the name of a custom city is shown as entered`() {
        assertEquals("Munich", german.name(city("Munich", "Germany", "de.webp", isCustom = true)))
    }

    @Test
    fun `the name the user gave a city comes first`() {
        val named = munich.withLabel("Oma")

        assertEquals("Oma", german.name(named))
        assertEquals("München", german.cityName(named))
        assertEquals("München, Deutschland, UTC+01:00", german.details(named, winter))
    }

    // details

    @Test
    fun `details show the country and the offset of the day`() {
        assertEquals("Deutschland, UTC+02:00", german.details(City.Berlin, summer))
        assertEquals("Deutschland, UTC+01:00", german.details(City.Berlin, winter))
        assertEquals("Germany, UTC+01:00", english.details(City.Berlin, winter))
        assertEquals("UTC+01:00", german.details(city("Zuhause", "", "", isCustom = true), winter))
    }

    // searchText

    @Test
    fun `finds a city by its names and countries`() {
        val text = german.searchText(munich)
        for (query in listOf("munich", "München", "muenchen", "germany", "deutschland", "europe/berlin")) {
            assertTrue(query, matchesSearch(text, query))
        }
    }

    @Test
    fun `uses the names of the language and English only`() {
        assertFalse(matchesSearch(german.searchText(munich), "alemania"))
        assertFalse(matchesSearch(english.searchText(munich), "deutschland"))
    }

    @Test
    fun `the search text of a custom city has no other names`() {
        val custom = city("Munich", "Germany", "de.webp", isCustom = true)
        assertFalse(matchesSearch(german.searchText(custom), "münchen"))
        assertTrue(matchesSearch(german.searchText(custom), "deutschland"))
    }

    /** Brüssel is the name that is shown, but none of the other names. */
    @Test
    fun `finds Brüssel by the spelling Bruessel`() {
        val text = german.searchText(city("Brussels", "Belgium", "be.webp"))
        for (query in listOf("Bruessel", "Brüssel", "Brussel", "Brussels")) {
            assertTrue(query, matchesSearch(text, query))
        }
    }

    /** The search texts are kept, but cities that count as equal can differ in it. */
    @Test
    fun `a city is found by its new flag`() {
        val withFlag = city("Zuhause", "Germany", "de.webp", isCustom = true)
        val withoutFlag = city("Zuhause", "Germany", "", isCustom = true)
        assertEquals(withFlag, withoutFlag)
        assertTrue(matchesSearch(german.searchText(withFlag), "deutschland"))
        assertFalse(matchesSearch(german.searchText(withoutFlag), "deutschland"))
    }

    @Test
    fun `a city is found by the name the user gives it, whichever was asked for first`() {
        fun isFound(city: City) = matchesSearch(german.searchText(city), "oma")
        val first = city("First", "Germany", "de.webp")
        assertFalse(isFound(first))
        assertTrue(isFound(first.withLabel("Oma")))
        val second = city("Second", "Germany", "de.webp")
        assertTrue(isFound(second.withLabel("Oma")))
        assertFalse(isFound(second))
    }
}
