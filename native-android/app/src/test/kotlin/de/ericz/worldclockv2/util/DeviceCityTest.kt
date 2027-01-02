package de.ericz.worldclockv2.util

import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.offsetsOf
import de.ericz.worldclockv2.testing.withDeviceZone
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceCityTest {
    private val hamburg = city("Hamburg", "Europe/Berlin", "de", population = 1_800_000)
    private val berlin = city("Berlin", "Europe/Berlin", "de", population = 3_400_000, isCapital = true)
    private val munich = city("Munich", "Europe/Berlin", "de", population = 1_500_000)
    private val marseille = city("Marseille", "Europe/Paris", "fr", population = 870_000)
    private val paris = city("Paris", "Europe/Paris", "fr", population = 2_100_000, isCapital = true)
    private val lagos = city("Lagos", "Africa/Lagos", "ng", population = 15_000_000)
    private val newYork = city("New York", "America/New_York", "us", population = 8_800_000)
    private val bogota = city("Bogotá", "America/Bogota", "co", population = 7_700_000, isCapital = true)
    private val cities = listOf(hamburg, berlin, munich, marseille, paris, lagos, newYork, bogota)

    private val winter = Instant.parse("2026-01-15T12:00:00Z")
    private val summer = Instant.parse("2026-07-15T12:00:00Z")

    private fun city(
        name: String,
        timeZone: String,
        code: String,
        population: Int = 0,
        isCapital: Boolean = false,
    ) = City(
        name = name,
        country = code,
        timeZone = timeZone,
        flag = "$code.webp",
        utc = "",
        weatherZone = name,
        population = population,
        isCapital = isCapital,
    )

    private fun find(
        countryCode: String?,
        deviceOffset: (Instant) -> Duration,
        now: Instant = winter,
        among: List<City> = cities,
    ) = deviceCity(among, LogicData.timeZones, countryCode, now, deviceOffset)

    @Test
    fun `prefers the capital of the locale's country`() {
        val berlinTime = offsetsOf("Europe/Berlin")
        assertEquals(berlin, find("DE", berlinTime))
        assertEquals(berlin, find("DE", berlinTime, now = summer))
        assertEquals(paris, find("FR", berlinTime))
    }

    @Test
    fun `prefers the largest city if the country has no capital in the zone`() {
        assertEquals(hamburg, find("DE", offsetsOf("Europe/Berlin"), among = listOf(munich, hamburg, paris)))
        assertEquals(newYork, find("US", offsetsOf("America/New_York")))
    }

    @Test
    fun `tells zones with and without daylight saving time apart`() {
        assertEquals(lagos, find("NG", { Duration.ofHours(1) }))
        assertNull(find("DE", { Duration.ofHours(1) }))
        assertEquals(bogota, find("CO", { Duration.ofHours(-5) }))
        assertNull(find("US", { Duration.ofHours(-5) }))
        assertEquals(newYork, find("US", offsetsOf("America/New_York"), now = summer))
    }

    @Test
    fun `does not guess a city of another country`() {
        val berlinTime = offsetsOf("Europe/Berlin")
        assertNull("many countries share the time of Berlin", find("US", berlinTime))
        assertNull(find(null, berlinTime))
        val home = city("Home", "Europe/Berlin", "")
        assertNull("a locale without a country", find("", berlinTime, among = listOf(home)))
        assertEquals("in any case", berlin, find("de", berlinTime))
    }

    @Test
    fun `there is none if no city matches`() {
        assertNull(find("DE", offsetsOf("Asia/Tokyo")))
        assertNull(find("DE", offsetsOf("Europe/Berlin"), among = emptyList()))
    }

    @Test
    fun `of equally large cities the first is taken`() {
        val twins = listOf("Bielefeld", "Bonn").map { city(it, "Europe/Berlin", "de", population = 330_000) }
        assertEquals(twins.first(), find("DE", offsetsOf("Europe/Berlin"), among = twins))
    }

    @Test
    fun `goes by the time zone the device is in`() {
        withDeviceZone("America/New_York") {
            assertEquals(newYork, deviceCity(cities, LogicData.timeZones, "US", winter))
        }
        withDeviceZone("Europe/Paris") {
            assertEquals(berlin, deviceCity(cities, LogicData.timeZones, "DE", winter))
            assertNull(deviceCity(cities, LogicData.timeZones, "US", winter))
        }
    }

    @Test
    fun `goes by the year on the device`() {
        // Almaty went from +06:00 to +05:00 in March 2024, Bishkek stayed.
        val almaty = city("Almaty", "Asia/Almaty", "kz")
        val newYear = Instant.parse("2023-12-31T19:00:00Z")
        val inAlmaty = offsetsOf("Asia/Almaty")
        val inBishkek = offsetsOf("Asia/Bishkek")

        assertEquals(almaty, find("KZ", inAlmaty, now = newYear, among = listOf(almaty)))
        assertNull("in July 2024 they differ", find("KZ", inBishkek, now = newYear, among = listOf(almaty)))
        assertEquals(
            "in July 2023 they did not",
            almaty,
            find("KZ", inBishkek, now = newYear - Duration.ofHours(2), among = listOf(almaty)),
        )
    }
}
