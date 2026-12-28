package de.ericz.worldclockv2.testing

import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TestAppTest {
    @Test
    fun `the services work on the clock of the test`() = uiTest(language = "de") {
        val app = TestApp(this, preferences = favorites(tokyo, City.Berlin, index = 1))
        setAppContent(app) {
            val container = LocalAppContainer.current
            val names = LocalPlaceNames.current
            val text by produceState("") {
                val favorites = container.cities.loadFavorites()
                val weather = container.weather.refresh(WeatherRequest("https://wttr.in", "Berlin", "de"))
                value = favorites.joinToString { names.country(it) } + " ${container.cities.loadCurrentIndex()} " +
                    weather.report?.days?.first()?.date
            }
            Text(text)
        }
        onNodeWithText("Japan, Deutschland 1 2026-10-03").assertIsDisplayed()
        assertEquals(1, app.wttr.requests.size)
    }

    @Test
    fun `the window can be resized`() = uiTest {
        val app = TestApp(this)
        var starts = 0
        setAppContent(app) {
            LaunchedEffect(Unit) { starts++ }
            Text("${LocalWindowInfo.current.containerDpSize.width}")
        }
        app.size = DpSize(1024.dp, 768.dp)
        onNodeWithText("1024.0.dp").assertIsDisplayed()
        app.size = DpSize(480.dp, 840.dp)
        onNodeWithText("480.0.dp").assertIsDisplayed()
        assertEquals("only from the screen's own size to a given one", 2, starts)
    }
}
