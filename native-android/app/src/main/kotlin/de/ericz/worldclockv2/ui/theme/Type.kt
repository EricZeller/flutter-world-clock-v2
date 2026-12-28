package de.ericz.worldclockv2.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextMotion
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import de.ericz.worldclockv2.R
import kotlin.math.roundToInt

/**
 * A font of the app and how far it reaches above and below the baseline, as a multiple of the font
 * size.
 */
enum class AppFont(val family: FontFamily, val ascent: Float, val descent: Float) {
    /** The weights 500 and 600 of the font look the same. */
    RedHatDisplay(
        FontFamily(
            Font(R.font.red_hat_display_regular, FontWeight.Normal),
            Font(R.font.red_hat_display_medium, FontWeight.Medium),
            Font(R.font.red_hat_display_medium, FontWeight.SemiBold),
            Font(R.font.red_hat_display_bold, FontWeight.Bold),
        ),
        ascent = 1.018f,
        descent = 0.305f,
    ),

    /** For the names of cities and the titles of pages. */
    Pacifico(FontFamily(Font(R.font.pacifico)), ascent = 1.303f, descent = 0.453f),
}

/**
 * The text styles of Flutter's Material 3 theme, with the [height] of a line as a multiple of the
 * font size.
 *
 * A `TextStyle(fontSize: 20)` in Flutter changes only the size and keeps the rest of the style
 * around it, such as its letter spacing and line height. That style depends on the place, and is
 * the role to give [textStyle] for a text there:
 *
 * - page, card, sheet, content of a dialog or snack bar, subtitle of a list tile: [BodyMedium], see
 *   [bodyText]
 * - title of an app bar: [TitleLarge]; of a dialog: [HeadlineSmall]
 * - title of a list tile: [BodyLarge], in a popup menu [LabelLarge]; leading and trailing text:
 *   [LabelSmall]
 * - buttons and items of a popup menu: [LabelLarge]; dropdown buttons and their items:
 *   [TitleMedium]
 */
enum class TextRole(
    val fontSize: Float,
    val height: Float,
    val letterSpacing: Float,
    val weight: FontWeight = FontWeight.Normal,
) {
    DisplayLarge(57f, 1.12f, -0.25f),
    DisplayMedium(45f, 1.16f, 0f),
    DisplaySmall(36f, 1.22f, 0f),
    HeadlineLarge(32f, 1.25f, 0f),
    HeadlineMedium(28f, 1.29f, 0f),
    HeadlineSmall(24f, 1.33f, 0f),
    TitleLarge(22f, 1.27f, 0f),
    TitleMedium(16f, 1.5f, 0.15f, FontWeight.Medium),
    TitleSmall(14f, 1.43f, 0.1f, FontWeight.Medium),
    BodyLarge(16f, 1.5f, 0.5f),
    BodyMedium(14f, 1.43f, 0.25f),
    BodySmall(12f, 1.33f, 0.4f),
    LabelLarge(14f, 1.43f, 0.1f, FontWeight.Medium),
    LabelMedium(12f, 1.33f, 0.5f, FontWeight.Medium),
    LabelSmall(11f, 1.45f, 0.5f, FontWeight.Medium),
}

/** A `TextStyle` without a color that Flutter merges into the style of a page, see [TextRole]. */
@Composable
@ReadOnlyComposable
fun bodyText(
    fontSize: Float = TextRole.BodyMedium.fontSize,
    weight: FontWeight = FontWeight.Normal,
    font: AppFont = AppFont.RedHatDisplay,
    letterSpacing: Float = TextRole.BodyMedium.letterSpacing,
): TextStyle = textStyle(TextRole.BodyMedium, fontSize, weight, font, letterSpacing = letterSpacing)

/**
 * A `TextStyle` without a color that Flutter merges into the style of its place, see [TextRole].
 */
