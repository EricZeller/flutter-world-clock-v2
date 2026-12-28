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

    private fun messages(language: String): Map<String, String> =
        StrictJson.parseToJsonElement(repositoryFile("lib/l10n/app_$language.arb").readText()).jsonObject
            .filterKeys { !it.startsWith("@") }
            .mapValues { it.value.string!! }

    private val english = messages("en")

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
            val names = Regex("""<(?:string|plurals) name="(\w+)"""")
                .findAll(repositoryFile("native-android/app/src/main/res/$folder/strings.xml").readText())
                .map { it.groupValues[1] }.toList()
            assertEquals(language, listOf("language") + english.keys.map(::nameOf), names)
        }
    }

    @Test
    fun `every translation uses the placeholders of the English text`() {
        // `{time}`, or `{count, plural, ...}` for a plural.
        fun placeholdersOf(text: String) =
            Regex("""\{(\w+)[,}]""").findAll(text).map { it.groupValues[1] }.toSet()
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
        for (language in LogicData.languages) {
            val resources = resourcesIn(language)
            for ((key, text) in messages(language)) {
                if (plural.matches(text) || key == "aboutDescription") continue
                val names = placeholder.findAll(english.getValue(key)).map { "‹${it.groupValues[1]}›" }.toList()
                val id = idOf(key, "string")
                val shown =
                    if (names.isEmpty()) resources.getString(id) else resources.getString(id, *names.toTypedArray())
                assertEquals("$key in $language", filled(text), shown)
                compared++
            }
        }
        assertTrue("$compared texts", compared > 700)
    }

    // The owner's decision: the text about the app names what it is made with,
    // which is no longer Flutter.
    @Test
    fun `only the description of the app says that it is an Android app`() {
        for (language in LogicData.languages) {
            val text = messages(language).getValue("aboutDescription")
            assertTrue(language, "Flutter" in text)
            assertEquals(
                language,
                text.replace("a Flutter", "an Android").replace("Flutter", "Android"),
                resourcesIn(language).getString(R.string.about_description),
            )
        }
    }

    @Test
    fun `only the number of days has a plural`() {
        for (language in LogicData.languages) {
            assertEquals(language, setOf("forecast"), messages(language).filterValues { "plural," in it }.keys)
        }
    }

    @Test
    fun `the number of days has its own text for one day`() {
        for (language in LogicData.languages) {
            val (_, _, one, other) = plural.matchEntire(messages(language).getValue("forecast"))!!.groupValues
            for (count in listOf(1, 2, 3, 7, 1_000_000)) {
                assertEquals(
                    "$count in $language",
                    (if (count == 1) one else other).replace("{count}", "$count"),
                    resourcesIn(language).getQuantityString(R.plurals.forecast, count, "$count"),
                )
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
