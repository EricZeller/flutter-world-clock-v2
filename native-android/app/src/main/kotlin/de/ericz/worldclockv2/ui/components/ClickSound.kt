package de.ericz.worldclockv2.ui.components

import android.view.SoundEffectConstants
import android.view.View

/** The sound of a tap on something that is no `clickable`. Those make it themselves, as in Flutter. */
fun View.playClickSound() = playSoundEffect(SoundEffectConstants.CLICK)

@Deprecated("A clickable makes the sound itself, this only doubled it.", ReplaceWith("onClick"))
fun withClickSound(onClick: () -> Unit): () -> Unit = onClick
