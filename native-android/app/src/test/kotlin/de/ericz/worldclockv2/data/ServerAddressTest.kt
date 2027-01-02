package de.ericz.worldclockv2.data

import de.ericz.worldclockv2.ui.designReference
import de.ericz.worldclockv2.ui.text
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerAddressTest {
    /** All kinds of texts and whether the Flutter app takes them. */
    private val servers = designReference("calmer_design").getValue("servers").jsonArray
        .map { it.jsonArray }
        .associate { (text, isValid) -> text.text to isValid.jsonPrimitive.boolean }

    @Test
    fun `an address is judged as in the Flutter app`() {
        val differences = servers.filter { (text, isValid) ->
            isServerAddress(text, allowCleartext = true) != isValid
        }
        // Android does not connect to a port with a sign.
        assertEquals(setOf("https://a.b:+80"), differences.keys)
        assertTrue("${servers.size} addresses", servers.size > 150)
    }

    @Test
    fun `without encryption no address is right`() {
        for ((text, isValid) in servers) {
            val isEncrypted = text.startsWith("https://", ignoreCase = true)
            assertEquals(text, isValid && isEncrypted && ":+" !in text, isServerAddress(text))
        }
    }

    @Test
    fun `takes servers in the network at home and refuses what is no address`() {
        for (host in listOf("wttr:8002", "localhost", "[::1]:8002", "192.168.1.10", "wttr.in:65535")) {
            assertTrue(host, isServerAddress("https://$host"))
        }
        for (host in listOf("999.1.1.1", "wttr.in:0", "wttr.in:65536", "wttr.in/", "[::1", "-wttr.in")) {
            assertFalse(host, isServerAddress("https://$host"))
        }
    }
}
