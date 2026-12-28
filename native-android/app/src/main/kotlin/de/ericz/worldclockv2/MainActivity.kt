package de.ericz.worldclockv2

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import de.ericz.worldclockv2.widget.WidgetIntents
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val container get() = (application as WorldClockApplication).container
    private val taps = MutableStateFlow<Uri?>(null)

    /**
     * Android recreates this activity with the intent it was started with. A
     * tap on a widget counts only once, so the app then opens the city shown
     * last instead of the one tapped back then.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.NormalTheme)
        val isRecreated = savedInstanceState != null ||
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (isRecreated && WidgetIntents.tappedUri(intent) != null) intent = Intent(Intent.ACTION_MAIN)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        taps.value = WidgetIntents.tappedUri(intent)
        val configured = WidgetIntents.configuredWidgetId(intent)
        if (configured != null) setResult(RESULT_CANCELED)
        setContent {
            val settings by container.settings.settings.collectAsState()
            val tap by taps.collectAsState()
            val text by produceState("", tap) {
                value = container.cities.loadFavorites().joinToString("\n") { "${it.label ?: it.name} ${it.timeZone}" } +
                    "\n\ncustom: " + container.cities.loadCustomCities() +
                    "\n\nwidgets: " + container.cities.loadWidgetCities() +
                    "\n\ntap: $tap -> " + tap?.let { container.homeWidgets.cityOfTap(it, container.cities) }
            }
            Column(Modifier.safeDrawingPadding()) {
                Text(text)
                Text("$settings")
                Text("configure $configured")
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        WidgetIntents.tappedUri(intent)?.let { taps.value = it }
    }
}
