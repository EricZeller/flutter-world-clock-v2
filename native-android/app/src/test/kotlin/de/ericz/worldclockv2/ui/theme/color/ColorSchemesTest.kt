package de.ericz.worldclockv2.ui.theme.color

import android.R.color as AndroidColor
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.text
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ColorSchemesTest {
    private val reference = designReference("colors")
    private val roles = reference.getValue("roles").jsonArray.map { it.text }

    @Test
    fun `a custom color gives every color of the Flutter app`() {
        val seeds = reference.getValue("seeds").jsonObject
        assertEquals(81, seeds.size)
        for ((seed, schemes) in seeds) {
            val (light, dark) = schemes.jsonArray.map { it.text }
            assertScheme("$seed light", light, seedColorScheme(seed.toLong(16).toInt(), isDark = false))
            assertScheme("$seed dark", dark, seedColorScheme(seed.toLong(16).toInt(), isDark = true))
        }
    }

    @Test
    fun `the palettes of the device give every color of the Flutter app`() {
        for ((name, values) in reference.getValue("palettes").jsonObject) {
            val (colors, light, dark) = values.jsonArray.map { it.text }
            val palettes = systemColorIds.zip(colors.split(' ').map { it.toLong(16).toInt() }).toMap()
            assertEquals(systemColorIds.size, palettes.size)
            assertScheme("$name light", light, systemColorScheme(isDark = false, palettes::getValue))
            assertScheme("$name dark", dark, systemColorScheme(isDark = true, palettes::getValue))
        }
    }

    /**
     * In Flutter the icons of the status bar go by the brightness of the app bar, here by the mode of
     * the theme.
     */
    @Test
    fun `app bars are light in the light theme and dark in the dark one`() {
        val seeds = reference.getValue("seeds").jsonObject.keys.map { it.toLong(16).toInt() }
        val palettes = reference.getValue("palettes").jsonObject.values.map { values ->
            systemColorIds.zip(values.jsonArray.first().text.split(' ').map { it.toLong(16).toInt() }).toMap()
        }
        for (isDark in listOf(false, true)) {
            val schemes = seeds.map { seedColorScheme(it, isDark) } +
                palettes.map { systemColorScheme(isDark, it::getValue) }
            for (scheme in schemes) {
                val bars = listOf(scheme.primaryContainer, scheme.secondaryContainer, scheme.surface)
                val scrolled = bars.map { scheme.surfaceTint.copy(alpha = 0.08f).compositeOver(it) }
                for (bar in bars + scrolled) assertEquals("$bar", isDark, !bar.isLight())
            }
        }
    }

    /** Flutter's `ThemeData.estimateBrightnessForColor`. */
    private fun Color.isLight() = (luminance() + 0.05f) * (luminance() + 0.05f) > 0.15f

    private fun assertScheme(name: String, expected: String, scheme: ColorScheme) = assertEquals(
        name,
        roles.zip(expected.split(' ')).joinToString("\n") { (role, color) -> "$role $color" },
        scheme.roles().let { actual -> roles.joinToString("\n") { "$it ${actual.getValue(it)}" } },
    )
}

/** The colors that the plugin dynamic_color reads, in its order. */
val systemColorIds = listOf(
    AndroidColor.system_accent1_1000,
    AndroidColor.system_accent1_900,
    AndroidColor.system_accent1_800,
    AndroidColor.system_accent1_700,
    AndroidColor.system_accent1_600,
    AndroidColor.system_accent1_500,
    AndroidColor.system_accent1_400,
    AndroidColor.system_accent1_300,
    AndroidColor.system_accent1_200,
    AndroidColor.system_accent1_100,
    AndroidColor.system_accent1_50,
    AndroidColor.system_accent1_10,
    AndroidColor.system_accent1_0,
    AndroidColor.system_accent2_1000,
    AndroidColor.system_accent2_900,
    AndroidColor.system_accent2_800,
    AndroidColor.system_accent2_700,
    AndroidColor.system_accent2_600,
    AndroidColor.system_accent2_500,
    AndroidColor.system_accent2_400,
    AndroidColor.system_accent2_300,
    AndroidColor.system_accent2_200,
    AndroidColor.system_accent2_100,
    AndroidColor.system_accent2_50,
    AndroidColor.system_accent2_10,
    AndroidColor.system_accent2_0,
    AndroidColor.system_accent3_1000,
    AndroidColor.system_accent3_900,
    AndroidColor.system_accent3_800,
    AndroidColor.system_accent3_700,
    AndroidColor.system_accent3_600,
    AndroidColor.system_accent3_500,
    AndroidColor.system_accent3_400,
    AndroidColor.system_accent3_300,
    AndroidColor.system_accent3_200,
    AndroidColor.system_accent3_100,
    AndroidColor.system_accent3_50,
    AndroidColor.system_accent3_10,
    AndroidColor.system_accent3_0,
    AndroidColor.system_neutral1_1000,
    AndroidColor.system_neutral1_900,
    AndroidColor.system_neutral1_800,
    AndroidColor.system_neutral1_700,
    AndroidColor.system_neutral1_600,
    AndroidColor.system_neutral1_500,
    AndroidColor.system_neutral1_400,
    AndroidColor.system_neutral1_300,
    AndroidColor.system_neutral1_200,
    AndroidColor.system_neutral1_100,
    AndroidColor.system_neutral1_50,
    AndroidColor.system_neutral1_10,
    AndroidColor.system_neutral1_0,
    AndroidColor.system_neutral2_1000,
    AndroidColor.system_neutral2_900,
    AndroidColor.system_neutral2_800,
    AndroidColor.system_neutral2_700,
    AndroidColor.system_neutral2_600,
    AndroidColor.system_neutral2_500,
    AndroidColor.system_neutral2_400,
    AndroidColor.system_neutral2_300,
    AndroidColor.system_neutral2_200,
    AndroidColor.system_neutral2_100,
    AndroidColor.system_neutral2_50,
    AndroidColor.system_neutral2_10,
    AndroidColor.system_neutral2_0,
)
