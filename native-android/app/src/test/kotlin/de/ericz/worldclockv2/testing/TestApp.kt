package de.ericz.worldclockv2.testing

import android.appwidget.AppWidgetManager
import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import de.ericz.worldclockv2.AppContainer
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockWidgetProvider
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.wallClock
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.shell.LocalModals
import de.ericz.worldclockv2.ui.shell.Modals
import de.ericz.worldclockv2.ui.theme.WorldClockTheme
import de.ericz.worldclockv2.widget.WidgetPreferences
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.JsonArray
import org.robolectric.Shadows.shadowOf

val tokyo = City(
    name = "Tokyo",
    country = "Japan",
    timeZone = "Asia/Tokyo",
    flag = "jp.webp",
    utc = "+09:00",
    weatherZone = "Tokyo",
)
val newYork = City(
    name = "New York",
    country = "United States",
    timeZone = "America/New_York",
    flag = "us.webp",
    utc = "-04:00",
    weatherZone = "New York",
)

/**
 * The services of the app for one test: a small list of cities, a server and
 * preferences in memory, and the virtual time of the test. [preferences] are
 * the values as the app stores them, by [FlutterPreferences] key without
 * prefix; see [favorites] for the cities. Everything is read and written at
 * once, or with [hasSlowStorage] in a moment in which others go on, as on a
 * device.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class TestApp(
    test: AndroidComposeUiTest<ComponentActivity>,
    cities: List<City> = listOf(City.Berlin, tokyo),
    countryZones: String = "{}",
    val wttr: FakeWttr = FakeWttr(),
    preferences: Map<String, Any> = emptyMap(),
    private val start: Instant = Instant.parse("2026-10-03T10:20:30Z"),
    hasSlowStorage: Boolean = false,
) {
    private val scheduler = test.mainClock.scheduler
    private val dispatcher = UnconfinedTestDispatcher(scheduler)
    private val storage = if (hasSlowStorage) StandardTestDispatcher(scheduler) else dispatcher
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Moves along with the clock of the test, plus what is set here. */
    var elapsedMillis = 0L
    val now: Instant get() = start.plusMillis(scheduler.currentTime + elapsedMillis)

    val stored = FakePreferences(
        *preferences.map { (key, value) -> FlutterPreferences.PREFIX + key to value }.toTypedArray(),
    )
    val container = AppContainer(
        context = context,
        http = wttr,
        clock = { now },
        computation = dispatcher,
        readAsset = { path ->
            when (path) {
                CityRepository.CITIES_ASSET -> JsonArray(cities.map(City::toJson)).toString()
                CityRepository.COUNTRY_ZONES_ASSET -> countryZones
                else -> context.assets.open(path).bufferedReader().use { it.readText() }
            }
        },
        preferences = stored,
        scope = CoroutineScope(SupervisorJob() + dispatcher),
        storage = storage,
        files = storage,
    )
    val widgets = WidgetRecorder(context)
    val modals = Modals()

    /** What a tapped home screen widget opens. */
    val taps = MutableStateFlow<Uri?>(null)

    /**
     * The size of the window, the screen's own by default. A test that changes
     * it has to set it before the content, which otherwise starts anew. If it
     * is larger than the screen, the app has a lower density than the test,
     * whose fingers then move further than their dp say.
     */
    var size by mutableStateOf<DpSize?>(null)

    /** The system bars, cutouts and the keyboard in pixels. */
    var insets by mutableStateOf<WindowInsetsCompat?>(null)

    /** Changes what is stored behind the back of the app. */
    fun store(change: suspend CityRepository.() -> Unit) {
        CoroutineScope(dispatcher).launch { container.cities.change() }
    }

    /** The activity around the app, to leave the app and return to it. */
    val lifecycleOwner = TestLifecycleOwner()

    /** Another app or the launcher comes to the front. */
    fun leave() {
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.CREATED
    }

    fun comeBack() {
        lifecycleOwner.lifecycle.currentState = Lifecycle.State.RESUMED
    }

    init {
        // A server answers with the weather from today on.
        if (wttr.today == null) {
            wttr.today = container.timeZones.wallClock("Europe/Berlin", start).toLocalDate()
        }
    }
}

class TestLifecycleOwner : LifecycleOwner {
    override val lifecycle = LifecycleRegistry(this).apply { currentState = Lifecycle.State.RESUMED }
}

/** The preferences of a user with these favorites who saw the one at [index] last. */
fun favorites(vararg cities: City, index: Int = 0): Map<String, Any> = mapOf(
    CityRepository.FAVORITES to JsonArray(cities.map(City::toJson)).toString(),
    CityRepository.CURRENT_INDEX to index.toLong(),
)

fun keyboard(height: Int, statusBar: Int = 0, navigationBar: Int = 0): WindowInsetsCompat =
    WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, statusBar, 0, 0))
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navigationBar))
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
        .setVisible(WindowInsetsCompat.Type.ime(), height > 0)
        .build()

/** Shows [content] with everything the pages of [app] get from the app around them. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.setAppContent(app: TestApp, content: @Composable () -> Unit) {
    setContent {
        WithDevice(app) {
            val language = stringResource(R.string.language)
            CompositionLocalProvider(
                LocalAppContainer provides app.container,
                LocalPlaceNames provides app.container.placeNames(language),
                LocalModals provides app.modals,
            ) {
                WorldClockTheme(currentSettings()) { Box { content() } }
            }
        }
    }
}

@OptIn(ExperimentalTestApi::class)
@Composable
fun WithDevice(app: TestApp, content: @Composable () -> Unit) {
    val none = DeviceConfigurationOverride { it() }
    val size = app.size?.let { DeviceConfigurationOverride.WindowSize(it) } ?: none
    val insets = app.insets?.let { DeviceConfigurationOverride.WindowInsets(it) } ?: none
    // The other way round the insets would bring the size of the screen back.
    DeviceConfigurationOverride(insets then size) {
        CompositionLocalProvider(LocalLifecycleOwner provides app.lifecycleOwner, content = content)
    }
}

/** What the app wrote for the home screen widgets. */
class WidgetRecorder(private val context: Context) {
    /** The latest value per key, i.e. what the widgets display. */
    val current: Map<String, *> get() = WidgetPreferences.of(context).all.filterKeys { "home_widget" !in it }

    /** How often the widgets were redrawn. */
    val updates: Int
        get() = shadowOf(context as android.app.Application).broadcastIntents.count {
            it.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE &&
                it.component?.className == WorldClockWidgetProvider::class.java.name
        }

    /** Puts a widget for one city on the home screen and returns its ID. */
    fun place(provider: Class<out android.appwidget.AppWidgetProvider> = WorldClockWidgetProvider::class.java): Int =
        shadowOf(AppWidgetManager.getInstance(context)).createWidget(provider, R.layout.world_clock_widget)
}
