package de.ericz.worldclockv2.ui.cities

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.LogicData
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of the dialog, which test/pages/custom_city_dialog_test.dart checks through its fields. */
class CustomCityStateTest {
    private val now = Instant.parse("2026-10-03T10:20:30Z")

    private fun fewState(language: String = "en", editing: City? = null) =
        CustomCityState(fewCities, emptyMap(), LogicData.placeNames(language), editing)

    private fun CustomCityState.enterName() = name.setTextAndPlaceCursorAtEnd("Zuhause")

    @Test
    fun `countries can be found by name or capital`() {
        val menu = fewState().countryMenu
        assertEquals(listOf("United States"), menu.search("states"))
        assertEquals("a city stands in for a capital", listOf("United States"), menu.search("new york"))
        assertEquals("other cities do not list their country", emptyList<String>(), menu.search("seattle"))
        assertEquals(
            "two flags share the name, so their cities tell them apart",
            listOf("China (Beijing)", "China (Hong Kong)"),
            menu.search("china"),
        )
        assertEquals("custom cities offer no country", emptyList<String>(), menu.search("atlantis"))
    }

    @Test
    fun `the bundled countries can be told apart`() {
        val state = CustomCityState(LogicData.cities, emptyMap(), LogicData.placeNames("en"))
        assertEquals(
            listOf("China (Beijing)", "China (Hong Kong)", "China (Macau)"),
            state.countryMenu.search("china"),
        )

        state.countryMenu.find("united states", "United States")
        val zones = state.zoneMenu.tap()
        assertTrue(
            "the zones of its bundled cities",
            zones.containsAll(listOf("America/Chicago", "America/Los Angeles", "America/New York")),
        )
        assertFalse("America/Toronto" in zones)
    }

    @Test
    fun `in German the countries are labeled and found in German`() {
        val menu = fewState("de").countryMenu
        assertEquals(listOf("Vereinigte Staaten"), menu.search("vereinigte"))
        assertEquals("the English name is found as well", listOf("Vereinigte Staaten"), menu.search("states"))
        assertEquals(listOf("Frankreich"), menu.search("frankreich"))
        assertEquals(
            "cities are labeled with their German names",
            listOf("China (Hongkong)", "China (Peking)"),
            menu.search("china"),
        )
        assertEquals("and found by their English names", listOf("China (Peking)"), menu.search("beijing"))
        assertEquals(listOf("China (Hongkong)"), menu.search("Hongkong"))
    }

    @Test
    fun `in German the cities keep the English country`() {
        val state = fewState("de")
        state.enterName()
        state.countryMenu.find("deutsch", "Deutschland")
        val city = state.save(now)
        assertEquals("Germany", city.country)
        assertEquals("de.webp", city.flag)
    }

    @Test
    fun `a city entered in German finds its country`() {
        val state = fewState("de", custom(country = "Frankreich", timeZone = "Europe/Paris"))
        assertEquals("Frankreich", state.countryMenu.text)
        assertNull(state.unknownCountry)
    }

    @Test
    fun `a new app language relabels the picked country`() {
        val state = fewState()
        state.countryMenu.find("germ", "Germany")

        state.relabel(LogicData.placeNames("de"))
        assertEquals("Deutschland", state.countryMenu.text)
        assertFalse("no name yet, but the country stays picked", state.canSave)
        state.enterName()
        assertTrue("the country and its only zone are still picked", state.canSave)
        val found = state.countryMenu.search("frankr")
        assertEquals("the menu is in the new language", listOf("Frankreich"), found)
    }

    @Test
    fun `French labels China and Hong Kong apart`() {
        assertEquals(
            listOf("Chine (Hong Kong)", "Chine (Pékin)"),
            fewState("fr").countryMenu.search("chine"),
        )
    }

    @Test
    fun `the time zone needs a country first`() {
        val state = fewState()
        state.enterName()
        assertNull(state.country)
        assertFalse(state.canSave)
    }

    @Test
    fun `a country offers only its own time zones`() {
        val state = fewState()
        state.countryMenu.find("united", "United States")
        assertEquals("the country has more than one zone", "", state.zoneMenu.text)
        assertEquals(listOf("America/Los Angeles", "America/New York"), state.zoneMenu.tap())
        assertEquals(
            "zones can still be found by their cities",
            listOf("America/Los Angeles"),
            state.zoneMenu.search("seattle"),
        )
        assertEquals(emptyList<String>(), state.zoneMenu.search("tokyo"))
    }

    @Test
    fun `a country with one time zone picks it`() {
        val state = fewState()
        state.enterName()
        state.countryMenu.find("jap", "Japan")
        assertEquals("Asia/Tokyo", state.zoneMenu.text)
        assertTrue(state.canSave)
    }

