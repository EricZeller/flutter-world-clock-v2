package de.ericz.worldclockv2.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.completeWith

/**
 * Asks for a file with the dialog of [contract]. The function returns `null` if the user canceled, and
 * throws an exception if there is no such dialog or it failed.
 *
 * If Android recreates the activity while the dialog is open, nobody waits for its answer any more.
 */
@Composable
internal fun <I> rememberFileDialog(contract: FileContract<I>): suspend (I) -> Uri? {
    val question = remember { FileQuestion() }
    val launcher = rememberLauncherForActivityResult(contract) { question.answer?.completeWith(it) }
    return remember(launcher) {
        { input ->
            val answer = CompletableDeferred<Uri?>()
            question.answer = answer
            try {
                launcher.launch(input)
                answer.await()
            } finally {
                question.answer = null
            }
        }
    }
}

private class FileQuestion {
    /** `null` while no dialog is open. */
    var answer: CompletableDeferred<Uri?>? = null
}

/** Unlike the contracts of AndroidX, these tell a failure from a canceled dialog. */
internal abstract class FileContract<I> : ActivityResultContract<I, Result<Uri?>>() {
    override fun parseResult(resultCode: Int, intent: Intent?): Result<Uri?> {
        val file = intent?.data ?: intent?.clipData?.getItemAt(0)?.uri
        return when {
            resultCode == Activity.RESULT_OK && file != null -> Result.success(file)
            resultCode == Activity.RESULT_CANCELED -> Result.success(null)
            else -> Result.failure(IOException("No file, result code $resultCode"))
        }
    }
}

/** Where to save a JSON file, with a suggestion for its name. */
internal object CreateJsonFile : FileContract<String>() {
    override fun createIntent(context: Context, input: String): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE)
        .setType("application/json")
        .putExtra(Intent.EXTRA_TITLE, input)
}

/** Which JSON file to open. */
internal object OpenJsonFile : FileContract<Unit>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        // Older versions of Android do not know the type of JSON files, so asking for it would hide all.
        val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension("json") ?: "*/*"
        return Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(type))
    }
}
