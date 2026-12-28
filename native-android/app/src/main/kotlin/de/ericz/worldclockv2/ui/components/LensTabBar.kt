package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import de.ericz.worldclockv2.ui.theme.TextRole
import de.ericz.worldclockv2.ui.theme.ThemeExtras
import de.ericz.worldclockv2.ui.theme.mix
import de.ericz.worldclockv2.ui.theme.textStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * A Material 3 Expressive floating pill bottom navigation bar for compact screens, with a [lens] over the
 * selected tab that a finger can drag to another one. Pages draw behind the bar; its height includes what
 * it keeps clear itself, the system bar below it.
 *
 * @param onSelected may leave [selectedIndex] as it is, then the lens springs back
 */
@Composable
fun LensTabBar(
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    items: List<TabItem>,
    modifier: Modifier = Modifier,
    lens: Lens = remember(items.size) { Lens(selectedIndex, items.lastIndex) },
) {
    val colors = MaterialTheme.colorScheme
    val screenEdges = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val haptics = rememberHaptics()
    val currentIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelected by rememberUpdatedState(onSelected)

    LaunchedEffect(lens, selectedIndex, lens.releases) { lens.settleAt(selectedIndex) }
    LaunchedEffect(lens, lens.isHeld) { lens.followHold() }
    Box(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(screenEdges.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        TabsBelowLens(
            lens = lens,
            items = items,
            selectedIndex = selectedIndex,
            // Every tap can be felt, also one on the selected tab.
            onTap = { index ->
                haptics.selectionClick()
                onSelected(index)
            },
            modifier = Modifier
                .widthIn(max = 440.dp)
                .heightIn(min = 64.dp)
                .flutterShadow(4.dp, CircleShape, Color.Black.copy(alpha = 0.25f))
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh)
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), CircleShape)
                // A touch beside the tabs is not for the page behind.
                .pointerInput(Unit) {}
                .padding(6.dp)
                .dragLens(
                    lens = lens,
                    tabs = items.size,
                    onTick = haptics::selectionClick,
                    onRelease = { speed, tabWidth ->
                        val target = lens.release(speed, tabWidth, currentIndex)
                        if (target != currentIndex) currentOnSelected(target)
                    },
                ),
        )
    }
}

/**
 * Lets a finger drag the [lens] over the [tabs]. [onTick] is called when it takes hold of the lens and
 * whenever another tab is the nearest one, [onRelease] with the speed in dp per second and the width of a
 * tab in dp.
 *
 * The finger may leave the place of a tap in any direction: one that moves up from a tab takes the lens
 * along as well, since a tap ends there in Flutter and nothing but the lens is left to follow the finger.
 */
private fun Modifier.dragLens(
    lens: Lens,
    tabs: Int,
    onTick: () -> Unit,
    onRelease: (speed: Float, tabWidth: Float) -> Unit,
): Modifier = pointerInput(lens, tabs) {
    fun ticking(change: () -> Unit) {
        val before = lens.nearestIndex
        change()
        if (lens.nearestIndex != before) onTick()
    }
    try {
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val track = FingerTrack().apply { add(down) }
                var speed = 0f
                var isTakenAway = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        speed = track.speedAt(change.uptimeMillis, viewConfiguration.touchSlop)
                        isTakenAway = change.isConsumed
                        break
                    }
                    if (change.isConsumed) break
                    track.add(change)
                    val finger = change.position.x * tabs / size.width
                    if (lens.isHeld) {
                        ticking { lens.dragTo(finger) }
                    } else if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        lens.grab(finger)
                        onTick()
                    }
                    // The tab below the finger must not take the rest for a tap.
                    if (lens.isHeld) change.consume()
                }
                if (lens.isHeld) {
                    val letGo = { ticking { onRelease(speed / density, size.width / density / tabs) } }
                    // A finger that the system takes away lets go like one that is lifted. The same is told
                    // when the bar goes away, which ends this before it selects a tab.
                    if (isTakenAway) launch { letGo() } else letGo()
                }
            }
        }
    } finally {
        if (lens.isHeld) lens.drop()
    }
}

/**
 * The lens is between the tabs and their icons and names: it covers the wave of a tapped tab, but nothing
 * of what they show.
 */
