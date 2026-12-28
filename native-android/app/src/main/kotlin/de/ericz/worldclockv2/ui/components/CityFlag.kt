package de.ericz.worldclockv2.ui.components

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonSkippableComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import java.io.IOException

/** The bundled flag pictures, `flags/de.webp`. */
object Flags {
    private const val KEPT = 64
    private val cache = LruCache<String, ImageBitmap>(KEPT)

    /** `null` if there is no picture of that name. */
    fun load(assets: AssetManager, flag: String): ImageBitmap? = cache[flag] ?: try {
        assets.open("flags/$flag").use(BitmapFactory::decodeStream)?.asImageBitmap()
            ?.also { cache.put(flag, it) }
    } catch (e: IOException) {
        Log.w("Flags", "No flag $flag", e)
        null
    }
}

/** A flag that is [width] wide, as high as the flag of the country is. */
@Composable
fun Flag(flag: String, modifier: Modifier = Modifier, width: Dp = 40.dp) =
    Flag(flag, width, modifier, ifMissing = {})

/** The [flag] of a city, or a star in [tint] if it has none or there is no picture of it. */
@Composable
fun CityFlag(flag: String, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Flag(flag, 40.dp, modifier) {
        Icon(painterResource(R.drawable.ic_star_rounded), contentDescription = null, tint = tint)
    }

/** The [CityFlag] of a city that is not in a list tile. */
@NonSkippableComposable // See City.label: an edited city can have another flag and still be equal.
@Composable
fun CityFlag(city: City, modifier: Modifier = Modifier) =
    CityFlag(city.flag, modifier, tint = ThemeExtras.iconColor)

@Composable
private fun Flag(flag: String, width: Dp, modifier: Modifier, ifMissing: @Composable () -> Unit) {
    val assets = LocalContext.current.assets
    val picture = remember(assets, flag) { if (flag.isEmpty()) null else Flags.load(assets, flag) }
    Box(modifier.width(width), contentAlignment = Alignment.Center) {
        if (picture == null) {
            ifMissing()
        } else {
            Image(
                bitmap = picture,
                contentDescription = null,
                modifier = Modifier
                    .width(width)
                    .aspectRatio(picture.width.toFloat() / picture.height),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}
