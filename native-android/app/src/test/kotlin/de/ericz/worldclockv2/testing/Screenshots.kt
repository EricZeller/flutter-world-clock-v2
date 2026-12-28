package de.ericz.worldclockv2.testing

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runAndroidComposeUiTest
import java.io.File
import kotlin.time.Duration.Companion.minutes
import org.robolectric.RuntimeEnvironment

/** The devices of the reference screenshots; a pixel here is a pixel there. */
enum class Screen(private val size: String, private val orientation: String, private val density: String) {
    Phone("w411dp-h914dp", "port", "420dpi"),
    Narrow("w320dp-h640dp", "port", "420dpi"),
    Landscape("w914dp-h411dp", "land", "420dpi"),
    Medium("w700dp-h900dp", "port", "420dpi"),
    Tablet("w1280dp-h800dp", "land", "320dpi"),
    ;

    fun qualifiers(language: String, isDark: Boolean) =
        "$language-$size-$orientation-${if (isDark) "night" else "notnight"}-$density"
}

/** The minute that is the default is too short for some tests when many run at the same time. */
val patience = 5.minutes

/** A Compose UI test on a [screen] in a [language]; needs Robolectric with native graphics for [screenshot]. */
@OptIn(ExperimentalTestApi::class)
fun uiTest(
    screen: Screen = Screen.Phone,
    language: String = "en",
    isDark: Boolean = false,
    fontScale: Float = 1f,
    test: suspend AndroidComposeUiTest<ComponentActivity>.() -> Unit,
) {
    RuntimeEnvironment.setQualifiers(screen.qualifiers(language, isDark))
    RuntimeEnvironment.setFontScale(fontScale)
    runAndroidComposeUiTest<ComponentActivity>(testTimeout = patience) { test() }
}

/** Writes what [node] shows to `app/build/screenshots/<name>.png`. A dialog is a root of its own. */
@OptIn(ExperimentalTestApi::class)
fun AndroidComposeUiTest<ComponentActivity>.screenshot(
    name: String,
    node: SemanticsNodeInteraction = onRoot(),
): Bitmap {
    val bitmap = node.captureToImage().asAndroidBitmap()
    val file = File("build/screenshots/$name.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return bitmap
}