    @Test
    fun `changing the country clears a time zone that does not fit`() {
        val state = fewState()
        state.enterName()
        state.countryMenu.find("united", "United States")
        state.zoneMenu.find("new", "America/New York")
        assertTrue(state.canSave)

        state.countryMenu.find("hong", "China (Hong Kong)")
        assertEquals("Asia/Hong Kong", state.zoneMenu.text)

        state.countryMenu.find("united", "United States")
        assertEquals("", state.zoneMenu.text)
        assertFalse(state.canSave)
    }

    @Test
    fun `saving needs a name, a country and a time zone of it`() {
        val state = fewState()
        assertFalse(state.canSave)

        state.countryMenu.find("united", "United States")
        state.zoneMenu.find("los", "America/Los Angeles")
        assertFalse("the name is missing", state.canSave)
        state.name.setTextAndPlaceCursorAtEnd("  ")
        assertFalse("the name is blank", state.canSave)

        state.enterName()
        assertTrue(state.canSave)

        state.zoneMenu.type("new")
        assertFalse("the typed text no longer names a time zone", state.canSave)
        state.zoneMenu.pick("America/New York")
        assertTrue(state.canSave)

        state.countryMenu.type("fra")
        assertFalse("the typed text no longer names a country", state.canSave)
        assertNull(state.country)
    }

    @Test
    fun `saves the picked country with its flag and its own city data`() {
        val state = fewState()
        state.enterName()
        state.countryMenu.find("fra", "France")
        assertEquals("Europe/Paris", state.zoneMenu.text)

        val city = state.save(now)
        assertEquals("Zuhause", city.name)
        assertEquals("France", city.country)
        assertEquals("fr.webp", city.flag)
        assertEquals("Europe/Paris", city.timeZone)
        assertEquals("+02:00", city.utc)
        val place = city.latitude to city.longitude
        assertEquals("from Paris, not from Monaco in the same zone", 48.86 to 2.35, place)
        assertTrue(city.isCustom)
    }

    @Test
    fun `an old city keeps a matching country and time zone`() {
        val state = fewState(editing = custom(country = "Japan", flag = "jp.webp"))
        assertEquals("Zuhause", state.name.text.toString())
        assertEquals("Japan", state.countryMenu.text)
        assertEquals("Asia/Tokyo", state.zoneMenu.text)
        val city = state.save(now)
        assertEquals(listOf("Japan", "jp.webp", "Asia/Tokyo"), listOf(city.country, city.flag, city.timeZone))
    }

    @Test
    fun `an old city without country takes the only country of its zone`() {
        val state = fewState(editing = custom())
        assertEquals("Japan", state.countryMenu.text)
        assertTrue(state.canSave)
        val city = state.save(now)
        assertEquals("Japan" to "jp.webp", city.country to city.flag)
    }

    @Test
    fun `an old city with a flag of no country takes the only country of its zone`() {
        val state = fewState(editing = custom(flag = "xx.webp"))
        assertEquals("Japan", state.countryMenu.text)
        val city = state.save(now)
        assertEquals("Japan" to "jp.webp", city.country to city.flag)
    }

    @Test
    fun `a typed country name is saved as the one of its flag`() {
        val state =
            fewState(editing = custom(country = "Deutschland", flag = "de.webp", timeZone = "Europe/Berlin"))
        assertEquals("Germany", state.countryMenu.text)
        val city = state.save(now)
        assertEquals("Germany" to "de.webp", city.country to city.flag)
        assertEquals("Europe/Berlin", city.timeZone)
    }

    @Test
    fun `prefers the flag or name whose country has the zone`() {
        val state = fewState(
            editing = custom(country = "United States", flag = "jp.webp", timeZone = "America/New_York"),
        )
        assertEquals("United States", state.countryMenu.text)
        assertEquals("America/New York", state.zoneMenu.text)
        val city = state.save(now)
        assertEquals("United States" to "us.webp", city.country to city.flag)
    }

    @Test
    fun `shows a time zone of another country until it is fixed`() {
        val state =
            fewState(editing = custom(country = "Germany", flag = "jp.webp", timeZone = "America/New_York"))
        assertEquals("neither has the zone, so the flag wins", "Japan", state.countryMenu.text)
        assertEquals("America/New York", state.zoneMenu.text)
        assertTrue(state.isZoneForeign)
        assertFalse(state.canSave)

        assertEquals(listOf("Asia/Tokyo"), state.zoneMenu.tap())
        state.zoneMenu.pick("Asia/Tokyo")
        assertFalse(state.isZoneForeign)
        val city = state.save(now)
        assertEquals("Japan" to "Asia/Tokyo", city.country to city.timeZone)
    }

