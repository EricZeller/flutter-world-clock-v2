package de.ericz.worldclockv2.ui.theme

import android.content.Context
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.number
import de.ericz.worldclockv2.ui.text
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TypeTest {
    private val reference = designReference("typography")
    private val fonts = createFontFamilyResolver(ApplicationProvider.getApplicationContext<Context>())

    @Test
    fun `the roles equal those of Flutter's text theme`() {
        val roles = TextRole.entries.associate { role ->
            role.flutterName to listOf(role.fontSize, role.height, role.letterSpacing, role.weight.weight.toFloat())
        }
        assertEquals(
            reference.getValue("roles").jsonObject.mapValues { (_, role) -> role.jsonArray.map { it.number } },
            roles,
        )
    }

    @Test
    fun `texts take the space they have in Flutter`() {
        val failures = listOf(1f, 2f, 2.625f, 3f, 3.5f).flatMap { density ->
            reference.getValue("layouts").jsonArray.mapNotNull { differenceTo(it.jsonObject, density) }
        }
        assertEquals("", failures.joinToString("\n"))
    }

    /** Heights and baselines are exact; the letters can take up to a hundredth more or less space. */
    private fun differenceTo(flutter: JsonObject, screenDensity: Float): String? {
        fun number(key: String) = flutter.getValue(key).number
        val density = TextScale(Density(screenDensity, number("scale")), linear = true)
        val style = density.textStyle(
            role = TextRole.entries.single { it.flutterName == flutter.getValue("role").text },
            fontSize = number("fontSize"),
            weight = FontWeight(number("weight").toInt()),
            font = if (flutter.getValue("font").text == "Pacifico") AppFont.Pacifico else AppFont.RedHatDisplay,
            height = number("lineHeight"),
            letterSpacing = number("letterSpacing"),
        )
        val maxWidth = flutter["maxWidth"]?.let { (it.number * screenDensity).roundToInt() } ?: Constraints.Infinity
        val layout = TextMeasurer(fonts, LocaleList.current, density, LayoutDirection.Ltr, cacheSize = 0)
            .measure(flutter.getValue("text").text, style, constraints = Constraints(maxWidth = maxWidth))

        val lines = number("lines").toInt()
        val lineHeight = (number("height") / lines * screenDensity).roundToInt()
        val letterSize = with(density) { style.fontSize.toPx() }
        val font = AppFont.entries.single { it.family == style.fontFamily }
        val belowTop = (font.ascent * letterSize).roundToInt()
        val aboveBottom = lineHeight - (font.descent * letterSize).roundToInt()
        // Compose fits the letters between the ends of a line, or cuts them at both.
        val baseline = (number("baseline") * screenDensity).roundToInt()
            .coerceIn(minOf(belowTop, aboveBottom), maxOf(belowTop, aboveBottom))
        // Android 15 leaves out the space after the last letter.
        val width = (number("width") - number("letterSpacing")) * screenDensity
        val actual = "${layout.lineCount} lines, height ${layout.size.height}, baseline ${layout.firstBaseline}"
        val expected = "$lines lines, height ${lineHeight * lines}, baseline ${baseline.toFloat()}"
        val widthDifference = layout.multiParagraph.maxIntrinsicWidth - width
        if (actual == expected && abs(widthDifference) <= 1 + width / 100) return null
        return "$screenDensity $flutter\n  is $actual, width $widthDifference more\n  not $expected"
    }

    private val TextRole.flutterName get() = name.replaceFirstChar { it.lowercase() }
}
