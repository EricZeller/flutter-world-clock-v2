package de.ericz.worldclockv2.widget

import android.app.Application
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.WorldClockWidgetProvider
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.testing.FakeWttr
import de.ericz.worldclockv2.testing.LogicData
import de.ericz.worldclockv2.util.StrictJson
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowSystemClock

/** When the widgets have their weather loaded; how is in [HomeWidgetSyncTest]. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [24, 28, 35])
class WidgetWeatherServiceTest : WidgetTestBase(WorldClockWidgetProvider::class.java) {
    private val jobs = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
    private val job: JobInfo? get() = jobs.allPendingJobs.singleOrNull()

    private fun updateFromApp(id: Int) = send(AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
        putExtra(WidgetIntents.DRAW_ONLY, true)
    }

    @Test
    fun `each update by Android has the weather loaded`() {
        ShadowSystemClock.advanceBy(Duration.ofMinutes(2))
        place(7)
        update(7)
        assertEquals(ComponentName(context, WidgetWeatherService::class.java), job!!.service)
        assertFalse("it needs no permission", job!!.isPersisted)
        @Suppress("DEPRECATION")
        assertEquals(JobInfo.NETWORK_TYPE_NONE, job!!.networkType)
        assertEquals("it starts at once", 0, job!!.maxExecutionDelayMillis)
    }

    /** The widgets are updated within a second then, and without a connection the weather would stay old for hours. */
    @Test
    fun `right after the phone was started the job waits for its connection`() {
        place(7)
        update(7)
        assertEquals(60_000, job!!.minLatencyMillis)
        assertEquals(60_000, job!!.maxExecutionDelayMillis)
    }

    @Test
    fun `a job that waits or runs is left alone`() {
        place(7)
        update(7)
        val first = job
        update(7)
        assertTrue(first === job)
    }

    /** Otherwise the weather that was loaded would have it loaded again. */
    @Test
    fun `updates by the app itself only draw`() {
        place(7)
        updateFromApp(7)
        assertNull(job)
        write("weather" to HomeWidgetService.encodeWeather(listOf(WidgetWeather(Instant.now(), "☀️", "20°", ""))))
        updateFromApp(7)
        alarms.fireAlarm(alarms.scheduledAlarms.first())
        shadowOf(Looper.getMainLooper()).idle()
        assertNull("the next part of the forecast", job)
        send(AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED) {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 7)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OPTIONS, manager.getAppWidgetOptions(7))
        }
        assertNull("another size", job)
    }

    @Test
    fun `restored widgets have their weather loaded`() {
        place(20)
        send(AppWidgetManager.ACTION_APPWIDGET_RESTORED) {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS, intArrayOf(7))
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(20))
        }
        assertTrue(job != null)
    }

    @Test
    fun `without a widget there is no job`() {
        place(7)
        update(7)
        send(AppWidgetManager.ACTION_APPWIDGET_DISABLED)
        assertNull(job)
    }

    private val service = Robolectric.buildService(WidgetWeatherService::class.java).create().get()
    private val parameters = Shadow.newInstanceOf(JobParameters::class.java)

    @Test
    fun `the job ends when there is nothing to load`() {
        assertTrue(service.onStartJob(parameters))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(shadowOf(service).isJobFinished)
        assertFalse("the next update tries again", shadowOf(service).isRescheduleNeeded)
    }

    @Test
    fun `the job hands the weather to the widgets`() {
        val now = Instant.now()
        val report = WeatherReport.fromWttr(StrictJson.parseToJsonElement(FakeWttr().body), now, lang = null)
        // One without encryption is never asked, so no test can reach the network.
        val request = WeatherRequest("http://localhost", LogicData.city("Berlin").weatherZone)
        appData.edit().putString("flutter.wttrServer", request.server)
            .putString("flutter.weatherCache", "${JsonObject(mapOf(request.cacheKey to report.toJson()))}").commit()
        place(7)
        service.onStartJob(parameters)
        val end = System.nanoTime() + Duration.ofMinutes(1).toNanos()
        while (!shadowOf(service).isJobFinished && System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue(shadowOf(service).isJobFinished)
        assertEquals("Berlin", data.getString("city", null))
        assertTrue("${data.all}", now.toEpochMilli().toString() in data.getString("weather", null)!!)
    }

    @Test
    fun `a job that Android ends is not repeated`() {
        service.onStartJob(parameters)
        assertFalse(service.onStopJob(parameters))
    }

    /** That is so while Android backs up the app. */
    @Test
    @Config(application = Application::class)
    fun `without the application of the app there is nothing to do`() {
        assertFalse(service.onStartJob(parameters))
    }
}
