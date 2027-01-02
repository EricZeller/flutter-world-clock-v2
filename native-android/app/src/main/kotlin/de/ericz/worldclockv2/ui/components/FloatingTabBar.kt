package de.ericz.worldclockv2.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.ui.emphasized
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.textStyle

/** A destination in [FloatingTabBar] or [TabRail]. */
data class TabItem(
    @param:DrawableRes val icon: Int,
    @param:DrawableRes val selectedIcon: Int,
    val label: String,
)

/**
 * A Material 3 Expressive floating pill bottom navigation bar for compact screens. Pages draw behind it; its
 * height includes what it keeps clear itself, the system bar below it.
 */
@Composable
fun FloatingTabBar(
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    items: List<TabItem>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val screenEdges = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(screenEdges.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .widthIn(max = 420.dp)
                .heightIn(min = 64.dp)
                .flutterShadow(4.dp, CircleShape, Color.Black.copy(alpha = 0.25f))
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), CircleShape)
                // A touch beside the tabs is not for the page behind.
                .pointerInput(Unit) {}
                .selectableGroup()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                BarDestination(
                    item = item,
                    isSelected = index == selectedIndex,
                    onClick = tapOnTab { onSelected(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BarDestination(item: TabItem, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant
    val selection by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 220, easing = easeOutCubic),
        label = "selection",
    )
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier.selectable(isSelected, interactions, indication = null, role = Role.Tab, onClick = onClick),
    ) {
        // Below the color of the tab, so the selected one shows none.
        Spacer(Modifier.matchParentSize().clip(CircleShape).indication(interactions, LocalIndication.current))
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.secondaryContainer.fromTransparent(selection), RoundedCornerShape(24.dp))
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painter = painterResource(if (isSelected) item.selectedIcon else item.icon),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = foreground,
            )
            Spacer(Modifier.height(2.dp))
            // The scale is limited as in Material's navigation bar; a label that is still too long shrinks.
            ProvideTextScale(maxScale = 1.3f) {
                FitScaleDown {
                    Text(
                        text = item.label,
                        color = foreground,
                        maxLines = 1,
                        style = textStyle(
                            TextRole.LabelSmall,
                            weight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * The same destinations at the side of wider screens: Flutter's `NavigationRail` with all labels. It keeps
 * clear of the system bars, the keyboard and a cutout on its side, and scrolls if it is too high then.
 */
@Composable
fun TabRail(
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    items: List<TabItem>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
            )
            .padding(top = 8.dp)
            .verticalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items.forEachIndexed { index, item ->
            RailDestination(item, index == selectedIndex, tapOnTab { onSelected(index) })
        }
    }
}

@Composable
private fun RailDestination(item: TabItem, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val selection by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = LinearEasing),
        label = "selection",
    )
    // The indicator does not fade: the old one is gone after half the time, still almost as wide as before.
    val presence by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 100, easing = LinearEasing),
        label = "presence",
    )
    val interactions = remember { MutableInteractionSource() }
    Column(
        Modifier
            .selectable(isSelected, interactions, indication = null, role = Role.Tab, onClick = onClick)
            .widthIn(min = 80.dp)
            .padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(width = 56.dp, height = 32.dp), contentAlignment = Alignment.Center) {
            Spacer(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 0.4f + 0.6f * emphasized.transform(selection)
                        alpha = if (presence > 0f) 1f else 0f
                    }
                    .background(colors.secondaryContainer, CircleShape),
            )
            // The grey of everything that is pressed, and a wave in the primary color.
            Spacer(
                Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .indication(interactions, LocalIndication.current)
                    .indication(interactions, ripple(color = colors.primary)),
            )
            Icon(
                painter = painterResource(if (isSelected) item.selectedIcon else item.icon),
                contentDescription = null,
                tint = if (isSelected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.label,
            color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            style = textStyle(
                TextRole.LabelMedium,
                weight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}

/** Every tap can be felt, also one on the selected tab. */
@Composable
private fun tapOnTab(onTap: () -> Unit): () -> Unit {
    val haptics = rememberHaptics()
    return {
        haptics.selectionClick()
        onTap()
    }
}

/** Flutter's `Curves.easeOutCubic`; the one of Compose is another curve. */
private val easeOutCubic = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

/** The color on the way from Flutter's `Colors.transparent`, which is black. */
private fun Color.fromTransparent(share: Float) = Color(red * share, green * share, blue * share, share)
