package de.ericz.worldclockv2.time

import android.content.res.AssetManager
import android.util.Log
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap

/** An offset from UTC that applies in a zone for some time. */
data class ZoneRule(val offset: Duration, val isDst: Boolean, val abbreviation: String) {
    companion object {
        val Utc = ZoneRule(Duration.ZERO, isDst = false, abbreviation = "UTC")
    }
}

/**
 * The rules of a time zone, like `Location` of the Dart package `timezone`:
 * from [transitionAt] (milliseconds since the epoch) on, the zone has the rule
 * at the index in [transitionRule] at the same position.
 */
class ZoneRules(
    val name: String,
    val transitionAt: LongArray,
    private val transitionRule: IntArray,
    private val rules: List<ZoneRule>,
) {
    private val firstRule: ZoneRule by lazy(LazyThreadSafetyMode.PUBLICATION) { findFirstRule() }

    fun ruleAt(epochMillis: Long): ZoneRule {
        if (rules.isEmpty()) return ZoneRule.Utc
        if (transitionAt.isEmpty() || epochMillis < transitionAt[0]) return firstRule
        var low = 0
        var high = transitionAt.size
        while (high - low > 1) {
            val middle = (low + high) / 2
            if (epochMillis < transitionAt[middle]) high = middle else low = middle
        }
        return rules[transitionRule[low]]
    }

    fun offsetAt(instant: Instant): Duration = ruleAt(instant.toEpochMilli()).offset

    /** The time on the clocks of the zone at [instant]. */
    fun wallClockAt(instant: Instant): LocalDateTime =
        LocalDateTime.ofInstant(instant.plus(offsetAt(instant)), ZoneOffset.UTC)

    /**
     * The instant at which the clocks of the zone show [local], as
     * `TZDateTime` of the package finds it. A time that the clocks skip counts
     * as the one after the gap: 02:30 as 03:30. One that they show twice is
     * the second in zones ahead of UTC, such as Berlin, and the first in zones
     * behind it, such as New York.
     */
    fun instantOf(local: LocalDateTime): Instant {
        val localMillis = local.toInstant(ZoneOffset.UTC).toEpochMilli()
        val localOffset = ruleAt(localMillis).offset.toMillis()
        val adjustedOffset = ruleAt(localMillis - localOffset).offset.toMillis()
        var result = localMillis - adjustedOffset
        if (localOffset != adjustedOffset &&
            localOffset - adjustedOffset < 0 &&
            adjustedOffset != ruleAt(result).offset.toMillis()
        ) {
            result = localMillis - localOffset
        }
        return Instant.ofEpochMilli(result)
    }

    /** The rule before the first transition, as the package finds it. */
    private fun findFirstRule(): ZoneRule {
        if (0 !in transitionRule) return rules.first()
        val first = transitionRule.first()
        if (rules[first].isDst) {
            for (index in first - 1 downTo 0) {
                if (!rules[index].isDst) return rules[index]
            }
        }
        return transitionRule.map { rules[it] }.firstOrNull { !it.isDst } ?: rules.first()
    }

    companion object {
        val Utc = ZoneRules("UTC", LongArray(0), IntArray(0), listOf(ZoneRule.Utc))
    }
}

/**
 * The time zones the app brings along, since those of the device can be out
 * of date: all zones of the bundled cities and their countries, in the format
 * of the Dart package `timezone` (`data/timezones.tzf`).
 */
class TimeZones(data: ByteArray) {
    private val zones: Map<String, ZoneRules> = read(ByteBuffer.wrap(data))
    private val reportedUnknown = ConcurrentHashMap.newKeySet<String>()

    val names: Set<String> get() = zones.keys

    /**
     * An unknown zone falls back to UTC instead of failing, so a single city
     * can never break the whole screen. `Europe/Kyiv` is known under its older
     * name: up to version 1.4 a bundled city had it, which can still be stored.
     */
    fun find(timeZone: String): ZoneRules = zones[if (timeZone == "Europe/Kyiv") "Europe/Kiev" else timeZone] ?: run {
        if (timeZone != "UTC" && reportedUnknown.add(timeZone)) {
            Log.w("TimeZones", "Unknown time zone \"$timeZone\", showing UTC instead.")
        }
        ZoneRules.Utc
    }

    companion object {
        const val ASSET = "data/timezones.tzf"

        private var loaded: TimeZones? = null

        /** Read once for the whole process, which can be started by the widgets alone. */
        @Synchronized
        fun of(assets: AssetManager): TimeZones = loaded ?: load(assets).also { loaded = it }

        fun load(assets: AssetManager) = TimeZones(assets.open(ASSET).use { it.readBytes() })

        /** One chunk per zone: its length, four unused bytes and the zone. */
        private fun read(data: ByteBuffer): Map<String, ZoneRules> = buildMap {
            var offset = 0
            while (offset < data.capacity()) {
                val length = data.getInt(offset)
                offset += 8
                val zone = readZone(data, offset)
                put(zone.name, zone)
                offset += length
            }
        }

        private fun readZone(data: ByteBuffer, start: Int): ZoneRules {
            fun header(index: Int) = data.getInt(start + index * 4)
            fun text(from: Int, length: Int) =
                String(data.array(), from, length, StandardCharsets.US_ASCII)

            val name = text(start + header(0), header(1))
            val abbreviations = text(start + header(2), header(3)).split('\u0000')
            val rulesAt = start + header(4)
            val rules = List(header(5)) { index ->
                val at = rulesAt + index * 8
                ZoneRule(
                    offset = Duration.ofSeconds(data.getInt(at).toLong()),
                    isDst = data.get(at + 4).toInt() == 1,
                    abbreviation = abbreviations[data.get(at + 5).toInt() and 0xff],
                )
            }
            val transitionsAt = start + header(6)
            val count = header(7)
            return ZoneRules(
                name = name,
                transitionAt = LongArray(count) { data.getDouble(transitionsAt + it * 8).toLong() * 1000 },
                transitionRule = IntArray(count) {
                    data.get(transitionsAt + count * 8 + it).toInt() and 0xff
                },
                rules = rules,
            )
        }
    }
}
