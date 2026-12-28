package de.ericz.worldclockv2

import android.app.Application
import android.content.Context
import de.ericz.worldclockv2.data.CityRepository
import de.ericz.worldclockv2.data.FlutterPreferences
import de.ericz.worldclockv2.data.SettingsStore
import de.ericz.worldclockv2.time.TimeZones
import de.ericz.worldclockv2.widget.HomeWidgetService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

class WorldClockApplication : Application() {
    val container by lazy { AppContainer(this) }
}

/** The services of the app, one of each for the whole process. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Runs one task after another, so values are stored in the order they were changed. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val storage = Dispatchers.IO.limitedParallelism(1)

    private val preferences = FlutterPreferences(context)
    val timeZones by lazy { TimeZones.load(context.assets) }
    val settings = SettingsStore(preferences, scope, storage)
    val cities = CityRepository(preferences, storage, context.assets)
    val homeWidgets = HomeWidgetService(context, scope, storage)
}
