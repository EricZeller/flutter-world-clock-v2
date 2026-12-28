package de.ericz.worldclockv2.ui.theme.color

import android.annotation.SuppressLint
import android.os.Build
import android.util.Log
import androidx.annotation.ChecksSdkIntAtLeast
import java.util.Locale

/**
 * Whether the device has Material You palettes, by the rules of the library behind the Flutter app
 * (Material Components 1.7.0). On Android 12 there are palettes on every device, but only some
 * manufacturers fill them with the colors of the wallpaper.
 */
@ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
fun hasSystemColors(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return true
    val manufacturer = Build.MANUFACTURER.lowercase(Locale.getDefault())
    if (manufacturer == "samsung") return oneUiVersion() >= ONE_UI_4_1
    return manufacturer in manufacturersWithColors ||
        Build.BRAND.lowercase(Locale.getDefault()) in brandsWithColors
}

private const val ONE_UI_4_1 = 40100L

@SuppressLint("DiscouragedPrivateApi")
private fun oneUiVersion(): Long = try {
    Build::class.java.getDeclaredMethod("getLong", String::class.java)
        .apply { isAccessible = true }
        .invoke(null, "ro.build.version.oneui") as Long
} catch (e: ReflectiveOperationException) {
    Log.w("SystemColors", "Unknown version of One UI", e)
    -1
}

private val manufacturersWithColors = setOf(
    "fcnt", "google", "hmd global", "infinix", "infinix mobility limited", "itel", "kyocera", "lenovo",
    "lge", "motorola", "nothing", "oneplus", "oppo", "realme", "sharp", "sony", "tcl", "tecno",
    "tecno mobile limited", "vivo", "xiaomi",
)
private val brandsWithColors = setOf("asus", "jio")
