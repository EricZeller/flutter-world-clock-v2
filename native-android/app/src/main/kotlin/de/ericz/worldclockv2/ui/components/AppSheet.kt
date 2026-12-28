package de.ericz.worldclockv2.ui.components

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Ease
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import de.ericz.worldclockv2.R
import de.ericz.worldclockv2.ui.LocalPageInsets
import de.ericz.worldclockv2.ui.shell.TrackModal
import de.ericz.worldclockv2.ui.theme.ProvideTextScale
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Flutter's modal bottom sheet with a drag handle: as high as its content, but not higher than up to
 * the status bar, and at most 640 dp wide.
 *
 * The finger moves the sheet together with content that fits. Where the content scrolls, only the
 * handle moves the sheet. Material's own sheet for Compose follows in both cases, shrinks with the
 * back gesture and does not brighten the page while it is dragged down.
 */
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val motion = remember(scope) { SheetMotion(scope) { currentOnDismiss() } }
    LaunchedEffect(motion) { motion.open() }
    TrackModal(motion::close)

    // Of the page, as the window of the sheet only learns its own after it was drawn once.
    val insets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Dialog(
        onDismissRequest = motion::close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        PlainWindow()
        ProvideTextScale {
            CompositionLocalProvider(
                LocalPageInsets provides WindowInsets(0),
                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
            ) {
                Box(Modifier.fillMaxSize()) {
                    Scrim(motion)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                        contentAlignment = Alignment.BottomCenter,
                    ) { Sheet(motion, content) }
                    BlackNavigationBar(insets)
                }
            }
        }
    }
}

/** Neither darkens the page nor moves by itself, and leaves the icons of the system bars as they are. */
@Composable
private fun PlainWindow() {
    val window = (LocalView.current.parent as DialogWindowProvider).window
    val page = LocalActivity.current?.window
    SideEffect {
        window.setDimAmount(0f)
        window.setWindowAnimations(0)
        if (page != null) {
            val icons = WindowCompat.getInsetsController(page, page.decorView)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = icons.isAppearanceLightStatusBars
                isAppearanceLightNavigationBars = icons.isAppearanceLightNavigationBars
            }
        }
    }
}

/** Flutter's `Colors.black54`. */
private val scrimColor = Color(0x8A000000)

@Composable
private fun Scrim(motion: SheetMotion) = Spacer(
    Modifier
        .fillMaxSize()
        .drawBehind { drawRect(scrimColor, alpha = motion.scrimOpacity) }
        .pointerInput(motion) { detectTapGestures { motion.close() } },
)

@Composable
private fun Sheet(motion: SheetMotion, content: @Composable () -> Unit) {
    val flingVelocity = with(LocalDensity.current) { 700.dp.toPx() }
    Box(
        Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val sheet = measurable.measure(constraints)
                motion.height = sheet.height
                layout(sheet.width, sheet.height) { sheet.place(0, motion.offset) }
            }
            .draggable(
                state = rememberDraggableState(motion::drag),
                orientation = Orientation.Vertical,
                onDragStopped = { velocity -> motion.release(velocity, isFling = velocity > flingVelocity) },
            )
            .background(
                MaterialTheme.colorScheme.surfaceContainerLow,
                RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        DragHandle(motion::close)
        Box(Modifier.padding(top = 48.dp)) { content() }
    }
}

/** A button for screen readers. The finger drags it, a tap does nothing. */
@Composable
private fun DragHandle(onDismiss: () -> Unit) {
    val label = stringResource(R.string.dismiss)
    Box(
        Modifier
            .size(48.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick {
                    onDismiss()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            Modifier
                .size(width = 32.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        )
    }
}

/** Before Android 15 this bar of the app is black, see `MainActivity`, and the sheet would cover it. */
@Composable
private fun BoxScope.BlackNavigationBar(insets: WindowInsets) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    Spacer(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .windowInsetsBottomHeight(insets)
            .background(Color.Black),
    )
}

/** Moves the sheet in time or with the finger, with the durations, curves and limits of Flutter. */
private class SheetMotion(private val scope: CoroutineScope, private val onClosed: () -> Unit) {
    /** From closed (0) to open (1): the share of the time that has passed, or where the finger is. */
    private var progress by mutableFloatStateOf(0f)

    /** Whether the sheet is where [progress] says, instead of on a curve along with it. */
    private var followsFinger by mutableStateOf(false)
    private var isClosing = false
    private var movement: Job? = null

    /** Of the sheet in pixels. */
    var height = 0

    /** How far down the sheet is from where it is open. */
    val offset: Int
        get() {
            val visible = if (followsFinger) progress else LinearOutSlowInEasing.transform(progress)
            return ((1 - visible) * height).roundToInt()
        }

    val scrimOpacity: Float get() = Ease.transform(progress)

    fun open() = move(1f, tween(OPENING_MILLIS, easing = LinearEasing))

    /** Takes less time if the sheet is not fully open yet. */
    fun close() = leave(0f, tween((CLOSING_MILLIS * progress).roundToInt(), easing = LinearEasing))

    fun drag(distance: Float) {
        if (isClosing || height == 0) return
        movement?.cancel()
        followsFinger = true
        progress = (progress - distance / height).coerceIn(0f, 1f)
    }

    /** The finger was lifted while it moved down with [velocity], in pixels per second. */
    fun release(velocity: Float, isFling: Boolean) {
        if (isClosing || height == 0) return
        if (isFling || progress < 0.5f) {
            leave(BEYOND_CLOSED, fling, if (isFling) -velocity / height else -1f)
        } else {
            val millis = (OPENING_MILLIS * (1 - progress)).roundToInt()
            move(1f, tween(millis, easing = LinearOutSlowInEasing)) { followsFinger = false }
        }
    }

    private fun leave(target: Float, animation: AnimationSpec<Float>, velocity: Float = 0f) {
        if (isClosing) return
        isClosing = true
        move(target, animation, velocity, onClosed)
    }

    private fun move(target: Float, animation: AnimationSpec<Float>, velocity: Float = 0f, then: () -> Unit = {}) {
        movement?.cancel()
        movement = scope.launch {
            animate(progress, target, velocity, animation) { value, _ -> progress = value.coerceIn(0f, 1f) }
            then()
        }
    }

    private companion object {
        const val OPENING_MILLIS = 250
        const val CLOSING_MILLIS = 200

        /** A spring gets slow at its end, which is therefore a bit further than the sheet can go. */
        const val BEYOND_CLOSED = -0.01f
        val fling = spring(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = 0.01f)
    }
}
