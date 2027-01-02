package de.ericz.worldclockv2.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CountryZoneTest {
    @Test
    fun `a country is keyed by the code of its flag`() {
        assertEquals("de", CountryZone.countryCode("de.webp"))
        assertEquals("de", CountryZone.countryCode("DE.png"))
        assertEquals("gb-eng", CountryZone.countryCode("gb-eng.x.webp"))
        assertEquals("", CountryZone.countryCode(""))
    }

    @Test
    fun `reads zones with and without a comment and zones of the same time`() {
        val zones = CountryZone.parseAll(
            """{"jp": [["Asia/Tokyo", 35.65, 139.74]],
                "de": [["Europe/Berlin", 52.5, 13, "most of Germany", {"Europe/Busingen": "Busingen"}]],
                "xx": []}""",
        )
        assertEquals(setOf("jp", "de", "xx"), zones.keys)
        val tokyo = zones.getValue("jp").single()
        assertEquals("Asia/Tokyo", tokyo.timeZone)
        assertEquals(35.65, tokyo.latitude, 0.0)
        assertEquals(139.74, tokyo.longitude, 0.0)
        assertEquals("", tokyo.comment)
        assertTrue(tokyo.sameTime.isEmpty())
        val berlin = zones.getValue("de").single()
        assertEquals(13.0, berlin.longitude, 0.0)
        assertEquals("most of Germany", berlin.comment)
        assertEquals(mapOf("Europe/Busingen" to "Busingen"), berlin.sameTime)
    }
}
