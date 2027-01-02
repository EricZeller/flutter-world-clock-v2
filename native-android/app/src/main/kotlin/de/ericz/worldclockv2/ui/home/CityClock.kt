package de.ericz.worldclockv2.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ericz.worldclockv2.model.City
import de.ericz.worldclockv2.time.formatTime
import de.ericz.worldclockv2.ui.LocalAppContainer
import de.ericz.worldclockv2.ui.LocalPlaceNames
import de.ericz.worldclockv2.ui.components.FitScaleDown
import de.ericz.worldclockv2.ui.components.SteadyTime
import de.ericz.worldclockv2.ui.components.rememberSecondTick
import de.ericz.worldclockv2.ui.currentSettings
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.bodyText

/**
 * Whether the window is as low as that of a phone in landscape, where the clock
 * needs all the room there is.
 */
@Composable
@ReadOnlyComposable
internal fun isLowWindow(): Boolean = LocalWindowInfo.current.containerDpSize.height < 480.dp

/** City name, optional country/UTC line and the large clock. */
@Composable
fun CityClock(city: City) {
    val container = LocalAppContainer.current
    val settings = currentSettings()
    val names = LocalPlaceNames.current
    val color = MaterialTheme.colorScheme.onPrimaryContainer
    val isLow = isLowWindow()
    val now by rememberSecondTick(container.clock)
    // As wide as the page, or the lines above the clock would follow its width,
    // which changes with the minutes, by a pixel.
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        FitScaleDown(Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = names.name(city),
                color = color,
                style = bodyText(if (isLow) 40f else 55f, font = AppFont.Pacifico),
            )
        }
        if (settings.showMoreInfo) {
            Details(
                text = names.details(city, now),
                color = color,
                modifier = Modifier.padding(start = 24.dp, top = if (isLow) 0.dp else 24.dp, end = 24.dp),
            )
        }
        FitScaleDown(Modifier.height(if (isLow) 88.dp else 120.dp).padding(horizontal = 16.dp)) {
            Time(
                time = container.timeZones.formatTime(
                    city.timeZone, now, settings.use24Hour, settings.showSeconds,
                ),
                color = color,
            )
        }
    }
}

private val hyphenInWord = Regex("(?<=\\p{L}-)(?=\\p{L})")

/**
 * A line can also end after a hyphen, as in "Guinea-Bissau", which Android has
 * to be told. As in Flutter it does not in "UTC-10:00".
 */
@Composable
private fun Details(text: String, color: Color, modifier: Modifier) {
    val breakable = remember(text) {
        buildAnnotatedString {
            text.split(hyphenInWord).forEachIndexed { index, part ->
                if (index > 0) withStyle(SpanStyle(letterSpacing = 0.sp)) { append('\u200B') }
                append(part)
            }
        }
    }
    Text(
        text = breakable,
        modifier = modifier.semantics { this.text = AnnotatedString(text) },
        color = color,
        textAlign = TextAlign.Center,
        style = bodyText(18f, letterSpacing = 1f),
    )
}

/** The digits as large as they fit, with a small AM or PM beside them. */
@Composable
private fun Time(time: String, color: Color) {
    val digits = time.substringBefore(' ')
    if (digits == time) return SteadyTime(digits, bodyText(80f), color)
    Row(Modifier.clearAndSetSemantics { text = AnnotatedString(time) }) {
        SteadyTime(digits, bodyText(80f), color, Modifier.alignByBaseline())
        Text(
            text = time.substringAfter(' '),
            modifier = Modifier.padding(start = 10.dp).alignByBaseline(),
            color = color,
            style = bodyText(28f),
        )
    }
}
