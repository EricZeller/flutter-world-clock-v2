package de.ericz.worldclockv2.ui

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class OpenLinkTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).create().get()
    private val url = "https://github.com/EricZeller/flutter-world-clock-v2"

    /** What tells a browser to show a Custom Tab, see `CustomTabsIntent` of androidx.browser. */
    private val session = "android.support.customtabs.extra.SESSION"

    @Test
    fun `asks the browser for a custom tab`() {
        assertTrue(activity.openInCustomTab(url))

        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(url, intent.dataString)
        assertTrue(intent.hasExtra(session))
    }

    @Test
    fun `opens the browser itself`() {
        assertTrue(activity.openInBrowser(url))

        val intent = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(url, intent.dataString)
        assertFalse(intent.hasExtra(session))
    }

    @Test
    fun `tells that there is no browser`() {
        shadowOf(activity.application).checkActivities(true)

        assertFalse(activity.openInCustomTab(url))
        assertFalse(activity.openInBrowser(url))

        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun `does not crash if the app for links must not be started`() {
        val context = object : ContextWrapper(activity) {
            override fun startActivity(intent: Intent) = throw SecurityException("not exported")
        }

        assertFalse(context.openInCustomTab(url))
        assertFalse(context.openInBrowser(url))
    }
}
