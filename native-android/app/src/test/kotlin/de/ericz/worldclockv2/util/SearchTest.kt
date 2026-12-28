package de.ericz.worldclockv2.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    // foldForSearch

    @Test
    fun `drops case and diacritics`() {
        assertEquals("sao tome", foldForSearch("São Tomé"))
        assertEquals("zurich", foldForSearch("ZÜRICH"))
        assertEquals("asuncion", foldForSearch("Asunción"))
        assertEquals("krakow lodz", foldForSearch("Kraków Łódź"))
        assertEquals("chisinau", foldForSearch("Chișinău"))
        assertEquals("istanbul", foldForSearch("İstanbul"))
        assertEquals("da nang hue", foldForSearch("Đà Nẵng Huế"))
        assertEquals("o u lu", foldForSearch("Ơ Ư Lǚ"))
    }

    @Test
    fun `spells out ligatures and ß`() {
        assertEquals("strasse", foldForSearch("Straße"))
        assertEquals("oeuvre aether", foldForSearch("Œuvre Æther"))
    }

    @Test
    fun `drops combining marks of decomposed letters`() {
        assertEquals("sao tome", foldForSearch("Sa\u0303o Tome\u0301"))
    }

    @Test
    fun `ignores apostrophes and soft hyphens, reads _ as space`() {
        assertEquals("ndjamena", foldForSearch("N'Djamena"))
        assertEquals("ndjamena", foldForSearch("N\u2019Djaména"))
        assertEquals("nukualofa", foldForSearch("Nuku\u02bbalofa"))
        assertEquals("reykjavik", foldForSearch("Reyk\u00adja\u00advík"))
        assertEquals("america/new york", foldForSearch("America/New_York"))
    }

    @Test
    fun `keeps offsets as they are`() {
        assertEquals("-04:00 +05:30", foldForSearch("-04:00 +05:30"))
    }

    @Test
    fun `spells out umlauts the German way if asked`() {
        assertEquals("muenchen", foldForSearch("München", german = true))
        assertEquals("oesterreich", foldForSearch("Österreich", german = true))
        assertEquals("zuerich sao", foldForSearch("Zürich São", german = true))
    }

    // matchesSearch

    @Test
    fun `ignores case and diacritics of the text and the query`() {
        val text = searchTextOf(listOf("São Tomé", "Sao Tome and Principe"))
        assertTrue(matchesSearch(text, "sao tome"))
        assertTrue(matchesSearch(text, "SÃO"))
        assertTrue(matchesSearch(text, "tomé"))
        assertFalse(matchesSearch(text, "lisbon"))
    }

    @Test
    fun `finds umlauts typed without dots or spelled out`() {
        val text = searchTextOf(listOf("Munich", "München"))
        assertTrue(matchesSearch(text, "münchen"))
        assertTrue(matchesSearch(text, "munchen"))
        assertTrue(matchesSearch(text, "Muenchen"))
        assertTrue(matchesSearch(text, "munich"))
    }

    @Test
    fun `needs every word, in any order`() {
        val text = searchTextOf(listOf("Port-au-Prince", "Haiti"))
        assertTrue(matchesSearch(text, "port au prince"))
        assertTrue(matchesSearch(text, "haiti port"))
        assertFalse(matchesSearch(text, "port spain"))
    }

    @Test
    fun `leaves out punctuation of the text and the query`() {
        val text = searchTextOf(listOf("Washington, D.C.", "Port-au-Prince", "Kingston(Jamaica)"))
        for (query in listOf(
            "dc", "D.C.", "washington dc", "port-au-prince", "port,au", "prince.", "(dc)", "kingston jamaica",
        )) {
            assertTrue(query, matchesSearch(text, query))
        }
        assertFalse(matchesSearch(text, "portau"))
        assertFalse("other brackets stay", matchesSearch(text, "[dc]"))
    }

    @Test
    fun `an abbreviation stands for its name or for the start of a word`() {
        val text = searchTextOf(listOf("Saint Helena", "United Kingdom"))
        for (query in listOf("st helena", "UK", "u.k.", "St. Helena, UK")) {
            assertTrue(query, matchesSearch(text, query))
        }
        assertFalse("us is in the middle", matchesSearch(searchTextOf(listOf("Jerusalem")), "us"))
        assertTrue(matchesSearch(searchTextOf(listOf("St. John's")), "st"))
        assertTrue("typed on, it is Stockholm", matchesSearch(searchTextOf(listOf("Stockholm")), "st"))
        assertTrue("also after the first word", matchesSearch(searchTextOf(listOf("Kyiv", "Ukraine")), "uk"))
    }

    @Test
    fun `an empty query matches everything`() {
        assertTrue(matchesSearch(searchTextOf(listOf("Berlin")), "  "))
    }

    // compareNames

    @Test
    fun `sorts letters with diacritics with their base`() {
        val names = listOf("Zypern", "Polen", "Österreich", "Ägypten", "Deutschland")
        assertEquals(
            listOf("Ägypten", "Deutschland", "Österreich", "Polen", "Zypern"),
            names.sortedWith(::compareNames),
        )
        assertNotEquals("names that fold alike still have a fixed order", 0, compareNames("berlin", "Berlin"))
    }
}
