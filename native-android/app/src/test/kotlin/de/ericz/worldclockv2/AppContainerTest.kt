package de.ericz.worldclockv2

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.testing.FakePreferences
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The services as the app itself builds them, with the files it is shipped with. */
@RunWith(AndroidJUnit4::class)
class AppContainerTest {
    private val app = ApplicationProvider.getApplicationContext<WorldClockApplication>()

    @Test
    fun `starts with the bundled data`() = runBlocking {
        val container = app.container
        assertSame(container, app.container)
        assertEquals(listOf(City.Berlin), container.cities.loadFavorites())
        assertTrue(container.cities.loadBundledCities().size > 800)
        assertTrue(container.cities.loadCountryZones().size > 200)
        assertTrue(container.timeZones.names.size > 400)
        assertEquals(BuildConfig.VERSION_NAME, container.backups.createBackup().appVersion)
    }

    @Test
    fun `keeps what it stores in the file of the Flutter app`() = runBlocking {
        app.container.cities.saveCurrentIndex(3)
        val file = app.getSharedPreferences("FlutterSharedPreferences", Context.MODE_PRIVATE)
        assertEquals(mapOf("flutter.currentCityIndex" to 3L), file.all)
    }

    /** The order of the settings and the weather cache rely on it, neither has a lock. */
    @Test
    fun `stores one change after another`() = runBlocking {
        val stored = FakePreferences()
        val inside = AtomicInteger()
        val most = AtomicInteger()
        val anotherOne = CountDownLatch(2)
        val preferences = object : SharedPreferences by stored {
            override fun edit(): SharedPreferences.Editor {
                most.accumulateAndGet(inside.incrementAndGet(), ::maxOf)
                anotherOne.countDown()
                anotherOne.await(500, TimeUnit.MILLISECONDS)
                inside.decrementAndGet()
                return stored.edit()
            }
        }
        val settings = AppContainer(app, preferences = preferences).settings
        joinAll(settings.setColorIndex(1), settings.setColorIndex(2))
        assertEquals("writes at the same time", 1, most.get())
        assertEquals(2L, stored.values["flutter.colorIndex"])
    }
}
