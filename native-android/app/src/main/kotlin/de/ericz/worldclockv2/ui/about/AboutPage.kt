package de.ericz.worldclockv2.ui.about

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.BuildConfig
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.components.AppBar
import de.ericz.worldclockv2.ui.components.AppBarTitle
import de.ericz.worldclockv2.ui.components.AppIconButton
import de.ericz.worldclockv2.ui.components.ListTile
import de.ericz.worldclockv2.ui.components.SnackBarHost
import de.ericz.worldclockv2.ui.components.rememberHaptics
import de.ericz.worldclockv2.ui.components.rememberSnackBars
import de.ericz.worldclockv2.ui.openInBrowser
import de.ericz.worldclockv2.ui.theme.AppFont
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.bodyText
import de.ericz.worldclockv2.ui.theme.textStyle

/** The version, the license and the sources of the data. */
@Composable
fun AboutPage(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = rememberHaptics()
    val scroll = rememberScrollState()
    val isScrolled by remember { derivedStateOf { scroll.value > 0 } }
    val snackBars = rememberSnackBars()
    val resources = LocalResources.current
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(colors.secondaryContainer)) {
            AppBar(
                title = {
                    AppBarTitle(
                        stringResource(R.string.about_this_app),
                        color = colors.onSecondaryContainer,
                        fontSize = 24f,
                        weight = FontWeight.Bold,
                    )
                },
                containerColor = colors.secondaryContainer,
                isScrolledUnder = isScrolled,
                navigationIcon = {
                    AppIconButton(
                        icon = R.drawable.ic_arrow_back,
                        label = stringResource(R.string.ok),
                        onClick = {
                            haptics.lightImpact()
                            onBack()
                        },
                        tooltip = null,
                    )
                },
            )
            CompositionLocalProvider(LocalContentColor provides colors.onSecondaryContainer) {
                Column(Modifier.verticalScroll(scroll).padding(16.dp)) {
                    Sections(onLinkFailed = { snackBars.show(resources.getString(R.string.link_failed, it)) })
                }
            }
        }
        SnackBarHost(snackBars, Modifier.align(Alignment.BottomCenter))
    }
}

/** [onLinkFailed] gets the address of a source that no app can open. */
@Composable
private fun Sections(onLinkFailed: (String) -> Unit) {
    val context = LocalContext.current
    Heading(R.string.app_title)
    Text(stringResource(R.string.current_version, BuildConfig.VERSION_NAME), style = bodyText(20f))
    Spacer(Modifier.height(20.dp))
    Paragraph(R.string.about_description)

    Divider()
    Heading(R.string.license)
    Spacer(Modifier.height(10.dp))
    Paragraph(R.string.license_description)

    Divider()
    Heading(R.string.data_sources)
    Spacer(Modifier.height(10.dp))
    Paragraph(R.string.data_sources_description)
    Spacer(Modifier.height(4.dp))
    for (source in dataSources) {
        DataSourceTile(source, onClick = { if (!context.openInBrowser(source.url)) onLinkFailed(source.url) })
    }

    Divider()
    Heading(R.string.contact)
    Spacer(Modifier.height(10.dp))
    Paragraph(R.string.contact_description)
}

@Composable
private fun Heading(@StringRes text: Int) =
    Text(stringResource(text), style = bodyText(24f, font = AppFont.Pacifico))

@Composable
private fun Paragraph(@StringRes text: Int) = Text(stringResource(text), style = bodyText(18f))

@Composable
private fun Divider() = HorizontalDivider(
    Modifier.padding(vertical = 29.dp),
    thickness = 2.dp,
    color = MaterialTheme.colorScheme.secondary,
)

private class DataSource(val name: String, @StringRes val credit: Int, val url: String)

/**
 * The data and fonts of others the app is made of, credited as their licenses ask, with the sites to
 * find them at. The same sources are listed in the README.
 */
private val dataSources = listOf(
    DataSource("GeoNames", R.string.geo_names_credit, "https://www.geonames.org"),
    DataSource("Unicode CLDR", R.string.cldr_credit, "https://cldr.unicode.org"),
    DataSource("IANA Time Zone Database", R.string.time_zones_credit, "https://www.iana.org/time-zones"),
    DataSource("flagpedia.net", R.string.flags_credit, "https://flagpedia.net"),
    DataSource("wttr.in", R.string.weather_credit, "https://wttr.in"),
    DataSource("Google Fonts", R.string.fonts_credit, "https://fonts.google.com"),
)

@Composable
private fun DataSourceTile(source: DataSource, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    ListTile(
        title = {
            Text(source.name, style = textStyle(TextRole.BodyLarge, fontSize = 18f, weight = FontWeight.Bold))
        },
        subtitle = { Text(stringResource(source.credit)) },
        trailing = {
            Icon(
                painterResource(R.drawable.ic_open_in_new),
                contentDescription = stringResource(R.string.open_website),
                tint = color,
            )
        },
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        textColor = color,
    )
}
