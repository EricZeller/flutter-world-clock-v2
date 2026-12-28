package de.ericz.worldclockv2.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Port of "validates wttr.in server URLs strictly" in test/pages/settings_page_test.dart. See
 * [ServerAddressTest] too.
 */
class WttrServerTest {
    // The owner decided that the native app only loads over encrypted
    // connections, while the Flutter app also takes http://.
    @Test
    fun `takes the servers of the Flutter app, but only over https`() {
        for (host in listOf(
            "wttr.in", "localhost", "localhost:8002", "wttr:8002", "[::1]:8002", "[2001:db8::1]", "192.168.1.10:8002",
            "example.org:1", "example.org:65535",
        )) {
            assertTrue(host, WttrServer.isValidUrl("https://$host"))
            assertFalse(host, WttrServer.isValidUrl("http://$host"))
        }
        assertTrue(WttrServer.isValidUrl("HTTPS://WTTR.IN"))
    }

    @Test
    fun `rejects everything else`() {
        for (url in listOf(
            "", "wttr.in", "ftp://wttr.in", "https://", "https://a b", "https://wttr.in/", "https://wttr.in/path",
            "https://wttr.in?q=1", "https://wttr.in#hash", "https://user:pass@example.org", "https://@example.org",
            "https://example.org:", "https://example.org:0", "https://example.org:65536", "https://example.org:99999",
            "https://example.org:123456", "https://999.999.999.999", "https://-bad.example.org",
            "https://${"a".repeat(2048)}.org",
            "https://wttr..in", "https://.in", "https://wttr.in ", " https://wttr.in", "https://wttr.in\n",
            "https://wttr.in:80a", "https://wttr.in:8002/", "https://wttr.in:80:80", "https://wttr.in:-1",
            "https://wttr.in:٨٠", "https://wetter.köln",
        )) {
            assertFalse(url, WttrServer.isValidUrl(url))
        }
    }
}
