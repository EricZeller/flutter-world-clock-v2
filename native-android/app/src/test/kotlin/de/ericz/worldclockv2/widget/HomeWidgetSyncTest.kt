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
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockListWidgetProvider
import de.ericz.worldclockv2.WorldClockWidgetProvider
import de.ericz.worldclockv2.data.HttpClient
import de.ericz.worldclockv2.data.HttpResponse
import de.ericz.worldclockv2.data.WidgetLayout
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.DataReference
import de.ericz.worldclockv2.testing.FakePreferences
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.resourcesIn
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

    private suspend fun AppContainer.sync(language: String = "en", download: Boolean = true) =
        homeWidgetSync.sync(resourcesIn(language), LogicData.placeNames(language)::name, colors, download).join()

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
        assertEquals(bothKinds, updates.map { it.component!!.className })
        assertEquals(
            listOf(listOf(3), listOf(4)),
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
            """[{"name":"Mama","timeZone":"Asia/Tokyo"},{"name":"Berlin","timeZone":"Europe/Berlin"},""" +
                zones.take(3).joinToString(",") { """{"name":"$it","timeZone":"$it"}""" } + "]",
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

        fun from(index: Int) = Instant.ofEpochMilli(parts()[index]["from"].int!!)
        assertEquals(fetchedAt, from(0))
        assertEquals("the forecast for 15:00 counts from 13:30", fetchedAt.plusSeconds(90 * 60), from(1))
        for (index in 2..parts().lastIndex) {
            assertEquals(Duration.ofHours(3), Duration.between(from(index - 1), from(index)))
        }
        assertEquals("now, 15, 18 and 21 o'clock, and the next two days", 1 + 3 + 2 * 8, parts().size)
        assertEquals("clear at midnight", "🌙", parts()[12]["icon"].string)
        assertEquals("🌙 Clear +15°C", parts()[12]["text"].string)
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
        assertEquals(listOf("🛜", "", "🛜 Connection error"), weather(7))
        assertEquals(now.toEpochMilli(), parts(7).single()["from"].int)

        wttr.offline = false
        wttr.status = 500
        app.sync("de")
        assertEquals(listOf("🛜", "", resourcesIn("de").getString(R.string.api_error)), weather(7))
    }

    // Beyond the Dart tests

    @Test
    fun `without a download only cached weather is used`() = runTest {
        val wttr = FakeWttr()
        val app = app(wttr)
        app.sync(download = false)
        assertEquals(listOf("🛰️", "", "🛰️ Loading..."), weather())
        assertTrue(wttr.requests.isEmpty())

        app.sync()
        now += Duration.ofDays(1)
        app.sync(download = false)
        assertEquals(listOf("☁️", "20°", "☁️ Cloudy +20°C"), weather())
        assertEquals(1, wttr.requests.size)
    }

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
        assertEquals("🛜 Connection error", weather(7)[2])
    }

    @Test
    fun `syncs run one after another with the settings of their time`() = runTest {
        val wttr = FakeWttr().apply { hold = CompletableDeferred() }
        val app = app(wttr)
        val first = app.homeWidgetSync.sync(resourcesIn("de"), { "first" }, colors)
        val second = app.homeWidgetSync.sync(resourcesIn("en"), { "second" }, colors.copy(primary = 0))
        runCurrent()
        assertEquals("the second waits", 1, wttr.requests.size)
        app.settings.setUseFahrenheit(true)
        wttr.hold!!.complete(Unit)
        first.join()
        assertEquals("first", written()["city"])
        assertEquals("68°", weather()[1])
        assertEquals("#ff445566", written()["primaryColor"])
        second.join()
        assertEquals("second", written()["city"])
        assertEquals("☁️ Cloudy +68°F", weather()[2])
        assertEquals("#00000000", written()["primaryColor"])
        assertEquals("#ff112233", written()["bgColor"])
        assertEquals("#01020304", written()["secondaryColor"])
    }

    @Test
    fun `an error is only logged and does not stop later syncs`() = runTest {
        val app = app()
        app.homeWidgetSync.sync(resourcesIn("en"), { error("no name") }, colors).join()
        assertTrue(written().isEmpty())
        app.sync()
        assertEquals("Berlin", written()["city"])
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