@Composable
@ReadOnlyComposable
fun textStyle(
    role: TextRole,
    fontSize: Float = role.fontSize,
    weight: FontWeight = role.weight,
    font: AppFont = AppFont.RedHatDisplay,
    height: Float = role.height,
    letterSpacing: Float = role.letterSpacing,
): TextStyle = LocalDensity.current
    .textStyle(role, fontSize, weight, font, height, letterSpacing, LocalMaxTextScale.current)

/**
 * The style laid out as in Flutter, with the letters at most [maxScale] times as big as its
 * [fontSize].
 *
 * In Flutter the font size of the system enlarges only the letters, not the space between them, and
 * each line and its baseline are at whole dp: the height is spread evenly above and below the
 * letters. Compose instead rounds to pixels, and gives a line less height than the font asks for
 * only if its first and last line are trimmed.
 */
internal fun Density.textStyle(
    role: TextRole,
    fontSize: Float = role.fontSize,
    weight: FontWeight = role.weight,
    font: AppFont = AppFont.RedHatDisplay,
    height: Float = role.height,
    letterSpacing: Float = role.letterSpacing,
    maxScale: Float = Float.POSITIVE_INFINITY,
    letters: Dp = textSize(fontSize, maxScale),
): TextStyle {
    val size = letters.toPx()
    fun wholeDp(multiple: Float) = ((multiple * letters.value).roundToInt() * density).roundToInt()
    val lineHeight = wholeDp(height)
    val baseline = wholeDp((height + font.ascent - font.descent) / 2)
    val ascent = (font.ascent * size).roundToInt()
    val leading = lineHeight - ascent - (font.descent * size).roundToInt()
    // Between two pixels, so that Compose rounds to the intended one.
    val above = if (leading == 0) 0.5f else (baseline - ascent + 0.5f) / leading
    return TextStyle(
        fontSize = letters.toSp(),
        fontWeight = weight,
        fontFamily = font.family,
        letterSpacing = letterSpacing.dp.toSp(),
        lineHeight = ((lineHeight - 0.5f) / size).em,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment((if (leading < 0) 1 - above else above).coerceIn(0f, 1f)),
            trim = if (leading < 0) LineHeightStyle.Trim.Both else LineHeightStyle.Trim.None,
            mode = LineHeightStyle.Mode.Tight,
        ),
        // Places letters between pixels like Flutter, not at whole ones.
        textMotion = TextMotion.Animated,
    ).let { if (role == TextRole.BodyLarge) it.breakingAtHyphens() else it }
}

/**
 * Breaks a long title like "Widget-Einstellungen" or "Port-au-Prince" after a hyphen, as Flutter does.
 * Android otherwise breaks it anywhere, as it leaves hyphens to the hyphenation. Without a language that
 * has no other places for them. Not for all texts, as Flutter does not break "UTC-10:00" in the details
 * of a city.
 */
fun TextStyle.breakingAtHyphens() = copy(hyphens = Hyphens.Auto, localeList = LocaleList("und"))

internal fun Density.typography(maxScale: Float): Typography {
    fun style(role: TextRole) = textStyle(role, maxScale = maxScale)
    return Typography(
        displayLarge = style(TextRole.DisplayLarge),
        displayMedium = style(TextRole.DisplayMedium),
        displaySmall = style(TextRole.DisplaySmall),
        headlineLarge = style(TextRole.HeadlineLarge),
        headlineMedium = style(TextRole.HeadlineMedium),
        headlineSmall = style(TextRole.HeadlineSmall),
        titleLarge = style(TextRole.TitleLarge),
        titleMedium = style(TextRole.TitleMedium),
        titleSmall = style(TextRole.TitleSmall),
        bodyLarge = style(TextRole.BodyLarge),
        bodyMedium = style(TextRole.BodyMedium),
        bodySmall = style(TextRole.BodySmall),
        labelLarge = style(TextRole.LabelLarge),
        labelMedium = style(TextRole.LabelMedium),
        labelSmall = style(TextRole.LabelSmall),
    )
}
