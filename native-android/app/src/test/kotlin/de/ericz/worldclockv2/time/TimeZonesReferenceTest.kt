package de.ericz.worldclockv2.time

import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.LogicReference
import de.ericz.worldclockv2.testing.text
import de.ericz.worldclockv2.testing.texts
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import kotlin.math.abs
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** The rules of all bundled zones against those the Dart package `timezone` finds. */
class TimeZonesReferenceTest {
    private val zones = LogicData.timeZones
    private val reference = LogicReference.load("logic_zones")

    @Test
    fun `zones with half hours, at the date line and with special rules show the time of Dart`() {
        for ((name, expected) in reference.map("samples")) {
            val years = if (name == "Pacific/Apia 2011") 2011..2011 else 2026..2027
            assertEquals(name, expected.texts, linesOf(name.substringBefore(' '), years))
        }
    }

    @Test
    fun `every zone shows the time of Dart from 1900 to 2100`() {
        assertEquals(401, zones.names.size)
        reference.assertLines("zones", zones.names.sorted().associateWith { linesOf(it, 1900..2100) })
    }

    @Test
    fun `the rule before the first change is found like in Dart`() {
        val synthetic = reference.map("synthetic")
        val made = TimeZones(Base64.getDecoder().decode(synthetic.getValue("data").text))
        val expected = synthetic.getValue("rules").jsonObject
        assertEquals(expected.keys, made.names)
        for ((name, rules) in expected) {
            val found = listOf(-1L, 0, 999_999, 1_000_000, 1_999_999, 2_000_000).map { at ->
                val rule = made.find(name).ruleAt(at)
                val seconds = rule.offset.seconds
                val size = abs(seconds)
                val offset = "%s%d:%02d:%02d.000000"
                    .format(if (seconds < 0) "-" else "", size / 3600, size / 60 % 60, size % 60)
                "[${rule.abbreviation} offset=$offset dst=${rule.isDst}]"
            }
            assertEquals(name, rules.texts, found)
        }
    }

    /** The lines that `_zoneLines` of the generator writes. */
    private fun linesOf(name: String, years: IntRange): List<String> = buildList {
        val zone = zones.find(name)
        fun shown(at: Long) {
            val rule = zone.ruleAt(at)
            val clock = zones.wallClock(name, Instant.ofEpochMilli(at))
            add(
                "$at ${rule.offset.seconds} ${if (rule.isDst) 1 else 0} ${rule.abbreviation} " +
                    clock.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
            )
        }

        fun found(localTime: Long) {
            val local = LocalDateTime.ofInstant(Instant.ofEpochMilli(localTime), ZoneOffset.UTC)
            add("$localTime at ${zone.instantOf(local).toEpochMilli()}")
        }

        for (year in years) {
            for (month in listOf(1, 7)) {
                val day = LocalDate.of(year, month, 1)
                shown(day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
                found(day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli())
            }
        }
        val first = startOfMonth(years.first, 1).toEpochMilli()
        val end = startOfMonth(years.last + 1, 1).toEpochMilli()
        for (at in zone.transitionAt) {
            if (at < first || at >= end) continue
            shown(at - 1)
            shown(at)
            shown(at + 1)
            val before = at + zone.ruleAt(at - 1).offset.toMillis()
            val after = at + zone.ruleAt(at).offset.toMillis()
            val from = minOf(before, after)
            val to = maxOf(before, after)
            listOf(
                from - 3_600_000, from - 1, from, from + 1, (from + to) / 2,
                to - 1, to, to + 1, to + 3_600_000,
            ).forEach(::found)
        }
    }
}
