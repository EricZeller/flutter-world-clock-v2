package de.ericz.worldclockv2.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.SoundEffectOnInteraction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.ericz.worldclockv2.R
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Switch with icons in its thumb and haptic feedback on change. It looks and moves like the one of
 * Flutter, whose thumb can also be dragged.
 */
@Composable
fun SettingsSwitch(
    value: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes onIcon: Int = R.drawable.ic_check,
    @DrawableRes offIcon: Int = R.drawable.ic_close,
) {
    val haptics = rememberHaptics()
    val change by rememberUpdatedState { isOn: Boolean ->
        haptics.lightImpact()
        onChange(isOn)
    }
    val interactions = remember { MutableInteractionSource() }
    val isPressed by interactions.collectIsPressedAsState()
    val isDragged by interactions.collectIsDraggedAsState()
    val isFocused by interactions.collectIsFocusedAsState()

    val progress = remember { Animatable(if (value) 1f else 0f) }
    var followsFinger by remember { mutableStateOf(false) }
    LaunchedEffect(value, isDragged) {
        if (isDragged) return@LaunchedEffect
        val target = if (value) 1f else 0f
        val millis = TOGGLE_MILLIS * abs(target - progress.value)
        progress.animateTo(target, tween(millis.toInt(), easing = LinearEasing))
        followsFinger = false
    }
    val press = remember { Animatable(0f) }
    LaunchedEffect(isPressed || isDragged) {
        press.animateTo(if (isPressed || isDragged) 1f else 0f, tween(PRESS_MILLIS, easing = LinearEasing))
    }

    val scope = rememberCoroutineScope()
    val travel = with(LocalDensity.current) { SwitchLook.travel.toPx() }
    val look = SwitchLook(MaterialTheme.colorScheme, painterResource(onIcon), painterResource(offIcon))
    // Flutter's switch only vibrates.
    SoundEffectOnInteraction(enabled = false) {
        Spacer(
            modifier
                .toggleable(value, interactions, indication = null, role = Role.Switch) { change(it) }
                .draggable(
                    state = rememberDraggableState { delta ->
                        scope.launch { progress.snapTo((progress.value + delta / travel).coerceIn(0f, 1f)) }
                    },
                    orientation = Orientation.Horizontal,
                    interactionSource = interactions,
                    onDragStarted = { followsFinger = true },
                    // After the last movement, which waits in the scope as well.
                    onDragStopped = { scope.launch { if (progress.value >= 0.5f != value) change(!value) } },
                )
                .size(60.dp, 48.dp)
                .drawBehind {
                    val moment = SwitchMoment(
                        progress = progress.value,
                        press = press.value,
                        isOn = value,
                        isMoving = progress.isRunning,
                        followsFinger = followsFinger,
                        isFocused = isFocused,
                    )
                    with(look) { draw(moment) }
                },
        )
    }
}

private const val TOGGLE_MILLIS = 300
private const val PRESS_MILLIS = 100
