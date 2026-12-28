package de.ericz.worldclockv2

import android.app.Application
import android.content.ComponentName
import android.content.pm.ActivityInfo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.testing.repositoryFile
import de.ericz.worldclockv2.testing.resourcesIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** What Android itself knows about the languages of the app. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppManifestTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val activity =
        app.packageManager.getActivityInfo(ComponentName(app, MainActivity::class.java), 0)

    @Test
    fun `only the French app has a translated title, the launcher shows the same name everywhere`() {
        for (language in LogicData.languages) {
            val title = if (language == "fr") "Horloge Mondiale v2" else "World Clock v2"
            assertEquals(language, title, resourcesIn(language).getString(R.string.app_title))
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
    fun `another language does not restart the activity`() {
        assertNotEquals(0, activity.configChanges and ActivityInfo.CONFIG_LOCALE)
        assertNotEquals(0, activity.configChanges and ActivityInfo.CONFIG_LAYOUT_DIRECTION)
    }
}
