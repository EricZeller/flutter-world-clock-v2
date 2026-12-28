package de.ericz.worldclockv2.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.core.net.toUri

/**
 * Opens [url] in a Custom Tab, which covers the app and leads back to it when it is closed. The extra
 * asks the browser for one; a browser without such tabs ignores it and opens the page as usual. Returns
 * `false` if there is no app that can open it, or if Android refuses to start it.
 */
fun Context.openInCustomTab(url: String): Boolean {
    val session = Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) }
    return open(Intent(Intent.ACTION_VIEW, url.toUri()).putExtras(session))
}

/** Opens [url] in the browser itself. Returns `false` like [openInCustomTab]. */
fun Context.openInBrowser(url: String): Boolean = open(Intent(Intent.ACTION_VIEW, url.toUri()))

private fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    Log.e("OpenLink", "No app opens ${intent.data}", e)
    false
} catch (e: SecurityException) {
    Log.e("OpenLink", "Not allowed to open ${intent.data}", e)
    false
}
