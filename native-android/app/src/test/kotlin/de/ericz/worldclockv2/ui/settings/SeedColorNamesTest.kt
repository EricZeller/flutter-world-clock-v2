package de.ericz.worldclockv2.ui.settings

import de.ericz.worldclockv2.data.seedColors
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Test

class SeedColorNamesTest {
    @Test
    fun `colors and names are those of the Flutter app`() {
        val reference = Json.parseToJsonElement(
            File("src/test/resources/reference/color_names.json").readText(),
        ).jsonArray.map { it.jsonObject }
        assertEquals(reference.map { it.getValue("color").jsonPrimitive.long.toInt() }, seedColors)
        assertEquals(reference.map { it.getValue("name").jsonPrimitive.content }, seedColorNames)
    }
}