@Composable
private fun TabsBelowLens(
    lens: Lens,
    items: List<TabItem>,
    selectedIndex: Int,
    onTap: (Int) -> Unit,
    modifier: Modifier,
) = Layout(
    contents = listOf(
        { items.forEachIndexed { index, item -> Tab(item.label, index == selectedIndex) { onTap(index) } } },
        { LensSurface(lens) },
        { items.forEachIndexed { index, item -> TabFace(item, lens, index) } },
    ),
    modifier = modifier.selectableGroup(),
) { (tabs, surface, faces), constraints ->
    val width = constraints.maxWidth
    val tabWidth = width.toFloat() / items.size
    fun edge(index: Int) = (index * tabWidth).roundToInt()

    // A name that had to shrink makes its tab lower than the others.
    val shownFaces = faces.mapIndexed { index, face ->
        face.measure(Constraints.fixedWidth(edge(index + 1) - edge(index)))
    }
    val shownTabs = tabs.zip(shownFaces) { tab, face ->
        tab.measure(Constraints.fixed(face.width, face.height))
    }
    val height = maxOf(constraints.minHeight, shownFaces.maxOf { it.height })
    val shownLens = surface.single().measure(Constraints.fixed(tabWidth.roundToInt(), height))
    layout(width, height) {
        shownTabs.forEachIndexed { index, tab -> tab.place(edge(index), (height - tab.height) / 2) }
        shownLens.placeWithLayer(0, 0) {
            translationX = lens.position * tabWidth
            scaleX = 1 + 0.05f * lens.lift
            scaleY = 1 + 0.08f * lens.lift
        }
        shownFaces.forEachIndexed { index, face -> face.place(edge(index), (height - face.height) / 2) }
    }
}

/** What can be tapped. Screen readers get its [name] and which tab is selected, not where the lens is. */
@Composable
private fun Tab(name: String, isSelected: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    Box(
        Modifier
            .selectable(isSelected, interactions, indication = null, role = Role.Tab, onClick = onClick)
            .semantics { text = AnnotatedString(name) },
    ) {
        // Round, though its corners can be tapped as well.
        Spacer(Modifier.fillMaxSize().clip(CircleShape).indication(interactions, LocalIndication.current))
    }
}

@Composable
private fun LensSurface(lens: Lens) {
    val color = MaterialTheme.colorScheme.secondaryContainer
    val rim = if (ThemeExtras.isDark) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
    Spacer(
        Modifier
            .boxShadow(
                blur = 10.dp,
                offset = 2.dp,
                shape = RoundedCornerShape(LENS_RADIUS),
                color = Color.Black.copy(alpha = 0.14f),
                strength = lens::lift,
            )
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = color.copy(alpha = 1 - 0.12f * lens.lift),
                    cornerRadius = CornerRadius(LENS_RADIUS.toPx()),
                )
                drawRoundRect(
                    color = rim.copy(alpha = 0.06f + 0.16f * lens.lift),
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(LENS_RADIUS.toPx() - stroke / 2),
                    style = Stroke(stroke),
                )
            },
    )
}

private val LENS_RADIUS = 26.dp

/** The icon and the name of a tab. They look the more selected and grow the more the lens covers the tab. */
@Composable
private fun TabFace(item: TabItem, lens: Lens, index: Int) {
    val colors = MaterialTheme.colorScheme
    val isCovered by remember(lens, index) { derivedStateOf { lens.coverOf(index) >= 0.5f } }
    // Read only when they are drawn, so nothing is composed again while the lens moves.
    val color = remember(lens, index, colors) {
        ColorProducer { mix(colors.onSurfaceVariant, colors.onSecondaryContainer, lens.coverOf(index)) }
    }
    Column(
        Modifier
            .clearAndSetSemantics {}
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .graphicsLayer {
                val scale = 1 + 0.08f * lens.coverOf(index) * lens.lift
                scaleX = scale
                scaleY = scale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(if (isCovered) item.selectedIcon else item.icon),
            tint = color,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(2.dp))
        // The scale is limited as in Material's navigation bar; a label that is still too long shrinks.
        ProvideTextScale(maxScale = 1.3f) {
            FitScaleDown {
                BasicText(
                    text = item.label,
                    style = textStyle(
                        TextRole.LabelSmall,
                        weight = if (isCovered) FontWeight.Bold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                    color = color,
                )
            }
        }
    }
}
