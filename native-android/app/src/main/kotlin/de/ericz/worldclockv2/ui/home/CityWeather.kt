package de.ericz.worldclockv2.ui.home

import de.ericz.worldclockv2.data.WeatherFailure
import de.ericz.worldclockv2.data.WeatherRequest
import de.ericz.worldclockv2.data.WeatherService
import de.ericz.worldclockv2.model.WeatherReport
import de.ericz.worldclockv2.time.isWithin
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the page of a city shows of its weather. */
data class ShownWeather(
    val report: WeatherReport? = null,
    val failure: WeatherFailure? = null,
    val isLoading: Boolean = true,
)

/**
 * The weather on the page of a city and when the server is asked for it. The
 * cached report shows at once and a new one is only downloaded when that is
 * outdated, so swiping between cities costs no data.
 *
 * In the Flutter app nothing could happen while the cache was read. Here
 * reading it takes a moment, so whatever happens meanwhile waits its turn, and
 * the server is asked exactly as often as before.
 */
class CityWeather(
    private val service: WeatherService,
    /** Ends with the page. A download goes on without it, see [WeatherService]. */
    private val scope: CoroutineScope,
    private val clock: () -> Instant = Instant::now,
    /** Called after every answer, also a failed one. */
    private val onUpdated: () -> Unit = {},
) {
    private val state = MutableStateFlow(ShownWeather())
    val shown: StateFlow<ShownWeather> = state.asStateFlow()

    private val lock = Mutex()
    private lateinit var request: WeatherRequest

    /** Only the page on screen refreshes its weather in the background. */
    private var isActive = false

    /**
     * Whether the tab with the page is shown. The weather of a hidden one
     * waits until then.
     */
    private var isShown = false

    /**
     * The request of the report shown, to notice when the server, the place or
     * the language changes, e.g. in the settings while the page was not on
     * screen.
     */
    private var shownRequest: WeatherRequest? = null
    private var lastAttempt: Instant? = null

    private class Pending(val request: WeatherRequest, val job: Job)

    private var pending: Pending? = null

    private val isDue: Boolean
        get() {
            if (service.recentServerFailure(request) != null) return false
            val last = lastAttempt ?: return true
            // Retry sooner after a failure so the weather recovers quickly.
            val interval =
                if (state.value.failure != null) WeatherService.RETRY_INTERVAL else WeatherService.REFRESH_INTERVAL
            return !isWithin(interval, since = last, now = clock())
        }

    /** To be called at first and whenever one of the values has changed. */
    fun update(request: WeatherRequest, isActive: Boolean, isShown: Boolean) = inTurn {
        val wasActive = this.isActive
        val wasShown = this.isShown
        this.request = request
        this.isActive = isActive
        this.isShown = isShown
        when {
            request != shownRequest -> load()
            !isActive || !isShown -> {}
            !wasActive && isDue -> startRefresh()
            !wasShown -> {
                val failure = state.value.failure
                if (failure == WeatherFailure.Network && service.recentServerFailure(request) == null) {
                    startRefresh()
                } else if (isDue || state.value.isLoading) {
                    // A sync of the home screen widgets may have got it, or an
                    // error, while the tab was hidden.
                    load()
                }
            }
        }
    }

    /** The user returned to the app. */
    fun onResume() = inTurn {
        if (state.value.failure != null) {
            // After a failure the weather is due as soon as the server may be asked.
            lastAttempt = null
            refreshIfDue()
        } else if (isActive && isShown && isDue) {
            // The home screen widgets may have got it while the app was closed.
            load()
        }
    }

    /**
     * Checks from time to time whether the weather is due for a refresh; the clocks tick on their own. Nothing
     * is asked while the app is not in sight. The widgets look after themselves then.
     */
    suspend fun keepCurrent(isInSight: () -> Boolean = { true }) {
        while (true) {
            delay(CHECK_INTERVAL_MILLIS)
            if (isInSight()) inTurn { refreshIfDue() }
        }
    }

    /** Asks the server, also one that just failed, and returns once it has answered. */
    suspend fun refresh() = lock.withLock { startRefresh() }.join()

    private fun inTurn(event: suspend () -> Unit) {
        scope.launch { lock.withLock { event() } }
    }

    private fun refreshIfDue() {
        if (isActive && isShown && isDue) startRefresh()
    }

    /** Shows the cached report and downloads a new one only if that is outdated. */
    private suspend fun load() {
        // A changed server or language is asked at once; a page built anew, as
        // in another layout, waits like the one before.
        if (shownRequest != null && shownRequest != request) service.forgetServerFailures()
        shownRequest = request
        val cached = service.loadCached(request)
        val failed = service.recentServerFailure(request)
        lastAttempt = cached?.fetchedAt
        state.value = ShownWeather(cached ?: failed?.report, failed?.failure, isLoading = false)
        if (!isDue) return
        state.value = state.value.copy(isLoading = true)
        if (isShown) startRefresh()
    }

    /** Asks the server unless the same request is already running. */
    private fun startRefresh(): Job {
        val request = request
        pending?.let { if (it.request == request) return it.job }
        val attempt = clock()
        lastAttempt = attempt
        // Started once it is known as pending.
        val job = scope.launch(start = CoroutineStart.LAZY) { fetch(request, attempt) }
        pending = Pending(request, job)
        job.start()
        return job
    }

    private suspend fun fetch(request: WeatherRequest, attempt: Instant) {
        val result = service.refresh(request)
        lock.withLock {
            // A newer request (other city, server or language) supersedes this
            // one, also when its recent cached report made a download unnecessary.
            val isSuperseded = shownRequest != request || pending?.request != request
            if (pending?.job == currentCoroutineContext().job) pending = null
            if (isSuperseded) return
            state.value = ShownWeather(result.report ?: state.value.report, result.failure, isLoading = false)
            // The app may have been left and opened again meanwhile.
            lastAttempt = attempt
        }
        onUpdated()
    }

    companion object {
        const val CHECK_INTERVAL_MILLIS = 15_000L
    }
}
