package de.ericz.worldclockv2.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.resourcesIn
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The texts of the Flutter app are the texts here: what `tools/generate_strings.dart`
 * made of the ARB files and Android of the result.
 */
@RunWith(AndroidJUnit4::class)
class TextResourcesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val placeholder = Regex("""\{(\w+)\}""")
    private val plural = Regex("""\{(\w+), plural, =1\{(.*)\} other\{(.*)\}\}""")
    private val select = Regex("""\{\w+, select, (.*)\}""")
    private val case = Regex("""(\w+)\{((?:[^{}]|\{\w+\})*)\}""")

    private fun messages(language: String): Map<String, String> =
        StrictJson.parseToJsonElement(repositoryFile("lib/l10n/app_$language.arb").readText()).jsonObject
            .filterKeys { !it.startsWith("@") }
            .mapValues { it.value.string!! }

    private val english = messages("en")

    /**
     * The texts by the name of their resource; each case of a select is one of its own, and so are the two
     * of a plural, where the number is a placeholder also if the message has a 1.
     */
    private fun textsOf(messages: Map<String, String>): Map<String, String> = buildMap {
        for ((key, text) in messages) {
            val cases = select.matchEntire(text)?.groupValues?.get(1)
            val forms = plural.matchEntire(text)?.groupValues
            if (forms != null) {
                put("${key}_one", forms[2].replaceFirst("1", "{${forms[1]}}"))
                put("${key}_other", forms[3])
            } else if (cases == null) put(key, text)
            else for (match in case.findAll(cases)) put("${key}_${match.groupValues[1]}", match.groupValues[2])
        }
    }

    /** `chipIanaZone` is the resource `chip_iana_zone`. */
    private fun nameOf(key: String) = key.replace(Regex("[A-Z]")) { "_" + it.value.lowercase() }

    private fun idOf(key: String, type: String): Int =
        context.resources.getIdentifier(nameOf(key), type, context.packageName)
            .also { assertNotEquals("$key is no $type", 0, it) }

    /** [text] with every placeholder filled with its own name. */
    private fun filled(text: String) = placeholder.replace(text) { "‹${it.groupValues[1]}›" }

    // Port of test/l10n/arb_test.dart

    @Test
    fun `an ARB file exists for every language of the app and vice versa`() {
        val files = repositoryFile("lib/l10n").list()!!
            .mapNotNull { Regex("""app_([a-z]+)\.arb""").matchEntire(it)?.groupValues?.get(1) }
        assertEquals(LogicData.languages.sorted(), files.sorted())
        for (language in LogicData.languages) {
            assertEquals(language, resourcesIn(language).getString(R.string.language))
        }
    }

    @Test
    fun `every message is a resource and every resource a message`() {
        for (language in LogicData.languages) {
            assertEquals(language, english.keys, messages(language).keys)
            val folder = if (language == "en") "values" else "values-$language"
            val names = Regex("""<string name="(\w+)"""")
                .findAll(repositoryFile("native-android/app/src/main/res/$folder/strings.xml").readText())
                .map { it.groupValues[1] }.toList()
            assertEquals(language, listOf("language") + textsOf(english).keys.map(::nameOf), names)
        }
    }

    @Test
    fun `every translation uses the placeholders of the English text`() {
        // `{time}`, `{count, plural, ...}` for a plural or `{direction, select, ...}`.
        fun placeholdersOf(text: String) =
            Regex("""\{(\w+)(?:[}]|, (?:plural|select),)""").findAll(text).map { it.groupValues[1] }.toSet()
        for (language in LogicData.languages) {
            for ((key, text) in messages(language)) {
                assertTrue("$key in $language", text.isNotBlank())
                assertEquals("$key in $language", placeholdersOf(english.getValue(key)), placeholdersOf(text))
            }
        }
    }

    @Test
    fun `every text is the one of the Flutter app, with its placeholders filled`() {
        var compared = 0
        val englishTexts = textsOf(english)
        for (language in LogicData.languages) {
            val resources = resourcesIn(language)
            for ((key, text) in textsOf(messages(language))) {
                val names = placeholder.findAll(englishTexts.getValue(key))
                    .map { "‹${it.groupValues[1]}›" }.toList()
                val id = idOf(key, "string")
                val shown =
                    if (names.isEmpty()) resources.getString(id) else resources.getString(id, *names.toTypedArray())
                assertEquals("$key in $language", filled(text), shown)
                compared++
            }
        }
        assertTrue("$compared texts", compared > 700)
    }

    @Test
    fun `no text says that the app is made with Flutter`() {
        for (language in LogicData.languages) {
            assertEquals(language, emptySet<String>(), messages(language).filterValues { "Flutter" in it }.keys)
        }
    }

    @Test
    fun `only the numbers of days and results have a plural`() {
        for (language in LogicData.languages) {
            val plurals = messages(language).filterValues { "plural," in it }.keys
            assertEquals(language, setOf("forecast", "searchHint"), plurals)
        }
    }

    @Test
    fun `days and results have their own text for one`() {
        for ((key, ids) in listOf(
            "forecast" to (R.string.forecast_one to R.string.forecast_other),
            "searchHint" to (R.string.search_hint_one to R.string.search_hint_other),
        )) {
            for (language in LogicData.languages) {
                val (_, _, one, other) = plural.matchEntire(messages(language).getValue(key))!!.groupValues
                for (count in listOf(0, 1, 2, 3, 7, 852, 1_000_000)) {
                    assertEquals(
                        "$count in $language",
                        (if (count == 1) one else other).replace("{count}", "$count"),
                        resourcesIn(language).getString(if (count == 1) ids.first else ids.second, "$count"),
                    )
                }
            }
        }
    }

    @Test
    fun `a region uses the texts of its language and other languages the English ones`() {
        for ((device, language) in listOf(
            "de-AT" to "de", "pt-BR" to "pt", "pt-PT" to "pt", "es-MX" to "es", "fr-CA" to "fr", "en-GB" to "en",
            "ja" to "en", "nl-BE" to "en",
        )) {
            assertEquals(device, language, resourcesIn(device).getString(R.string.language))
        }
    }
}
