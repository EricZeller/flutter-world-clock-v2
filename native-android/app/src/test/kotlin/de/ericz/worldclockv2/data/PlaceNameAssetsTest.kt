package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.CountryZone
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.texts
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.matchesSearch
import de.ericz.worldclockv2.util.searchTextOf
import java.io.File
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The assets with the names of countries and cities. If one of these fails,
 * run: dart run native-android/tools/generate_place_names.dart
 */
class PlaceNameAssetsTest {
    private val folder = File("src/main/assets/place_names")

    /** The languages the texts of the app exist in. */
    private val languages = File("src/main/res").listFiles { file -> file.name.startsWith("values") }!!
        .map { File(it, "strings.xml") }
        .filter { it.exists() }
        .map { Regex("<string name=\"language\">(\\w+)</string>").find(it.readText())!!.groupValues[1] }
        .toSet()
    private val translations = languages - "en"

    private val files = folder.listFiles { file -> file.extension == "json" }!!
        .associate { it.nameWithoutExtension to StrictJson.parseToJsonElement(it.readText()).jsonObject }

    private fun section(language: String, name: String): Map<String, JsonElement> =
        files.getValue(language)[name]?.jsonObject.orEmpty()

    private fun countries(language: String) =
        section(language, "countries").mapValues { it.value.jsonPrimitive.content }

    private fun cities(language: String) =
        section(language, "cities").mapValues { it.value.jsonPrimitive.content }

    private fun exonyms(language: String) = section(language, "exonyms").mapValues { it.value.texts }

    private fun key(city: City) = "${city.name}|${CountryZone.countryCode(city.flag)}"

    private val codes = LogicData.cities.map { CountryZone.countryCode(it.flag) }.toSet()
    private val keys = LogicData.cities.map(::key).toSet()

    @Test
    fun `exist for every language of the app`() {
        assertEquals("the languages all tests of names go through", LogicData.languages.toSet(), languages)
        assertEquals(languages, files.keys)
        assertEquals(
            "English is the language the cities are named in",
            setOf("en"),
            languages.filter { exonyms(it).isEmpty() }.toSet(),
        )
    }

    @Test
    fun `name every country of the bundled cities in every language`() {
        for (language in languages) {
            assertEquals(language, codes, countries(language).keys)
            assertEquals(language, emptyList<String>(), countries(language).values.filter { it.isBlank() })
        }
    }

    @Test
    fun `keep the English names of the cities' countries`() {
        for (city in LogicData.cities) {
            assertEquals(city.country, countries("en")[CountryZone.countryCode(city.flag)])
        }
    }

    @Test
    fun `are loaded in every language`() {
        val munich = LogicData.city("Munich")
        for (language in languages) {
            val names = LogicData.placeNames(language)
            assertEquals(language, countries(language)["de"], names.country(munich))
            assertEquals(language, cities(language)["Munich|de"] ?: "Munich", names.name(munich))
            assertEquals(language, exonyms(language)["Munich|de"].orEmpty(), names.otherNames(munich))
        }
    }

    @Test
    fun `translate the countries`() {
        assertEquals("Deutschland", countries("de")["de"])
        assertEquals("Alemania", countries("es")["de"])
        assertEquals("Allemagne", countries("fr")["de"])
        assertEquals("Alemanha", countries("pt")["de"])
        assertEquals("Hong Kong is listed as China, like in English", "China", countries("de")["hk"])
        assertEquals("Brasil", countries("pt")["br"])
        assertEquals("the usual name, which German users search for", "Tschechien", countries("de")["cz"])
    }

    @Test
    fun `give other names only for bundled cities`() {
        for (language in translations) {
            assertEquals(language, emptySet<String>(), exonyms(language).keys - keys)
            for ((city, others) in exonyms(language)) {
                assertTrue("$language: $city", others.isNotEmpty())
                assertTrue("soft hyphens are removed: $city", others.none { '\u00ad' in it })
            }
        }
        assertEquals(listOf("München"), exonyms("de")["Munich|de"])
        assertEquals(listOf("Peking"), exonyms("de")["Beijing|cn"])
        assertEquals(listOf("Moskau"), exonyms("de")["Moscow|ru"])
        assertEquals(listOf("Londres"), exonyms("fr")["London|gb"])
    }

