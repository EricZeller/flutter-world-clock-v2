package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.withDeviceZone
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DartDateTimeTest {
    private val formats = DataReference.load("data_formats")

    @Test
    fun `reads the same texts as Dart`() {
        for (sample in formats.getValue("times").jsonArray.map { it.jsonObject }) {
            val text = sample["text"].string!!
            val expected = sample["iso"].string
            if (expected == null) {
                assertThrows(text, IllegalArgumentException::class.java) { DartDateTime.parse(text) }
                continue
            }
            val time = DartDateTime.parse(text)
            assertEquals(text, sample["isUtc"].boolean, time.isUtc)
            // Dart writes years beyond 9999 with six digits, which no text of the app has.
            if (expected.startsWith("+")) continue
            assertEquals(text, expected, time.dateTime.toDartIsoString() + if (time.isUtc) "Z" else "")
        }
    }

    @Test
    fun `a local time is the instant Dart takes it for, also while the clocks change`() {
        for ((zone, times) in formats.getValue("localTimes").jsonObject) {
            withDeviceZone(zone) {
                for ((text, millis) in times.jsonObject) {
                    val instant = DartDateTime.parse(text).toInstant()
                    assertEquals("$text in $zone", millis.int, instant.toEpochMilli())
                }
            }
        }
    }

    @Test
    fun `writes UTC with a Z, wherever the device is, and other times without`() {
        val instant = Instant.parse("2026-10-03T15:20:01.234567890Z")
        withDeviceZone("Europe/Berlin") {
            assertEquals("2026-10-03T15:20:01.234567Z", instant.toUtcIsoString())
            assertEquals("2026-10-03T15:20:01.234Z", instant.minusNanos(567_890).toUtcIsoString())
            assertEquals("2026-10-03T15:20:01.000001Z", Instant.parse("2026-10-03T15:20:01.000001Z").toUtcIsoString())
            assertEquals(instant.minusNanos(890), DartDateTime.parse(instant.toUtcIsoString()).toInstant())
        }
        assertEquals("2026-01-05T00:00:00.000", LocalDateTime.of(2026, 1, 5, 0, 0).toDartIsoString())
    }
}
