package de.ericz.worldclockv2.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WttrServerTest {
    @Test
    fun `accepts a server by its name`() {
        for (url in listOf("https://wttr.in", "https://weather.example.org", "https://WTTR.in", "https://10.0.0.7", "https://a-b.c-d")) {
            assertTrue(url, WttrServer.isValidUrl(url))
        }
    }

    @Test
    fun `accepts a port`() {
        for (url in listOf("https://wttr.in:8002", "https://192.168.1.10:8443", "https://weather.example.org:1")) {
            assertTrue(url, WttrServer.isValidUrl(url))
        }
        for (url in listOf(
            "https://wttr.in:", "https://wttr.in:123456", "https://wttr.in:80a", "https://wttr.in:8002/",
            "https://wttr.in:80:80", "https://wttr.in:-1", "https://wttr.in:٨٠", "https://wttr:8002",
        )) {
            assertFalse(url, WttrServer.isValidUrl(url))
        }
    }

    @Test
    fun `rejects everything else`() {
        for (url in listOf(
            "", "wttr.in", "https://", "https://wttr", "https://wttr.in/", "https://wttr.in/x",
            "https://wttr..in", "https://.in", "https://wttr.in ", " https://wttr.in", "https://wttr.in\n",
            "https://wttr.in?x", "https://a@wttr.in", "https://wetter.köln", "HTTPS://wttr.in", "ftp://wttr.in",
        )) {
            assertFalse(url, WttrServer.isValidUrl(url))
        }
    }

    // The Flutter app accepts these. The owner decided that the native app
    // only loads over encrypted connections, so cleartext stays blocked.
    @Test
    fun `rejects http servers, since the native app only loads over https`() {
        for (url in listOf("http://wttr.in", "http://weather.example.org", "http://192.168.1.5", "http://192.168.1.10:8002")) {
            assertFalse(url, WttrServer.isValidUrl(url))
        }
    }
}
