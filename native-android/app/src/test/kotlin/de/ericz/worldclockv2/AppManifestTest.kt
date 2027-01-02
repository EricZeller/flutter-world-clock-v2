package de.ericz.worldclockv2

import android.Manifest
import android.app.Application
import android.app.job.JobService
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.resourcesIn
import de.ericz.worldclockv2.widget.WidgetWeatherService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** What Android and the stores know about the app. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppManifestTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val activity =
        app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)

    @Test
    fun `the app has the same name everywhere`() {
        for (language in LogicData.languages) {
            assertEquals(language, "World Clock v2", resourcesIn(language).getString(R.string.app_title))
        }
        assertEquals("World Clock v2", activity.loadLabel(app.packageManager))
        // Neither is a resource, which could be translated.
        assertEquals(listOf(0, 0), listOf(activity.labelRes, app.applicationInfo.labelRes))
    }

    @Test
    fun `Android offers the languages of the app in its settings`() {
        // Robolectric leaves this attribute out.
        val manifest = repositoryFile("native-android/app/src/main/AndroidManifest.xml").readText()
        assertTrue("android:localeConfig=\"@xml/locale_config\"" in manifest)
        val config = app.resources.getXml(R.xml.locale_config)
        val offered = buildList {
            while (config.next() != XmlPullParser.END_DOCUMENT) {
                if (config.eventType != XmlPullParser.START_TAG || config.name != "locale") continue
                add(config.getAttributeValue("http://schemas.android.com/apk/res/android", "name"))
            }
        }
        assertEquals(LogicData.languages.sorted(), offered.sorted())
    }

    @Test
    fun `is an update of the published app`() {
        assertEquals("de.ericz.worldclockv2", app.packageName)
        // Of version 1.15.0, which Google Play has taken.
        val lastFlutterCode = 42
        assertTrue("$lastFlutterCode < ${BuildConfig.VERSION_CODE}", lastFlutterCode < BuildConfig.VERSION_CODE)
        assertEquals(24, app.applicationInfo.minSdkVersion)
        assertTrue(app.applicationInfo.targetSdkVersion >= 36)
    }

    @Test
    fun `asks for nothing but the network and vibration`() {
        val requested = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions!!.toSet()
        // The last one protects receivers of the app from other apps and is only held by the app itself.
        assertEquals(
            setOf(
                Manifest.permission.INTERNET,
                Manifest.permission.VIBRATE,
                "${app.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
            ),
            requested,
        )
    }

    @Test
    fun `only Android can start the job that loads the weather of the widgets`() {
        val job = app.packageManager.getServiceInfo(ComponentName(app, WidgetWeatherService::class.java), 0)
        assertEquals(JobService.PERMISSION_BIND, job.permission)
        assertFalse(job.exported)
    }

    @Test
    fun `Android backs up the settings, and the widgets find their cities on a new device`() {
        assertNotEquals(0, app.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun `back is animated by Android`() {
        val manifest = repositoryFile("native-android/app/src/main/AndroidManifest.xml").readText()
        assertTrue("android:enableOnBackInvokedCallback=\"true\"" in manifest)
    }

    @Test
    fun `rotation, resizing, dark mode, font size and language do not restart the activity`() {
        val changes = mapOf(
            "orientation" to ActivityInfo.CONFIG_ORIENTATION,
            "screenSize" to ActivityInfo.CONFIG_SCREEN_SIZE,
            "smallestScreenSize" to ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE,
            "screenLayout" to ActivityInfo.CONFIG_SCREEN_LAYOUT,
            "density" to ActivityInfo.CONFIG_DENSITY,
            "fontScale" to ActivityInfo.CONFIG_FONT_SCALE,
            "uiMode" to ActivityInfo.CONFIG_UI_MODE,
            "locale" to ActivityInfo.CONFIG_LOCALE,
            "layoutDirection" to ActivityInfo.CONFIG_LAYOUT_DIRECTION,
            "keyboard" to ActivityInfo.CONFIG_KEYBOARD,
            "keyboardHidden" to ActivityInfo.CONFIG_KEYBOARD_HIDDEN,
        )
        val restarting = changes.filterValues { activity.configChanges and it == 0 }.keys
        assertEquals(emptySet<String>(), restarting)
    }
}
