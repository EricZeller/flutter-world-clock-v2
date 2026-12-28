package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.text
import de.ericz.worldclockv2.testing.texts
import de.ericz.worldclockv2.util.DateNames
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class CityTimeReferenceTest {
    private val zones = LogicData.timeZones
    private val zoneNames = zones.names.sorted()
    private val reference by lazy { LogicReference.load("logic_time") }
    private val changes by lazy { LogicReference.load("logic_changes") }

    @Test
    fun `clocks are written like in Dart`() {
        for ((clock, expected) in reference.map("clocks")) {
            val time = LocalDate.of(2026, 12, 24).atTime(LocalTime.parse(clock))
            val actual = listOf(
                formatClock(time, use24Hour = true, showSeconds = true),
                formatClock(time, use24Hour = true, showSeconds = false),
                formatClock(time, use24Hour = false, showSeconds = true),
                formatClock(time, use24Hour = false, showSeconds = false),
                formatHour(time, use24Hour = true),
                formatHour(time, use24Hour = false),
            )
            assertEquals(clock, expected.texts, actual)
        }
    }

    @Test
    fun `offsets are written like in Dart`() {
        for ((seconds, expected) in reference.map("offsets")) {
            assertEquals(seconds, expected.text, formatOffset(Duration.ofSeconds(seconds.toLong())))
        }
    }

    @Test
    fun `every zone lists the offset of July like in Dart`() {
        val expected = reference.map("listed offsets")
        assertEquals(expected.keys.toList(), zoneNames)
        for ((zone, offsets) in expected) {
            val actual = (2025..2028).map { year -> zones.listedUtcOffset(zone, startOfMonth(year, 12)) }
            assertEquals(zone, offsets.texts, actual)
        }
    }

    @Test
    fun `coordinates are written like in Dart`() {
        for (entry in reference.list("coordinates")) {
            val (latitude, longitude, expected) = entry.jsonArray.map { it.jsonPrimitive }
            assertEquals(expected.content, formatCoordinates(latitude.double, longitude.double))
        }
    }

    @Test
    fun `days are counted like in Dart`() {
        for (entry in reference.list("days between")) {
            val (from, to, expected) = entry.jsonArray.map { it.jsonPrimitive }
            assertEquals(
                "$from to $to",
                expected.int,
                calendarDaysBetween(time(from.content).toLocalDate(), time(to.content).toLocalDate()),
            )
        }
    }

    @Test
    fun `every day from 1900 to 2100 has the week and the number of Dart`() {
        val days = generateSequence(LocalDate.of(1900, 1, 1)) { it.plusDays(1) }
            .takeWhile { it.year <= 2100 }
            .groupBy({ "${it.year}" }) { "$it ${isoWeekNumber(it)} ${dayOfYear(it)}" }
        reference.assertLines("weeks and days", days)
    }

    @Test
    fun `updates are dated like in Dart in every language`() {
        for ((language, entries) in reference.map("update times")) {
            for (entry in entries.jsonArray) {
                val (time, now, on24Hours, on12Hours) = entry.texts
                val actual = listOf(true, false).map { use24Hour ->
                    formatUpdateTime(
                        time = time(time).toInstant(ZoneOffset.UTC),
                        now = time(now).toInstant(ZoneOffset.UTC),
                        use24Hour = use24Hour,
                        names = DateNames.of(language),
                        deviceOffset = { Duration.ZERO },
                    )
                }
                assertEquals("$language $time", listOf(on24Hours, on12Hours), actual)
            }
        }
    }

    @Test
    fun `the difference to every zone is that of Dart`() {
        val instants = listOf(
            "2026-01-15T08:05:09Z", "2026-03-08T06:59:59Z", "2026-03-29T01:00:00Z",
            "2026-07-01T12:34:56Z", "2026-10-25T00:59:59Z", "2026-11-01T06:00:00Z",
            "2026-12-31T23:59:59Z",
        ).map(Instant::parse)
        val lines = reference.map("differences").keys.associateWith { device ->
            instants.flatMap { now ->
                zoneNames.map { zone ->
                    val difference = zones.differenceToLocal(zone, now, offsetsOf(device))
                    "${now.epochSecond} $zone ${formatOffset(difference)}"
                }
            }
        }
        reference.assertLines("differences", lines)
    }

    @Test
    fun `the next change of every zone is that of Dart`() {
        val lines = zoneNames.associateWith { zone ->
            offsetChangeQuestions(zone).mapNotNull { (now, within) ->
                zones.nextOffsetChange(zone, now, within)?.let { next ->
                    "${now.toEpochMilli()} ${within.toDays()} ${next.at.toEpochMilli()} ${next.change.seconds}"
                }
            }
        }
        changes.assertLines("offsets", lines.filterValues { it.isNotEmpty() })
    }

    @Test
    fun `the changes of every zone in the next two years are those of Dart`() {
        val lines = zoneNames.associateWith { zone ->
            listOf("2026-01-15T08:05:09Z", "2026-07-01T12:34:56Z").map(Instant::parse).flatMap { now ->
                zones.offsetChanges(zone, now, within = Duration.ofDays(730))
                    .map { "${now.toEpochMilli()} ${it.at.toEpochMilli()} ${it.offset.seconds}" }
            }
        }
        changes.assertLines("starts", lines.filterValues { it.isNotEmpty() })
    }

    @Test
    fun `the next change of the difference to a device is that of Dart`() {
        val lines = changes.map("differences").keys.associateWith { device ->
            val offsets = offsetsOf(device)
            zoneNames.flatMap { zone ->
                val start = Instant.parse("2026-01-03T05:07:11.130Z")
                generateSequence(start) { it + Duration.ofHours(9 * 24 + 7) }
                    .takeWhile { it < startOfMonth(2028, 1) }
                    .mapNotNull { now ->
                        zones.nextDifferenceChange(zone, now, offsets)?.let { next ->
                            val at = ChronoUnit.MICROS.between(Instant.EPOCH, next.at)
                            "${now.toEpochMilli()} $zone $at ${next.difference.seconds}"
                        }
                    }
                    .toList()
            }
        }
        val fromBerlin = lines.getValue("Europe/Berlin")
        assertEquals(emptyList<String>(), changes.list("differences to Berlin").texts - fromBerlin.toSet())
        changes.assertLines("differences", lines)
    }

    /** The questions that `_offsetChangeQuestions` of the generator asks. */
    private fun offsetChangeQuestions(zone: String): List<Pair<Instant, Duration>> = buildList {
        val twoWeeks = Duration.ofDays(14)
        var now = Instant.parse("2026-01-02T03:04:05.006Z")
        while (now < startOfMonth(2028, 1)) {
            add(now to twoWeeks)
            add(now to Duration.ofDays(365))
            now += Duration.ofHours(11 * 24 + 5)
        }
        val years = startOfMonth(2025, 1).toEpochMilli()..<startOfMonth(2030, 1).toEpochMilli()
        for (at in zones.find(zone).transitionAt.filter { it in years }) {
            for (before in listOf(twoWeeks.toMillis(), 0)) {
                for (difference in -1..1) add(Instant.ofEpochMilli(at - before + difference) to twoWeeks)
            }
        }
    }

    /** `2026-12-24 17:05` */
    private fun time(text: String): LocalDateTime = LocalDateTime.parse(text.replace(' ', 'T'))
}
