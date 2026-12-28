package de.ericz.worldclockv2.ui.theme.color

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemColorsTest {
    private fun hasColors(sdk: Int, manufacturer: String, brand: String = "x"): Boolean {
        ShadowBuild.setManufacturer(manufacturer)
        ShadowBuild.setBrand(brand)
        return onAndroid(sdk) { hasSystemColors() }
    }

    @Test
    fun `Android 11 has no colors of the wallpaper, Android 13 has them everywhere`() {
        assertEquals(false, hasColors(30, "Google"))
        assertEquals(true, hasColors(33, "Unknown"))
        assertEquals(true, hasColors(36, "Unknown"))
    }

    @Test
    fun `Android 12 has them from the manufacturers known to the Flutter app`() {
        for (sdk in 31..32) {
            assertEquals(true, hasColors(sdk, "Google"))
            assertEquals(true, hasColors(sdk, "HMD Global"))
            assertEquals(true, hasColors(sdk, "Unknown", brand = "Asus"))
            assertEquals(false, hasColors(sdk, "Unknown"))
            // Without One UI 4.1 or newer.
            assertEquals(false, hasColors(sdk, "samsung"))
        }
    }
}

/** Runs [block] as if on this version of Android. */
fun <T> onAndroid(sdk: Int, block: () -> T): T {
    val actual = Build.VERSION.SDK_INT
    ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", sdk)
    try {
        return block()
    } finally {
        ReflectionHelpers.setStaticField(Build.VERSION::class.java, "SDK_INT", actual)
    }
}
