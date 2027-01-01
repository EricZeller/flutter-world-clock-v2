package de.ericz.worldclockv2.widget

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.WorldClockWidgetProvider
import de.ericz.worldclockv2.data.HttpClient
import de.ericz.worldclockv2.data.HttpResponse
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.model.LatLng
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.resourcesIn
import de.ericz.worldclockv2.time.citySunTimes
import de.ericz.worldclockv2.util.StrictJson
import de.ericz.worldclockv2.util.boolean
import de.ericz.worldclockv2.util.int
import de.ericz.worldclockv2.util.isAbsent
import de.ericz.worldclockv2.util.string
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Port of test/services/home_widget_sync_test.dart, and what the Dart code writes for the same cities. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class HomeWidgetSyncTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = FakePreferences()
    private var now = Instant.parse("2026-10-03T10:00:00Z")
    private val colors =
        WidgetColors(background = 0xFF112233.toInt(), primary = 0xFF445566.toInt(), secondary = 0x01020304)

    private val tokyo = City("Tokyo", "Japan", "Asia/Tokyo", "jp.webp", "+09:00", "Tokyo")
    private val twoCities = JsonArray(listOf(City.Berlin, tokyo).map(City::toJson)).toString()

    private fun TestScope.app(
        http: HttpClient = FakeWttr(),
        context: Context = this@HomeWidgetSyncTest.context,
        readAsset: (String) -> String = { twoCities },
    ): AppContainer {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return AppContainer(context, http, { now }, readAsset, store, backgroundScope, dispatcher, dispatcher)
    }

    private suspend fun AppContainer.sync(language: String = "en") =
        homeWidgetSync.sync(resourcesIn(language), LogicData.placeNames(language)::name, colors).join()

    private fun placeWidgets(vararg ids: Int, provider: Class<*> = WorldClockWidgetProvider::class.java) {
        val shadow = shadowOf(AppWidgetManager.getInstance(context))
        for (id in ids) shadow.bindAppWidgetId(id, ComponentName(context, provider))
    }

    /** What the widgets show; without the marks of the plugin, which are all `false`. */
    private fun written(): Map<String, Any?> {
        val (marks, values) = WidgetPreferences.of(context).all.entries.partition { "home_widget.double." in it.key }
        assertEquals(values.map { "home_widget.double.${it.key}" }.toSet(), marks.map { it.key }.toSet())
        assertTrue(marks.all { it.value == false })
        return values.associate { it.toPair() }
    }

    /** What the app sent to have the widgets drawn again. */
    private val updates
        get() = shadowOf(context as Application).broadcastIntents
            .filter { it.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE }
    private val bothKinds =
        listOf(WorldClockWidgetProvider::class.java, WorldClockListWidgetProvider::class.java).map { it.name }

    private fun parts(widgetId: Int? = null): List<JsonObject> {
        val stored = written()[WidgetPreferences.forWidget("weather", widgetId)] as String
        return StrictJson.parseToJsonElement(stored).jsonArray.map { it.jsonObject }
    }

    /** How often a sync has written the widgets. */
    private fun writes(): Int = updates.size / bothKinds.size

    /** The weather a widget shows until the forecast begins, as its icon, temperature and text. */
    private fun weather(widgetId: Int? = null) =
        parts(widgetId).first().let { listOf(it["icon"].string, it["temperature"].string, it["text"].string) }

    @Test
    fun `writes exactly what the Flutter app writes`() = runTest {
        for (sample in DataReference.load("data_widgets").getValue("syncs").jsonArray.map { it.jsonObject }) {
            store.values.clear()
            WidgetPreferences.of(context).edit().clear().commit()
            now = Instant.parse(sample["now"].string!!)
            val language = sample["language"].string!!
            val wttr = FakeWttr(today = LocalDate.parse(sample["day"].string!!))
            val app = app(wttr) { path -> repositoryFile("assets/$path").readText() }
            fun city(text: String): City {
                val city = LogicData.city(text.substringBefore(':'))
                return if (':' in text) city.withLabel(text.substringAfter(':')) else city
            }

            app.cities.saveFavorites(sample.getValue("favorites").jsonArray.map { city(it.string!!) })
            val widgets = sample.getValue("widgets").jsonObject
            for ((id, name) in widgets) app.cities.saveWidgetCity(id.toInt(), city(name.string!!))
            // Widget 5 has lost its own city.
            placeWidgets(5, *widgets.keys.map { it.toInt() }.toIntArray())
            for (key in WidgetPreferences.cityKeys) {
                WidgetPreferences.edit(context) { with(WidgetPreferences) { putText("${key}_5", "old") } }
            }
            app.settings.setUseFahrenheit(sample["fahrenheit"].boolean!!)
            app.settings.setWidgetOpacity(0.35)
            app.settings.setWidgetLayout(WidgetLayout.Compact)
            app.settings.setUse24Hour(false)
            val (background, primary, secondary) = sample.getValue("colors").jsonArray.map { it.int!!.toInt() }
            app.homeWidgetSync.sync(
                resourcesIn(language), LogicData.placeNames(language)::name,
                WidgetColors(background, primary, secondary),
            ).join()

            val expected = sample.getValue("written").jsonObject.filterValues { !it.isAbsent }
                .mapValues { (_, value) -> value.string ?: value.boolean }
            assertEquals(sample["name"].string, expected, written())
        }
    }

    // Port of the Dart tests

    @Test
    fun `widgets without their own city show the first favorite`() = runTest {
        val app = app()
        app.cities.saveFavorites(listOf(tokyo, City.Berlin))
        placeWidgets(3)
        placeWidgets(4, provider = WorldClockListWidgetProvider::class.java)
        app.sync()
        assertEquals("Tokyo", written()["city"])
        assertEquals("Asia/Tokyo", written()["timeZone"])
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), weather())
        assertEquals("at once, and again with the weather", bothKinds + bothKinds, updates.map { it.component!!.className })
        assertEquals(
            listOf(listOf(3), listOf(4), listOf(3), listOf(4)),
            updates.map { it.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)!!.toList() },
        )
    }

    @Test
    fun `the list shows the first five favorites`() = runTest {
        val zones = listOf("Asia/Seoul", "Asia/Dubai", "Africa/Cairo", "Asia/Kabul")
        val app = app()
        app.cities.saveFavorites(
            listOf(tokyo.withLabel("Mama"), City.Berlin) +
                zones.map { City(it, "Japan", it, "jp.webp", "+09:00", "Tokyo", isCustom = true) },
        )
        app.sync()
        assertEquals(
            """[{"id":"Tokyo|Japan|Asia/Tokyo|false","name":"Mama","timeZone":"Asia/Tokyo"},""" +
                """{"id":"Berlin|Germany|Europe/Berlin|false","name":"Berlin","timeZone":"Europe/Berlin"},""" +
                zones.take(3).joinToString(",") { """{"id":"$it|Japan|$it|true","name":"$it","timeZone":"$it"}""" } +
                "]",
            written()["favorites"],
        )
    }

    @Test
    fun `a widget with its own city gets suffixed keys`() = runTest {
        placeWidgets(7, 8)
        val app = app()
        app.cities.saveWidgetCity(7, tokyo)
        app.sync()
        assertEquals("Berlin", written()["city"])
        assertEquals("Tokyo", written()["city_7"])
        assertEquals("Asia/Tokyo", written()["timeZone_7"])
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), weather(7))
        assertFalse("widget 8 follows the first favorite", "city_8" in written())
    }

    @Test
    fun `a widget that lost its own city shows the first favorite`() = runTest {
        placeWidgets(7)
        WidgetPreferences.edit(context) {
            with(WidgetPreferences) { for (key in cityKeys) putText("${key}_7", "Tokyo") }
        }
        app().sync()
        assertTrue(written().keys.none { it.endsWith("_7") })
        assertEquals("Berlin", written()["city"])
    }

    @Test
    fun `gets the forecast for while the app is closed`() = runTest {
        // Noon in Tokyo.
        val fetchedAt = LocalDateTime.of(2026, 10, 3, 3, 0).toInstant(ZoneOffset.UTC)
        now = fetchedAt
        val wttr = FakeWttr()
        val app = app(wttr)
        app.cities.saveFavorites(listOf(tokyo))
        app.sync()
        wttr.offline = true
        now += Duration.ofHours(5)
        app.sync()

        val hours = parts().map { Instant.ofEpochMilli(it["from"].int!!) }
        // The forecast for 15:00 counts from 13:30 and so on, until that for
        // 21:00 the day after tomorrow. The sun adds some of its own.
        val forecast = (0L..<3 + 2 * 8).map { fetchedAt + Duration.ofMinutes(90) + Duration.ofHours(3 * it) }
        assertEquals(fetchedAt, hours.first())
        assertEquals(forecast, hours.filter { it in forecast })
        assertEquals(forecast.last(), hours.last())
        assertEquals(hours.sorted(), hours)
    }

    /** A server that only has the weather of [day], with a clear sky all night and morning. */
    private fun clearSkyOn(day: LocalDate): FakeWttr {
        val answer = StrictJson.parseToJsonElement(FakeWttr().body).jsonObject
        val clearDay = JsonArray(listOf(answer.getValue("weather").jsonArray[2]))
        return FakeWttr(body = JsonObject(answer + ("weather" to clearDay)).toString(), today = day)
    }

    @Test
    fun `the symbol in the forecast changes with the sun`() = runTest {
        val nairobi = City(
            "Nairobi", "Kenya", "Africa/Nairobi", "ke.webp", "+03:00", "Nairobi", latitude = -1.28, longitude = 36.82,
        )
        val day = LocalDate.of(2026, 10, 3)
        now = LogicData.timeZones.find(nairobi.timeZone).instantOf(day.atStartOfDay())
        val app = app(clearSkyOn(day))
        app.settings.setUseFahrenheit(true)
        app.cities.saveFavorites(listOf(nairobi))
        app.sync()

        val sun = LogicData.timeZones.citySunTimes(nairobi, now)!!
        val daylight = sun.sunrise!!..<sun.sunset!!
        for (part in parts()) {
            val from = Instant.ofEpochMilli(part["from"].int!!)
            val icon = part["icon"].string!!
            if (icon != "☀️" && icon != "🌙") continue
            assertEquals("$from", if (from in daylight) "☀️" else "🌙", icon)
            assertTrue(part["text"].string!!.startsWith(icon))
        }
        assertTrue(sun.sunrise.toEpochMilli() in parts().map { it["from"].int })
        assertEquals("15 °C at midnight, 14 °C at three", "57°", parts()[1]["temperature"].string)
    }

    @Test
    fun `a sunrise at the very begin of a forecast does not list it twice`() = runTest {
        val day = LocalDate.of(2026, 10, 3)
        val zone = LogicData.timeZones.find("Africa/Nairobi")
        now = zone.instantOf(day.atStartOfDay())
        // That for six o'clock.
        val begin = zone.instantOf(day.atTime(4, 30))
        fun cityAt(longitude: Double) = City(
            "Nairobi", "Kenya", "Africa/Nairobi", "ke.webp", "+03:00", "Nairobi", latitude = -1.28, longitude = longitude,
        )
        fun sunrise(longitude: Double) = LogicData.timeZones.citySunTimes(cityAt(longitude), now)!!.sunrise!!
        var longitude = 60.0
        // The sun rises four minutes earlier with each degree to the east.
        repeat(5) { longitude += Duration.between(begin, sunrise(longitude)).toMillis() / 240_000.0 }
        assertEquals(begin, sunrise(longitude))

        val app = app(clearSkyOn(day))
        app.cities.saveFavorites(listOf(cityAt(longitude)))
        app.sync()
        val times = parts().map { it["from"].int }
        assertTrue(begin.toEpochMilli() in times)
        assertEquals(times.distinct(), times)
    }

    /** Where the server found it, as the app only knows its time zone. */
    @Test
    fun `the sun of a custom city is that of the place its weather is from`() = runTest {
        val home = City("Home", "Germany", "Europe/Berlin", "de.webp", "+02:00", "Home", isCustom = true)
        val day = LocalDate.of(2026, 10, 3)
        now = LogicData.timeZones.find(home.timeZone).instantOf(day.atStartOfDay())
        val app = app(clearSkyOn(day))
        app.cities.saveFavorites(listOf(home))
        app.sync()

        val berlin = LatLng(52.517, 13.400)
        val sunrise = LogicData.timeZones.citySunTimes(home, now, berlin)!!.sunrise!!.toEpochMilli()
        val icons = parts().associate { it["from"].int to it["icon"].string }
        assertEquals("☀️", icons[sunrise])
        assertEquals("before it", "🌙", icons.filterKeys { it!! < sunrise }.values.last())
    }

    @Test
    fun `a widget shows the present name of its city as a favorite`() = runTest {
        placeWidgets(7, 8)
        val app = app()
        app.cities.saveFavorites(listOf(tokyo.withLabel("Mama")))
        app.cities.saveWidgetCity(7, tokyo.withLabel("Aunt"))
        app.cities.saveWidgetCity(8, City.Berlin.withLabel("Home"))
        app.sync()
        assertEquals("Mama", written()["city_7"])
        assertEquals("it is no favorite", "Berlin", written()["city_8"])
    }

    @Test
    fun `removed widgets are forgotten`() = runTest {
        placeWidgets(7)
        val app = app()
        app.cities.saveWidgetCity(7, tokyo)
        app.cities.saveWidgetCity(9, City.Berlin)
        WidgetPreferences.edit(context) { with(WidgetPreferences) { putText("city_9", "Berlin") } }
        app.sync()
        assertEquals(mapOf(7 to tokyo), app.cities.loadWidgetCities())
        assertFalse("city_9" in written())
    }

    @Test
    fun `keeps all widget cities when the installed widgets are unknown`() = runTest {
        val withoutManager = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.APPWIDGET_SERVICE) null else super.getSystemService(name)
        }
        val failing = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? =
                if (name == Context.APPWIDGET_SERVICE) throw IllegalStateException("system is dead")
                else super.getSystemService(name)
        }
        for (context in listOf(withoutManager, failing)) {
            val app = app(context = context)
            app.cities.saveWidgetCity(9, City.Berlin)
            app.sync()
            assertEquals(mapOf(9 to City.Berlin), app.cities.loadWidgetCities())
            assertEquals("Berlin", written()["city_9"])
        }
    }

    @Test
    fun `shows the status when a widget city has no weather`() = runTest {
        placeWidgets(7)
        val wttr = FakeWttr(offline = true)
        val app = app(wttr)
        app.cities.saveWidgetCity(7, tokyo)
        app.sync()
        assertEquals(listOf("📡", "", "Connection error"), weather(7))
        assertEquals(now.toEpochMilli(), parts(7).single()["from"].int)
        assertFalse("until" in parts(7).single())

        wttr.offline = false
        wttr.status = 500
        app.sync("de")
        assertEquals(listOf("📡", "", "Wetter nicht verfügbar"), weather(7))
    }

    // Port of "loading status expires quickly so it cannot get stuck".
    @Test
    fun `loading is over after two minutes, in case the app is ended meanwhile`() = runTest {
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        val sync = app.homeWidgetSync.sync(resourcesIn("en"), { it.name }, colors)
        runCurrent()
        val from = now.toEpochMilli()
        assertEquals(
            """[{"from":$from,"until":${from + 120_000},"icon":"🛰️","temperature":"","text":"Loading..."}]""",
            written()["weather"],
        )
        wttr.hold!!.complete(Unit)
        sync.join()
        assertTrue(parts().none { "until" in it })
    }

    @Test
    fun `an edited favorite does not wait for the server`() = runTest {
        placeWidgets(7)
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        app.cities.saveFavorites(listOf(City.Berlin, tokyo))
        app.cities.saveWidgetCity(7, City.Berlin)
        fun sync() = app.homeWidgetSync.sync(resourcesIn("en"), LogicData.placeNames("en")::name, colors)
            .also { runCurrent() }
        val first = sync()
        assertEquals("Berlin", written()["city"])
        assertEquals(listOf("🛰️", "", "Loading..."), weather())

        app.cities.saveFavorites(listOf(tokyo.withLabel("Mama")))
        app.cities.saveWidgetCity(7, tokyo.withLabel("Ex"))
        val second = sync()
        assertEquals("Mama", written()["city"])
        assertEquals("the name of the favorite, not an older one", "Mama", written()["city_7"])
        assertTrue("\"name\":\"Mama\"" in written()["favorites"] as String)

        val names = mutableListOf<Any?>()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { data, key -> if (key == "city") names += data.all[key] }
        WidgetPreferences.of(context).registerOnSharedPreferenceChangeListener(listener)
        wttr.hold!!.complete(Unit)
        first.join()
        second.join()
        assertEquals("Mama", written()["city"])
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), weather())
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), weather(7))
        assertFalse("the first sync does not bring back what it began with", "Berlin" in names)
        assertEquals(listOf("/Berlin", "/Tokyo"), wttr.requests.map { it.path })
    }

    @Test
    fun `of many syncs only the last one is written`() = runTest {
        val app = app()
        app.sync()
        val before = writes()
        val syncs = (1..10).map { number ->
            app.homeWidgetSync.sync(resourcesIn("en"), { "$number" }, colors.copy(primary = number))
        }
        syncs.joinAll()
        assertEquals(1, writes() - before)
        assertEquals("10", written()["city"])
        assertEquals("#0000000a", written()["primaryColor"])
    }

    /** In the Flutter app "a non-downloading sync does not discard an in-flight download". */
    @Test
    fun `another look chosen during a download stays and does not keep the weather away`() = runTest {
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        val sync = app.homeWidgetSync.sync(resourcesIn("en"), { it.name }, colors)
        runCurrent()
        assertEquals(listOf("🛰️", "", "Loading..."), weather())

        app.settings.setWidgetOpacity(0.5)
        app.homeWidgets.updateAppearance(0.5, WidgetLayout.Detailed).join()
        assertEquals("0.5", written()["widgetOpacity"])

        wttr.hold!!.complete(Unit)
        sync.join()
        assertEquals("0.5", written()["widgetOpacity"])
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), weather())
    }

    // While the app is closed

    /** The app is ended and started again by a widget: what was stored is all that is left. */
    private suspend fun AppContainer.refresh(language: String = "en") =
        homeWidgetSync.refreshWeather(resourcesIn(language), LogicData.placeNames(language)::name)

    private val warmer get() = FakeWttr().body.replace("\"temp_C\": \"20\"", "\"temp_C\": \"25\"")

    @Test
    fun `old weather is loaded again without the app, and nothing else is changed`() = runTest {
        placeWidgets(7, 8)
        app().run {
            cities.saveFavorites(listOf(City.Berlin, tokyo.withLabel("Mama")))
            cities.saveWidgetCity(7, tokyo)
            settings.setWidgetOpacity(0.35)
            sync()
        }
        val before = written()
        now += WeatherService.REFRESH_INTERVAL
        val wttr = FakeWttr(body = warmer)
        app(wttr).refresh()
        assertTrue("that of the last hour is new enough", wttr.requests.isEmpty())

        now += Duration.ofHours(3)
        val writes = writes()
        app(wttr).refresh()
        assertEquals(listOf("/Berlin", "/Tokyo"), wttr.requests.map { it.path }.sorted())
        assertEquals("☁️ Cloudy +25°C", weather()[2])
        assertEquals("☁️ Cloudy +25°C", weather(7)[2])
        assertEquals("Mama", written()["city_7"])
        assertEquals(before - "weather" - "weather_7", written() - "weather" - "weather_7")
        assertEquals("they are drawn once", 1, writes() - writes)
        assertTrue("which does not start all over", updates.all { it.getBooleanExtra(WidgetIntents.DRAW_ONLY, false) })
    }

    /** An error would take the place of a forecast that is still right, and drawing it would never end. */
    @Test
    fun `without a connection each city is asked for once, and the widgets stay as they are`() = runTest {
        placeWidgets(7, 8)
        app().run {
            cities.saveWidgetCity(7, tokyo)
            sync()
        }
        val before = written()
        val writes = writes()
        now += Duration.ofHours(5)
        for (wttr in listOf(FakeWttr(offline = true), FakeWttr(status = 500))) {
            app(wttr).refresh()
            assertEquals(listOf("/Berlin", "/Tokyo"), wttr.requests.map { it.path }.sorted())
        }
        assertEquals(before, written())
        assertEquals(writes, writes())
    }

    @Test
    fun `only weather that is seen on the home screen is loaded`() = runTest {
        val wttr = FakeWttr()
        app(wttr).refresh()
        placeWidgets(3, provider = WorldClockListWidgetProvider::class.java)
        app(wttr).refresh()
        assertTrue("there is none in the list", wttr.requests.isEmpty())

        placeWidgets(7)
        app(wttr).run {
            cities.saveWidgetCity(7, tokyo)
            settings.setWidgetLayout(WidgetLayout.Compact).join()
            refresh()
        }
        assertTrue("nor in the compact widget", wttr.requests.isEmpty())
        app(wttr).run {
            settings.setWidgetLayout(WidgetLayout.Detailed).join()
            refresh()
        }
        assertEquals("not that of the first favorite", listOf("/Tokyo"), wttr.requests.map { it.path })
        assertFalse("city" in written())
    }

    @Test
    fun `it comes from the chosen server, in the chosen unit and in the language of the app`() = runTest {
        placeWidgets(7)
        app().run {
            settings.setWttrServer("https://wttr.example.org").join()
            settings.setUseFahrenheit(true).join()
        }
        val wttr = FakeWttr()
        app(wttr).refresh("de")
        assertEquals("https://wttr.example.org/Berlin?format=j1&lang=de", "${wttr.requests.single()}")
        assertEquals(listOf("☁️", "68°", "☁️ Wolkig +68°F"), weather())
    }

    /** Version 1.14 and older stored the weather as a text the widget cannot use any more. */
    @Test
    fun `after an update the widgets get weather without the app being opened`() = runTest {
        placeWidgets(7)
        WidgetPreferences.edit(context) {
            with(WidgetPreferences) {
                putText("city", "Berlin")
                putText("weather", "☀️ Sunny +20°C")
                putText("bgColor", "#ff112233")
            }
        }
        app().refresh()
        assertEquals("☁️ Cloudy +20°C", weather()[2])
        assertEquals("#ff112233", written()["bgColor"])

        // The old version may have loaded it just before, or there is no connection.
        for ((age, wttr) in listOf(Duration.ofMinutes(30) to FakeWttr(), Duration.ofHours(5) to FakeWttr(offline = true))) {
            WidgetPreferences.edit(context) { with(WidgetPreferences) { putText("weather", "☀️ Sunny +20°C") } }
            now += age
            app(wttr).refresh()
            assertEquals("after $age", "☁️ Cloudy +20°C", weather()[2])
            assertEquals(wttr.offline, wttr.requests.isNotEmpty())
        }
    }

    @Test
    fun `a widget only gets weather that is newer than what it has`() = runTest {
        placeWidgets(7, 8)
        app().run {
            cities.saveWidgetCity(7, tokyo)
            sync("en")
            now += Duration.ofDays(1)
            sync("de")
        }
        now += Duration.ofHours(5)
        val before = written()
        // The report in the language of the phone is a day older than the one shown.
        val body = warmer.encodeToByteArray()
        val app = app({ url -> if (url.path == "/Tokyo") throw IOException("lost") else HttpResponse(200, body) })
        app.refresh("en")
        assertEquals("☁️ Cloudy +25°C", weather()[2])
        assertEquals(before["weather_7"], written()["weather_7"])
    }

    /** The language of the app was changed and changed back, and the app ended before the weather was there. */
    @Test
    fun `a widget that still says that it is loading gets the weather that is there`() = runTest {
        placeWidgets(7)
        app().sync()
        now += Duration.ofMinutes(10)
        val slow = FakeWttr().apply { hold = CompletableDeferred() }
        app(slow).homeWidgetSync.sync(resourcesIn("de"), LogicData.placeNames("de")::name, colors)
        runCurrent()
        assertEquals("🛰️", weather()[0])

        now += Duration.ofMinutes(10)
        val wttr = FakeWttr()
        app(wttr).refresh()
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), weather())
        assertTrue("it is new enough", wttr.requests.isEmpty())
    }

    @Test
    fun `a new widget gets the weather that another one of the same city has already`() = runTest {
        placeWidgets(7)
        val wttr = FakeWttr()
        app(wttr).cities.saveWidgetCity(7, City.Berlin)
        app(wttr).refresh()
        assertFalse("weather" in written())
        placeWidgets(8)
        app(wttr).refresh()
        assertEquals(weather(7), weather())
        assertEquals(1, wttr.requests.size)
    }

    @Test
    fun `weather from the future is replaced, after the clock was set back`() = runTest {
        placeWidgets(7)
        app().refresh()
        now -= Duration.ofDays(1)
        app(FakeWttr(body = warmer)).refresh()
        assertEquals("☁️ Cloudy +25°C", weather()[2])
    }

    @Test
    fun `a city changed during the download does not get the weather of the one before`() = runTest {
        placeWidgets(7)
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        app.cities.saveWidgetCity(7, tokyo)
        val refresh = launch { app.refresh() }
        runCurrent()
        app.cities.saveWidgetCity(7, City.Berlin)
        wttr.hold!!.complete(Unit)
        refresh.join()
        assertEquals("the next update loads it", emptyMap<String, Any?>(), written())
    }

    /** Android restores the data of the app first; only then the launcher tells the widgets their new IDs. */
    @Test
    fun `the cities of widgets that are not there yet are kept`() = runTest {
        placeWidgets(20)
        val app = app()
        app.cities.saveWidgetCity(7, tokyo)
        app.refresh()
        assertEquals(mapOf(7 to tokyo), app.cities.loadWidgetCities())
        assertEquals("Berlin", written()["city"])
    }

    @Test
    fun `a sync of the app that runs meanwhile is not disturbed`() = runTest {
        placeWidgets(7)
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        val sync = app.homeWidgetSync.sync(resourcesIn("en"), { "app" }, colors)
        val refresh = launch { app.homeWidgetSync.refreshWeather(resourcesIn("en")) { "widget" } }
        runCurrent()
        assertEquals("Loading...", weather()[2])
        wttr.hold!!.complete(Unit)
        sync.join()
        refresh.join()
        assertEquals("both wait for the same answer", 1, wttr.requests.size)
        assertEquals("☁️ Cloudy +20°C", weather()[2])
        assertEquals("#ff445566", written()["primaryColor"])
    }

    @Test
    fun `an error while the app is closed is only logged`() = runTest {
        placeWidgets(7)
        app().homeWidgetSync.refreshWeather(resourcesIn("en")) { error("no name") }
        assertTrue(written().isEmpty())
    }

    // Beyond the Dart tests

    @Test
    fun `weather is asked for in the language of the app`() = runTest {
        val wttr = FakeWttr()
        app(wttr).sync("de")
        assertEquals("format=j1&lang=de", wttr.requests.single().query)
        assertEquals("☁️ Wolkig +20°C", weather()[2])
    }

    @Test
    fun `one slow or broken city does not keep the others from being asked`() = runTest {
        placeWidgets(7)
        val asked = mutableListOf<String>()
        val answer = CompletableDeferred<Unit>()
        val body = FakeWttr().body.encodeToByteArray()
        val app = app({ url ->
            asked += url.path
            answer.await()
            if (url.path == "/Tokyo") throw IOException("lost") else HttpResponse(200, body)
        })
        app.cities.saveWidgetCity(7, tokyo)
        val sync = app.homeWidgetSync.sync(resourcesIn("en"), { it.name }, colors)
        runCurrent()
        assertEquals(listOf("/Berlin", "/Tokyo"), asked)
        answer.complete(Unit)
        sync.join()
        assertEquals("☁️ Cloudy +20°C", weather()[2])
        assertEquals("Connection error", weather(7)[2])
    }

    @Test
    fun `the weather comes in the language and the unit of the latest sync`() = runTest {
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        val first = app.homeWidgetSync.sync(resourcesIn("de"), { "first" }, colors)
        runCurrent()
        assertEquals("first", written()["city"])
        assertEquals(listOf("🛰️", "", "Lädt..."), weather())
        assertEquals("#ff445566", written()["primaryColor"])
        val second = app.homeWidgetSync.sync(resourcesIn("en"), { "second" }, colors.copy(primary = 0))
        app.settings.setUseFahrenheit(true)
        runCurrent()
        assertEquals("second", written()["city"])
        assertEquals(listOf("🛰️", "", "Loading..."), weather())

        wttr.hold!!.complete(Unit)
        first.join()
        second.join()
        assertEquals("second", written()["city"])
        assertEquals("☁️ Cloudy +68°F", weather()[2])
        assertEquals("#00000000", written()["primaryColor"])
        assertEquals("#ff112233", written()["bgColor"])
        assertEquals("#01020304", written()["secondaryColor"])
    }

    @Test
    fun `old weather is shown until the new one is there`() = runTest {
        val wttr = FakeWttr()
        val app = app(wttr)
        app.sync()
        now += Duration.ofMinutes(15)
        wttr.body = wttr.body.replace("\"temp_C\": \"20\"", "\"temp_C\": \"9\"")
        wttr.hold = CompletableDeferred()
        val before = writes()
        val sync = app.homeWidgetSync.sync(resourcesIn("en"), { it.name }, colors)
        runCurrent()
        assertEquals("☁️ Cloudy +20°C", weather()[2])
        wttr.hold!!.complete(Unit)
        sync.join()
        assertEquals("☁️ Cloudy +9°C", weather()[2])
        assertEquals("before the download and after it", 2, writes() - before)

        app.sync()
        assertEquals("recent weather is not downloaded again", 3, writes() - before)
        assertEquals(2, wttr.requests.size)
    }

    // stopLoading

    @Test
    fun `a widget nobody waits for says no longer that it is loading, but still gets its weather`() = runTest {
        placeWidgets(7)
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        app.homeWidgetSync.stopLoading().join()
        assertTrue("there is nothing to write yet", written().isEmpty())
        app.cities.saveWidgetCity(7, tokyo)
        val sync = app.homeWidgetSync.sync(resourcesIn("en"), { it.name }, colors)
        runCurrent()
        assertEquals("Loading...", weather(7)[2])

        app.homeWidgetSync.stopLoading().join()
        assertEquals("[]", written()["weather_7"])
        assertEquals("Tokyo", written()["city_7"])
        wttr.hold!!.complete(Unit)
        sync.join()
        assertEquals("☁️ Cloudy +20°C", weather(7)[2])
        assertEquals("☁️ Cloudy +20°C", weather()[2])
    }

    @Test
    fun `old weather and errors stay when nobody waits any longer`() = runTest {
        placeWidgets(7)
        val wttr = FakeWttr()
        val app = app(wttr)
        app.sync()
        now += Duration.ofHours(1)
        app.cities.saveWidgetCity(7, tokyo)
        wttr.hold = CompletableDeferred()
        val sync = app.homeWidgetSync.sync(resourcesIn("en"), { it.name }, colors)
        runCurrent()
        app.homeWidgetSync.stopLoading().join()
        assertEquals("☁️ Cloudy +20°C", weather()[2])
        assertEquals("[]", written()["weather_7"])

        wttr.offline = true
        wttr.hold!!.complete(Unit)
        sync.join()
        assertEquals("☁️ Cloudy +20°C", weather()[2])
        assertEquals(listOf("📡", "", "Connection error"), weather(7))
    }

    @Test
    fun `an error is only logged and does not stop later syncs`() = runTest {
        val wttr = FakeWttr()
        val app = app(wttr)
        app.homeWidgetSync.sync(resourcesIn("en"), { error("no name") }, colors).join()
        assertTrue(written().isEmpty())
        assertTrue(wttr.requests.isEmpty())

        fun nameBeforeDownload(city: City) = if (wttr.requests.isEmpty()) city.name else error("no name")
        app.homeWidgetSync.sync(resourcesIn("en"), ::nameBeforeDownload, colors).join()
        assertEquals("Berlin", written()["city"])
        assertEquals("Loading...", weather()[2])

        app.sync()
        assertEquals("☁️ Cloudy +20°C", weather()[2])
    }

    @Test
    fun `single settings reach the widgets at once`() = runTest {
        val app = app()
        app.homeWidgets.updateTimeFormat(use24Hour = false).join()
        assertEquals(mapOf("use24hr" to false), written())
        assertEquals(bothKinds, updates.map { it.component!!.className })
        app.homeWidgets.updateAppearance(1.0, WidgetLayout.Detailed).join()
        assertEquals(mapOf("use24hr" to false, "widgetOpacity" to "1.0", "widgetLayout" to "detailed"), written())
        assertEquals(bothKinds + bothKinds, updates.map { it.component!!.className })
    }

    @Test
    fun `each change is written and drawn before the next one is written`() = runTest {
        val app = app()
        val drawnBefore = mutableListOf<Int>()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "use24hr") drawnBefore += updates.size
        }
        val preferences = WidgetPreferences.of(context)
        preferences.registerOnSharedPreferenceChangeListener(listener)
        listOf(false, true).map { app.homeWidgets.updateTimeFormat(it) }.joinAll()
        preferences.unregisterOnSharedPreferenceChangeListener(listener)
        assertEquals(listOf(0, bothKinds.size), drawnBefore)
    }

    @Test
    fun `forgets an own city whose JSON is broken without losing the first favorite`() = runTest {
        placeWidgets(7)
        store.values["flutter.widgetCities"] = JsonObject(mapOf("7" to JsonPrimitive(1))).toString()
        app().sync()
        assertEquals("Berlin", written()["city"])
        assertFalse("city_7" in written())
    }
}
