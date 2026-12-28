package de.ericz.worldclockv2.widget

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.WorldClockApplication
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Loads new weather for the widgets while the app is closed. The broadcast that updates a widget has too
 * little time for a slow server, and would keep those of other apps waiting before Android 14.
 *
 * It does not wait for a connection, which would need a permission. Without one the widgets keep their
 * forecast, and the next of their regular updates tries again.
 */
class WidgetWeatherService : JobService() {
    private var loading: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        // While Android backs up the app, its process has another application.
        val container = (application as? WorldClockApplication)?.container ?: return false
        val language = resources.getString(R.string.language)
        loading = container.scope.launch {
            container.homeWidgetSync.refreshWeather(resources) { container.placeNames(language).name(it) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        loading?.cancel()
        return false
    }

    companion object {
        private const val JOB_ID = 1

        private fun jobs(context: Context) =
            context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler

        fun start(context: Context) {
            val jobs = jobs(context)
            // The same job once more would end the one that is running.
            if (jobs.getPendingJob(JOB_ID) != null) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, WidgetWeatherService::class.java))
                // Android before 10 refuses a job without any condition.
                .setOverrideDeadline(0)
                .build()
            jobs.schedule(job)
        }

        fun stop(context: Context) = jobs(context).cancel(JOB_ID)
    }
}
