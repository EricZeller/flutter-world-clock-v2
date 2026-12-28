package de.ericz.worldclockv2.ui.components

import android.view.SoundEffectConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalView

/** The sound of a tap, which Flutter's buttons and list tiles make and those of Compose do not. */
fun View.playClickSound() = playSoundEffect(SoundEffectConstants.CLICK)

/** [onClick] with the sound of a tap before it. */
@Composable
fun withClickSound(onClick: () -> Unit): () -> Unit {
    val view = LocalView.current
    return {
        view.playClickSound()
        onClick()
    }
}
