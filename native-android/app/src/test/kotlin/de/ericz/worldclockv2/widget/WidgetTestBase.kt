package de.ericz.worldclockv2.widget

import android.app.AlarmManager
import android.app.Application
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuffColorFilter
import android.view.View
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.data.FlutterPreferences
import org.robolectric.Shadows.shadowOf

/** Places widgets of one [provider] and looks at what they draw. */
abstract class WidgetTestBase(private val provider: Class<out AppWidgetProvider>) {
    protected val context: Application = ApplicationProvider.getApplicationContext()
    protected val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    protected val alarms = shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)

    /** What the app wrote for the widgets. */
    protected val data: SharedPreferences =
        context.getSharedPreferences("HomeWidgetPreferences", Context.MODE_PRIVATE)

    /** The preferences of the app itself. */
    protected val appData: SharedPreferences =
        context.getSharedPreferences(FlutterPreferences.FILE, Context.MODE_PRIVATE)

    protected fun write(vararg values: Pair<String, Any?>) {
        val editor = data.edit()
        for ((key, value) in values) {
            when (value) {
                null -> editor.remove(key)
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Float -> editor.putFloat(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                else -> error("no preference: $value")
            }
        }
        editor.commit()
    }

    protected fun place(vararg ids: Int) {
        for (id in ids) shadowOf(manager).bindAppWidgetId(id, ComponentName(context, provider))
    }

    /** Removes the widget with this [id], as Android does: first from its list, then it tells the provider. */
    protected fun remove(id: Int) {
        // That it belongs to none cannot be said here.
        shadowOf(manager).bindAppWidgetId(id, ComponentName(context, "removed"))
        send(AppWidgetManager.ACTION_APPWIDGET_DELETED) { putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id) }
    }

    /** Sends [action] as Android does. */
    protected fun send(action: String, extras: Intent.() -> Unit = {}) =
        provider.getDeclaredConstructor().newInstance().onReceive(context, Intent(action).apply(extras))

    protected fun update(vararg ids: Int) =
        send(AppWidgetManager.ACTION_APPWIDGET_UPDATE) { putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids) }

    /** The widget as the launcher shows it after an update. */
    protected fun draw(id: Int = 7): View {
        if (id !in manager.getAppWidgetIds(ComponentName(context, provider))) place(id)
        update(id)
        return shadowOf(manager).getViewFor(id)
    }

    protected fun <T : View> View.find(id: Int): T = checkNotNull(findViewById(id)) { "no such view" }

    /** The color and the alpha of the background. */
    protected fun View.background(): Pair<String, Int> {
        val image = find<ImageView>(R.id.widget_background_view)
        return hex(shadowOf(image.colorFilter as PorterDuffColorFilter).color) to image.imageAlpha
    }

    /** The color of the letters in the picture of a name, apart from their smooth edges. */
    protected fun Bitmap.colorOfLetters(): Int {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return pixels.filter { Color.alpha(it) == 255 }.groupingBy { it }.eachCount().maxBy { it.value }.key
    }

    protected fun hex(color: Int): String = "#%08x".format(color)

    /** The intent that a tap on this view starts. */
    protected fun View.tap(): Intent {
        performClick()
        val app = shadowOf(this@WidgetTestBase.context)
        return checkNotNull(app.nextStartedActivity) { "the tap started nothing" }
    }
}
