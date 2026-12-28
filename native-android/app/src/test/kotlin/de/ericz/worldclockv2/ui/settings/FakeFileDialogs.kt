package de.ericz.worldclockv2.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider

/** The file dialogs of the system, which open but only answer when the test says so. */
class FakeFileDialogs : ActivityResultRegistryOwner {
    /** What the dialogs were opened with. */
    val intents = mutableListOf<Intent>()

    /** As on a device without a file manager. */
    var areMissing = false
    private var lastRequest = 0

    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            if (areMissing) throw ActivityNotFoundException()
            intents += contract.createIntent(ApplicationProvider.getApplicationContext<Context>(), input)
            lastRequest = requestCode
        }
    }

    fun choose(file: Uri) = answer(Activity.RESULT_OK, Intent().setData(file))

    fun cancel() = answer(Activity.RESULT_CANCELED, null)

    fun answer(resultCode: Int, data: Intent?) {
        activityResultRegistry.dispatchResult(lastRequest, resultCode, data)
    }
}