    @Test
    fun `show the cities in the other languages`() {
        assertEquals(translations, languages.filter { cities(it).isNotEmpty() }.toSet())
        for (language in translations) {
            assertEquals(language, emptySet<String>(), cities(language).keys - keys)
            for ((key, name) in cities(language)) {
                val city = key.substringBefore('|')
                assertNotEquals("$language: $key", city, name)
                assertTrue("$language: $key", name.isNotBlank())
                assertTrue(
                    "the shown name $name is found by the search",
                    matchesSearch(searchTextOf(listOf(city) + exonyms(language)[key].orEmpty()), name),
                )
            }
        }
        assertEquals("München", cities("de")["Munich|de"])
        assertEquals("Köln", cities("de")["Cologne|de"])
        assertEquals("Colonia", cities("es")["Cologne|de"])
        assertEquals("Munique", cities("pt")["Munich|de"])
        assertEquals("extraCityNames", "Peking", cities("de")["Beijing|cn"])
        assertEquals("CLDR", "Berlín", cities("es")["Berlin|de"])
        assertNull(cities("de")["Berlin|de"])
        assertNull(cities("de")["Hamburg|de"])
        assertNull("that of India is not named after the Pakistani one", cities("fr")["Hyderabad|in"])
        assertEquals("Valence", cities("fr")["Valencia|es"])
        assertNull("Hyderâbâd is a transliteration", cities("fr")["Hyderabad|pk"])
    }

    @Test
    fun `name the cities of GeoNames in the other languages`() {
        assertEquals(listOf("Köln"), exonyms("de")["Cologne|de"])
        assertEquals(listOf("Colonia"), exonyms("es")["Cologne|de"])
        assertEquals(listOf("Munique"), exonyms("pt")["Munich|de"])
        assertEquals(listOf("Hambourg"), exonyms("fr")["Hamburg|de"])
        assertNull("Hamburg is Hamburg in German", exonyms("de")["Hamburg|de"])
        assertTrue(exonyms("de").getValue("Kyiv|ua").containsAll(listOf("Kiew", "Kyjiw")))
    }

    @Test
    fun `never show an alternative name where the English one is preferred`() {
        assertNull("GeoNames also has its name under German occupation", cities("de")["Łódź|pl"])
        assertNull("Bundesstadt", cities("de")["Bern|ch"])
        assertNull("Zaragosa", cities("es")["Zaragoza|es"])
        assertNull("Salvador is a city in Brazil", cities("fr")["San Salvador|sv"])
        assertNull("B.H.", cities("pt")["Belo Horizonte|br"])
        for (language in translations) {
            assertEquals(language, emptyList<String>(), cities(language).values.filter { '(' in it })
        }
    }

    @Test
    fun `translate cities whose zone CLDR lists under an older id`() {
        assertEquals("Kalkutta", cities("de")["Kolkata|in"])
        assertEquals("Rangún", cities("es")["Yangon|mm"])
        assertEquals("Katmandou", cities("fr")["Kathmandu|np"])
        assertEquals("Barcelone", cities("fr")["Barcelona|es"])
        assertNull(cities("fr")["Barcelona|ve"])
    }

    @Test
    fun `correct outdated and foreign names of the sources`() {
        assertNull("renamed from Port Elizabeth in 2021", cities("de")["Gqeberha|za"])
        assertNull("Alma Ata", cities("fr")["Almaty|kz"])
        assertNull("Priština", cities("es")["Pristina|xk"])
        assertEquals("Brazilian, not Génova as in Portugal", "Gênova", cities("pt")["Genoa|it"])
        assertEquals("Roterdã", cities("pt")["Rotterdam|nl"])
        for (city in listOf("Gqeberha|za", "Prayagraj|in")) {
            assertTrue("the search still finds the old name", exonyms("de").getValue(city).isNotEmpty())
        }
    }

    @Test
    fun `come with the notices of CLDR and GeoNames`() {
        val notices = File(folder, "LICENSE.txt").readText()
        assertTrue("UNICODE LICENSE V3" in notices)
        assertTrue("Copyright © " in notices)
        assertTrue("https://www.geonames.org" in notices)
        assertTrue("Attribution 4.0" in notices)
    }
}
