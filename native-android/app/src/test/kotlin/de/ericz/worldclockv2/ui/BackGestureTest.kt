package de.ericz.worldclockv2.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.Density
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackGestureTest {
    /** The values are from tools/reference/back_gesture_reference_test.dart. */
    @Test
    fun `a page is where it is in Flutter under the finger, afterwards and when it returns`() {
        val file = checkNotNull(javaClass.getResource("/reference/back_gesture.json")).readText()
        val steps = Json.parseToJsonElement(file).jsonObject.getValue("steps").jsonArray.map { it.jsonObject }
        assertTrue(steps.size > 70)
        for (step in steps) {
            fun number(key: String) = step.getValue(key).jsonPrimitive.float
            val size = Size(number("width"), number("height"))
            val passed = number("milliseconds") / PAGE_MILLIS
            val phase = step.getValue("phase").jsonPrimitive.content
            val look = Density(2.625f).gestureLook(
                size = size,
                progress = number("progress") - if (phase == "taken back") passed else 0f,
                isFromRight = step.getValue("edge").jsonPrimitive.content == "right",
                moved = number("moved"),
                leaving = if (phase == "lifted") passed else 0f,
            )
            val (width, height) = size.width * look.scale / 2 to size.height * look.scale / 2
            val center = size.center + look.shift
            val bounds = listOf(center.x - width, center.y - height, center.x + width, center.y + height)
            val expected = step.getValue("bounds").jsonArray.map { it.jsonPrimitive.double }
            for ((one, two) in expected.zip(bounds)) assertEquals("$step: $bounds", one, two.toDouble(), 0.5)
            assertEquals("$step", step.getValue("opacity").jsonPrimitive.double, look.alpha.toDouble(), 0.003)
        }
    }
}
