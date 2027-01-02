package de.ericz.worldclockv2

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What Android reads of the app without running it is that of the Flutter app, so an update changes
 * nothing about the widgets and icons on the home screen.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FlutterResourcesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val packages = context.packageManager
    private val flutter = repositoryFile("android/app/src/main")
    private val native = repositoryFile("native-android/app/src/main")

    @Test
    fun `layouts and descriptions of the widgets, icons and fonts are the files of the Flutter app`() {
        val resources = flutter.resolve("res")
        val leftOut = setOf(
            // The texts are resources of their own here, see below and TextResourcesTest.
            "strings.xml",
            // About the layouts that come with the plugin home_widget.
            "glance_discard.xml",
            // Nothing uses these, not even in the Flutter app.
            "widget_background_white.xml", "pacifico_family.xml", "red_hat_display_family.xml",
        )
        val files = resources.walk().filter { it.isFile && !it.isHidden && it.name !in leftOut }
            .map { it.relativeTo(resources) }.toList()
        val names = files.map(File::invariantSeparatorsPath)
        for (widget in listOf("world_clock_widget", "world_clock_list_widget")) {
            val own = listOf("layout/$widget.xml", "layout/${widget}_preview.xml", "xml/${widget}_info.xml")
            assertTrue(widget, names.containsAll(own))
        }
        val changed = files.filterNot { file ->
            val copy = native.resolve("res").resolve(file)
            copy.isFile && copy.readBytes().contentEquals(resources.resolve(file).readBytes())
        }
        val info = File("xml/world_clock_widget_info.xml")
        val splashes = listOf(File("values-v31/styles.xml"), File("values-night-v31/styles.xml"))
        assertEquals((splashes + info).toSet(), changed.toSet())
        // The Flutter app needs a second activity to choose the city of a widget, as one that is open
        // already would not notice.
        assertEquals(
            resources.resolve(info).readText()
                .replace("worldclockv2.WidgetConfigureActivity", "worldclockv2.MainActivity"),
            native.resolve("res").resolve(info).readText(),
        )
        // The splash has the colors of the app here, see SplashTest.
        val ofSplash = Regex("windowSplashScreen|splashContent|windowLightStatusBar")
        for (file in splashes) {
            fun rest(folder: File) = folder.resolve(file).readLines().filterNot(ofSplash::containsMatchIn)
            assertEquals("$file", rest(resources), rest(native.resolve("res")))
        }
    }

    @Test
    fun `the launcher describes the widgets with the texts of the Flutter app in every language`() {
        val widgetText = Regex("""<string name="(widget_\w+)">(.*)</string>""")
        fun textsIn(file: File) =
            widgetText.findAll(file.readText()).associate { it.groupValues[1] to it.groupValues[2] }
        for (language in LogicData.languages) {
            val folder = if (language == "en") "res/values" else "res/values-$language"
            val texts = textsIn(flutter.resolve("$folder/strings.xml"))
            assertEquals(setOf("widget_description", "widget_list_name", "widget_list_description"), texts.keys)
            assertEquals(language, texts, textsIn(native.resolve("$folder/widget_strings.xml")))
        }
    }

    @Test
    fun `launchers and placed widgets find the classes they know`() {
        val widgets = mapOf(
            "de.ericz.worldclockv2.WorldClockWidgetProvider" to R.xml.world_clock_widget_info,
            "de.ericz.worldclockv2.WorldClockListWidgetProvider" to R.xml.world_clock_list_widget_info,
        )
        val actions = listOf(AppWidgetManager.ACTION_APPWIDGET_UPDATE, "es.antonborri.home_widget.action.UPDATE")
        for (action in actions) {
            val receivers = packages.queryBroadcastReceivers(Intent(action).setPackage(context.packageName), 0)
            assertEquals(action, widgets.keys, receivers.map { it.activityInfo.name }.toSet())
        }
        for ((name, description) in widgets) {
            val receiver = packages.getReceiverInfo(ComponentName(context, name), PackageManager.GET_META_DATA)
            assertTrue(name, receiver.exported)
            assertEquals(name, description, receiver.metaData.getInt(AppWidgetManager.META_DATA_APPWIDGET_PROVIDER))
            val label = if ("List" in name) R.string.widget_list_name else 0
            assertEquals("$name: the other one is called like the app", label, receiver.labelRes)
        }
        val launcher = packages.getLaunchIntentForPackage(context.packageName)!!
        assertEquals("de.ericz.worldclockv2.MainActivity", launcher.component!!.className)
    }

    @Test
    fun `a tap reuses the activity on top, and choosing a city stays with the launcher`() {
        val activity = packages.getActivityInfo(ComponentName(context, MainActivity::class.java), 0)
        assertTrue(activity.exported)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TOP, activity.launchMode)
        assertNull("the empty one of the manifest", activity.taskAffinity)
    }

    @Test
    fun `cities, zones, flags and the registration of the app are packaged unchanged`() {
        fun packaged(path: String) = context.assets.open(path).use { it.readBytes() }
        for (name in listOf("data/cities.json", "data/country_zones.json", "data/timezones.tzf")) {
            assertArrayEquals(name, repositoryFile("assets/$name").readBytes(), packaged(name))
        }
        val flags = repositoryFile("assets/flags").listFiles { file -> file.extension == "webp" }!!
        assertEquals(flags.map { it.name }.toSet(), context.assets.list("flags")!!.toSet())
        for (flag in flags) assertArrayEquals(flag.name, flag.readBytes(), packaged("flags/${flag.name}"))

        val registration = flutter.resolve("assets/adi-registration.properties").readBytes()
        assertEquals(26, registration.size)
        assertArrayEquals(registration, packaged("adi-registration.properties"))
    }

    @Test
    fun `the fonts are those of the Flutter app and leave other scripts to the system`() {
        for ((id, file) in listOf(
            R.font.pacifico to "fonts/Pacifico/Pacifico-Regular.ttf",
            R.font.red_hat_display to "fonts/Red_Hat_Display/RedHatDisplay-VariableFont_wght.ttf",
        )) {
            val packaged = context.resources.openRawResource(id).use { it.readBytes() }
            assertArrayEquals(file, repositoryFile(file).readBytes(), packaged)
        }
        fun width(text: String, font: Typeface): Float {
            val paint = Paint().apply { typeface = font; textSize = 100f }
            assertTrue(text, paint.hasGlyph(text.take(1)))
            return paint.measureText(text)
        }
        for (id in listOf(R.font.pacifico, R.font.red_hat_display, R.font.red_hat_display_regular)) {
            val font = ResourcesCompat.getFont(context, id)!!
            // The variable one is light if nothing else is asked for, and so is what stands in for it.
            val system = Typeface.create(Typeface.DEFAULT, font.weight, false)
            assertNotEquals(width("Paris", system), width("Paris", font))
            assertEquals("weight ${font.weight}", width("Москва", system), width("Москва", font), 0f)
        }
    }
}
