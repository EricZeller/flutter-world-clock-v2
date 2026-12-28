package de.ericz.worldclockv2

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.model.City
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
}