    @Test
    fun `shows an unknown country until one of the list is picked`() {
        val state = fewState(editing = custom(country = " Atlantis "))
        assertEquals("Atlantis", state.countryMenu.text)
        assertEquals("Atlantis", state.unknownCountry)
        assertEquals("Asia/Tokyo", state.zoneMenu.text)
        assertNull("so its zone cannot be changed", state.country)
        assertFalse(state.canSave)

        state.countryMenu.find("jap", "Japan")
        assertNull(state.unknownCountry)
        assertEquals("Asia/Tokyo", state.zoneMenu.text)
        val city = state.save(now)
        assertEquals("Japan" to "jp.webp", city.country to city.flag)
    }

    @Test
    fun `a country offers all its zones, not only its cities'`() {
        val state = bundledState()
        state.countryMenu.find("canada", "Canada")
        assertEquals("its bundled cities are in several zones", "", state.zoneMenu.text)
        assertEquals(listOf("America/Vancouver"), state.zoneMenu.search("vancouver"))
        assertEquals("tells where it applies", "MST - BC (most areas)", state.zoneMenu.shown.single().comment)
        assertEquals(listOf("America/Toronto"), state.zoneMenu.search("toronto"))
        assertEquals(listOf("America/St Johns"), state.zoneMenu.search("america/st_j"))
        assertEquals(emptyList<String>(), state.zoneMenu.search("los angeles"))

        state.countryMenu.find("australia", "Australia")
        assertEquals(listOf("Australia/Perth"), state.zoneMenu.search("perth"))
        assertEquals(listOf("Australia/Sydney"), state.zoneMenu.search("sydney"))

        state.countryMenu.find("russia", "Russia")
        assertEquals(listOf("Asia/Novosibirsk"), state.zoneMenu.search("novosibirsk"))
    }

    @Test
    fun `zones are sorted and can be found by where they apply`() {
        val state = bundledState()
        state.countryMenu.find("canada", "Canada")
        assertEquals(
            listOf("America/Creston", "America/Edmonton", "America/Fort Nelson", "America/Vancouver"),
            state.zoneMenu.search("bc"),
        )
        assertEquals(listOf("America/Vancouver"), state.zoneMenu.search("mst bc most"))

        state.countryMenu.find("united states", "United States")
        assertEquals(
            "zones can still be found by their cities",
            listOf("America/Los Angeles"),
            state.zoneMenu.search("seattle"),
        )
        assertTrue("America/Anchorage" in state.zoneMenu.search("alaska"))
    }

    @Test
    fun `a country with a single zone still picks it`() {
        val state = bundledState()
        state.countryMenu.find("japan", "Japan")
        assertEquals("Asia/Tokyo", state.zoneMenu.text)
        state.countryMenu.find("hong", "China (Hong Kong)")
        assertEquals("Asia/Hong Kong", state.zoneMenu.text)
        state.countryMenu.find("kosovo", "Kosovo")
        assertEquals("not in the tz database, so the one of its city", "Europe/Belgrade", state.zoneMenu.text)
    }

    @Test
    fun `the zone of the bundled cities is preselected`() {
        val state = bundledState()
        state.enterName()
        state.countryMenu.find("germany", "Germany")
        assertEquals("Europe/Berlin", state.zoneMenu.text)
        assertTrue(state.canSave)

        state.countryMenu.find("spain", "Spain")
        assertEquals("Europe/Madrid", state.zoneMenu.text)
        assertEquals("the picked zone tells where it applies", "Spain (mainland)", state.zone?.comment)
        assertEquals(
            "the other zones are still offered",
            listOf("Africa/Ceuta", "Atlantic/Canary", "Europe/Madrid"),
            state.zoneMenu.tap(),
        )
        state.zoneMenu.pick("Africa/Ceuta")
        assertEquals("Africa/Ceuta", state.zoneMenu.text)
        assertEquals("Ceuta, Melilla", state.zone?.comment)

        state.countryMenu.find("united states", "United States")
        assertEquals("its bundled cities have several zones", "", state.zoneMenu.text)
        assertFalse(state.canSave)
    }

    @Test
    fun `Germany offers only Europe_Berlin`() {
        val state = bundledState()
        state.countryMenu.find("germany", "Germany")
        val zones = state.zoneMenu.tap()
        assertEquals("Busingen has had the time of Berlin since 1981", listOf("Europe/Berlin"), zones)
        assertEquals("the only zone of a country needs no comment", "", state.zoneMenu.shown.single().comment)
    }

