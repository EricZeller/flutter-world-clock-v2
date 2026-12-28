package de.ericz.worldclockv2.widget

import android.app.ActivityOptions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import de.ericz.worldclockv2.MainActivity

/**
 * The intents of the home screen widgets. Action and data are those of the
 * Flutter plugin `home_widget`, so widgets that were placed by an older
 * version of the app keep working.
 */
object WidgetIntents {
    const val LAUNCH_ACTION = "es.antonborri.home_widget.action.LAUNCH"

    /**
     * Marks the updates that the app itself asks for, to have the widgets drawn anew with what is stored. At
     * all others, which come from Android, they also look for new weather.
     */
    const val DRAW_ONLY = "de.ericz.worldclockv2.DRAW_ONLY"

    /**
     * Android keeps the flags of an intent that is there already. Those of
     * widgets drawn by the Flutter app have the code 0, and other flags.
     */
    private const val LAUNCH_REQUEST = 1

    /** Opens the city of the widget: its own, or like the widget the first favorite. */
    fun widgetUri(widgetId: Int): Uri = Uri.parse("worldclock://widget/$widgetId")

    /** Opens the city with this [id], see `City.id`, also if it is no favorite any more. */
    fun cityUri(id: String): Uri =
        Uri.Builder().scheme("worldclock").authority("city").appendQueryParameter("id", id).build()

    /** Opens the favorite at [index], counted from 0. */
    fun favoriteUri(index: Int): Uri = Uri.parse("worldclock://favorite/$index")

    /**
     * Opens the city of [uri] in the app. The flags close what the app has on
     * top of itself, such as a web page or the file dialog: a second instance
     * of the app above it would overwrite the favorites of the first.
     */
    fun launch(context: Context, uri: Uri): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(LAUNCH_ACTION)
            .setData(uri)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return PendingIntent.getActivity(context, LAUNCH_REQUEST, intent, flags)
        }
        val options = ActivityOptions.makeBasic()
        @Suppress("DEPRECATION")
        val allowed = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            options.pendingIntentCreatorBackgroundActivityStartMode = allowed
        } else {
            options.pendingIntentBackgroundActivityStartMode = allowed
        }
        return PendingIntent.getActivity(context, LAUNCH_REQUEST, intent, flags, options.toBundle())
    }

    /**
     * What the widget that was tapped opens, or `null` if [intent] is no tap.
     * One without data opens the first favorite.
     */
    fun tappedUri(intent: Intent?): Uri? =
        intent?.takeIf { it.action == LAUNCH_ACTION }?.let { it.data ?: Uri.EMPTY }

    /** The widget whose city is to be chosen, if Android opened the app for that. */
    fun configuredWidgetId(intent: Intent?): Int? =
        intent?.takeIf { it.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE }
            ?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }

    /** Tells the launcher that the city of the widget was chosen. */
    fun configurationResult(widgetId: Int?): Intent =
        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
}
