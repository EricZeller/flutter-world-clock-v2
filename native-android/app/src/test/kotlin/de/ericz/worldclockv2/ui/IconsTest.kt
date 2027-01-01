package de.ericz.worldclockv2.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.testing.screenshot
import de.ericz.worldclockv2.testing.uiTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconsTest {
    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun `every icon of the Flutter app can be drawn`() = uiTest {
        val icons = R.drawable::class.java.fields.filter { it.name.startsWith("ic_") }
        assertEquals("all that the app can show, see tools/generate_icons.py", 61, icons.size)
        setContent {
            FlowRow {
                for (icon in icons) {
                    Column(Modifier.width(68.dp)) {
                        Icon(painterResource(icon.getInt(null)), contentDescription = null)
                        Text(icon.name.removePrefix("ic_"), fontSize = 8.sp)
                    }
                }
            }
        }
        screenshot("icons")
    }
}
