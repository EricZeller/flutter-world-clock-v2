package de.ericz.worldclockv2.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign

private val runningTime = Regex("([0-9]{2}:[0-9]{2}:)[0-9]{2}")

/**
 * A running time that does not move while its seconds change, nor what is written after it. The digits
 * differ in width, and those of equal width have slashed zeros in this font, so the room of the widest
 * seconds is reserved.
 *
 * It is laid out with `00` for the seconds, whose digit is the widest, and an invisible time. The real one
 * is drawn at its place, so each second only draws it again.
 *
 * @param text contains a time such as `12:34:56`, or one without seconds
 */
@Composable
fun SteadyTime(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    val time = runningTime.find(text)
    if (time == null) {
        Text(text, modifier, color, textAlign = textAlign, style = style)
        return
    }
    val reserved = text.replaceRange(time.range, "${time.groupValues[1]}00")
    val invisible = remember(reserved) {
        buildAnnotatedString {
            append(reserved)
            addStyle(SpanStyle(color = Color.Transparent), time.range.first, time.range.last + 1)
        }
    }
    val measurer = rememberTextMeasurer()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = invisible,
        modifier = modifier
            .clearAndSetSemantics { this.text = AnnotatedString(text) }
            .drawWithContent {
                drawContent()
                val place = layout ?: return@drawWithContent
                val shown = measurer.measure(time.value, style)
                val left = place.getHorizontalPosition(time.range.first, usePrimaryDirection = true)
                val baseline = place.getLineBaseline(place.getLineForOffset(time.range.first))
                drawText(shown, color, Offset(left, baseline - shown.firstBaseline))
            },
        color = color,
        textAlign = textAlign,
        onTextLayout = { layout = it },
        style = style,
    )
}
