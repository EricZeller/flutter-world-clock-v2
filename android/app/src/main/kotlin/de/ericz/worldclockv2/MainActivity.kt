package de.ericz.worldclockv2

import android.content.Intent
import android.os.Bundle
import es.antonborri.home_widget.HomeWidgetLaunchIntent
import io.flutter.embedding.android.FlutterActivity

class MainActivity: FlutterActivity() {
    /**
     * Android recreates this activity with the intent it was started with. A
     * tap on a widget counts only once, so the app then opens the city shown
     * last instead of the one tapped back then.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        val isRecreated = savedInstanceState != null ||
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (isRecreated && intent.action == HomeWidgetLaunchIntent.HOME_WIDGET_LAUNCH_ACTION) {
            intent = Intent(Intent.ACTION_MAIN)
        }
        super.onCreate(savedInstanceState)
    }

    /**
     * When Android has ended the app in the background, a tap on a widget
     * recreates this activity with its old intent and delivers the new one
     * before the app listens for taps. HomeWidgetService.launchCity then
     * finds it here.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}
