package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.text
import de.ericz.worldclockv2.testing.texts
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchReferenceTest {
    private val reference = LogicReference.load("logic_search")

    @Test
    fun `every character is folded like in Dart`() {
        val folded = reference.map("folded")
        val german = reference.map("folded the German way")
        val wrong = (0..Character.MAX_CODE_POINT)
            .filterNot { it in 0xd800..0xdfff }
            // Dart has the lower case letters of Unicode 5.1, Java also those of
            // later scripts such as Cherokee.
            .filterNot { it >= 0x370 && Character.isUpperCase(it) && it.toString(16) !in folded }
            .filter { code ->
                val character = String(Character.toChars(code))
                val expected = folded[code.toString(16)]?.text ?: character
                foldForSearch(character) != expected ||
                    foldForSearch(character, german = true) != (german[code.toString(16)]?.text ?: expected)
            }
        assertEquals("", wrong.joinToString { "%x %s".format(it, Character.UnicodeBlock.of(it)) })
    }

    @Test
    fun `texts are folded like in Dart`() {
        for (entry in reference.list("texts")) {
            val (text, folded, german, searchText) = entry.texts
            assertEquals(text, folded, foldForSearch(text))
            assertEquals(text, german, foldForSearch(text, german = true))
            assertEquals(text, searchText, searchTextOf(listOf(text, "", "Köln")))
        }
    }

    @Test
    fun `words are found like in Dart`() {
        for (entry in reference.list("matches")) {
            val (parts, query, expected) = entry.jsonArray
            assertEquals(
                "$query in $parts",
                expected.jsonPrimitive.boolean,
                matchesSearch(searchTextOf(parts.texts), query.jsonPrimitive.content),
            )
        }
    }

    @Test
    fun `all names are sorted like in Dart`() {
        val lines = LogicData.languages.associateWith { language ->
            val names = LogicData.placeNames(language)
            LogicData.cities
                .flatMap { listOf(it.name, names.name(it), names.country(it)) + names.otherNames(it) }
                .distinct()
                .sortedWith(::compareNames)
        }
        reference.assertLines("order", lines)
    }
}