    @Test
    fun `a zone with the time of another is found as that one`() {
        val state = bundledState()
        state.countryMenu.find("germany", "Germany")
        assertEquals(listOf("Europe/Berlin"), state.zoneMenu.search("busingen"))
        state.countryMenu.find("united states", "United States")
        assertEquals(listOf("America/New York"), state.zoneMenu.search("detroit"))
        assertEquals(listOf("America/Denver"), state.zoneMenu.search("boise"))
        state.countryMenu.find("canada", "Canada")
        assertEquals(listOf("America/Creston"), state.zoneMenu.search("dawson cr"))
    }

    @Test
    fun `a city saved with Europe_Busingen gets Europe_Berlin`() {
        val state = bundledState(
            editing = custom("Germany", "de.webp", "Europe/Busingen", name = "Büsingen", utc = "+02:00"),
        )
        assertEquals("Germany", state.countryMenu.text)
        assertEquals("Europe/Berlin", state.zoneMenu.text)
        assertFalse(state.isZoneForeign)
        assertTrue(state.canSave)
        val city = state.save(now)
        assertEquals("Büsingen", city.name)
        assertEquals("Germany" to "Europe/Berlin", city.country to city.timeZone)
    }

    @Test
    fun `a zone with the time of another finds its country`() {
        val state = bundledState(editing = custom(timeZone = "America/Detroit"))
        assertEquals("United States", state.countryMenu.text)
        assertEquals("America/New York", state.zoneMenu.text)

        state.countryMenu.find("canada", "Canada")
        assertEquals("Detroit is no zone of Canada, whose cities are in several", "", state.zoneMenu.text)
    }

    @Test
    fun `an alias zone of a city is offered once`() {
        val state = bundledState()
        state.countryMenu.find("ukraine", "Ukraine")
        assertEquals(listOf("Europe/Kiev", "Europe/Simferopol"), state.zoneMenu.tap())
        assertEquals(listOf("Europe/Kiev"), state.zoneMenu.search("kyiv"))
    }

    @Test
    fun `a zone without a bundled city saves its own location`() {
        val state = bundledState()
        state.enterName()
        state.countryMenu.find("canada", "Canada")
        state.zoneMenu.find("vancouver", "America/Vancouver")
        val city = state.save(now)
        assertEquals("Canada", city.country)
        assertEquals("ca.webp", city.flag)
        assertEquals("America/Vancouver", city.timeZone)
        assertEquals("as listed in summer, like Seattle", "-07:00", city.utc)
        assertEquals(49.2667, city.latitude!!, 0.0001)
        assertEquals(-123.1167, city.longitude!!, 0.0001)
        assertEquals("with the country, for wttr.in", "Zuhause, Canada", city.weatherZone)
        assertTrue(city.isCustom)
    }

    @Test
    fun `a zone without a bundled city saves its offset`() {
        val state = bundledState()
        state.enterName()
        state.countryMenu.find("australia", "Australia")
        state.zoneMenu.find("perth", "Australia/Perth")
        val city = state.save(now)
        assertEquals("+08:00", city.utc)
        assertEquals(-31.95, city.latitude!!, 0.01)
    }

    @Test
    fun `a zone with a bundled city keeps saving its data`() {
        val state = bundledState()
        state.enterName()
        state.countryMenu.find("canada", "Canada")
        state.zoneMenu.find("toronto", "America/Toronto")
        val city = state.save(now)
        assertEquals("America/Toronto", city.timeZone)
        assertEquals("-04:00", city.utc)
        val place = city.latitude to city.longitude
        assertEquals("the location of the zone, from zone.tab", 43.65 to -79.3833, place)
    }

    @Test
    fun `a city of an older version gets the zone of its country`() {
        val state = bundledState(
            editing = custom("Canada", "ca.webp", "America/Los_Angeles", name = "Vancouver", utc = "-07:00"),
        )
        assertEquals("Canada", state.countryMenu.text)
        assertEquals("America/Los Angeles", state.zoneMenu.text)
        assertTrue(state.isZoneForeign)
        assertFalse(state.canSave)

        state.zoneMenu.find("vancouver", "America/Vancouver")
        assertFalse(state.isZoneForeign)
        val city = state.save(now)
        assertEquals("Vancouver", city.name)
        assertEquals("Canada" to "America/Vancouver", city.country to city.timeZone)
        assertEquals("-07:00", city.utc)
        assertEquals(49.27, city.latitude!!, 0.01)
    }

    @Test
    fun `a city of an older version keeps a zone that now fits`() {
        val state = bundledState(
            editing = custom("Australia", "au.webp", "Australia/Perth", name = "Perth", utc = "+08:00"),
        )
        assertEquals("Australia", state.countryMenu.text)
        assertEquals("Australia/Perth", state.zoneMenu.text)
        assertFalse(state.isZoneForeign)
        assertTrue(state.canSave)
    }
}
