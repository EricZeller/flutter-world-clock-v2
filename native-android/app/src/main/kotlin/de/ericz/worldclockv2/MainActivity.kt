package de.ericz.worldclockv2

import android.app.ActivityManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.ericz.worldclockv2.ui.WorldClockApp
import de.ericz.worldclockv2.ui.theme.keepFocusFromFields
import de.ericz.worldclockv2.widget.WidgetIntents
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The only activity. It handles changes of the configuration itself, so what
 * the user is doing survives them. Its name must stay: placed home screen
 * widgets and shortcuts open it.
 */
class MainActivity : ComponentActivity() {
    /** What the home screen widget opens that was tapped, until the app shows it. */
    private val taps = MutableStateFlow<Uri?>(null)

    /** While Android backs up the app, its process has no [WorldClockApplication]. */
    private val container by lazy {
        (application as? WorldClockApplication)?.container ?: AppContainer(applicationContext)
    }

    /**
     * Android recreates this activity with the intent it was started with. A
     * tap on a widget counts only once, so the app then opens the city shown
     * last instead of the one tapped back then.
     *
     * If a widget started the app, the launcher does not recognize it below a
     * web page or a file dialog and starts it again on top. That one ends at
     * once, which shows the app as it was: each instance has its own lists of
     * cities, and the first would overwrite what the second one stored.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.NormalTheme)
        val isRecreated = savedInstanceState != null ||
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (isRecreated && WidgetIntents.tappedUri(intent) != null) intent = Intent(Intent.ACTION_MAIN)
        super.onCreate(savedInstanceState)
        if (!isTaskRoot && intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            finish()
            return
        }
        drawBehindSystemBars()
        // The list of recent apps has always used this name, the launcher the full one.
        @Suppress("DEPRECATION")
        setTaskDescription(ActivityManager.TaskDescription("World clock"))

        window.keepFocusFromFields()

        taps.value = WidgetIntents.tappedUri(intent)
        val configuredWidgetId = WidgetIntents.configuredWidgetId(intent)
        // Leaving without a choice must not add the widget.
        if (configuredWidgetId != null) setResult(RESULT_CANCELED)
        setContent {
            WorldClockApp(
                container = container,
                taps = taps,
                configuredWidgetId = configuredWidgetId,
                onWidgetConfigured = {
                    setResult(RESULT_OK, WidgetIntents.configurationResult(configuredWidgetId))
                    finish()
                },
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        WidgetIntents.tappedUri(intent)?.let { taps.value = it }
    }

    /**
     * Before Android 15 the navigation bar stays black, as it always was in
     * this app; from then on Android makes it transparent and keeps its
     * buttons readable. The theme sets the icons of the status bar.
     */
    private fun drawBehindSystemBars() {
        // Without it Android paints both bars black, whatever their color.
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        val isTransparent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        enableEdgeToEdge(
            navigationBarStyle = if (isTransparent) {
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
            } else {
                SystemBarStyle.dark(Color.BLACK)
            },
        )
    }
}
