package de.ericz.worldclockv2.ui.components

import android.view.SoundEffectConstants
import android.view.View

/**
 * The sound of a tap. What is `clickable` or `toggleable` makes it by itself; this is for an element that
 * listens for taps in another way.
 */
fun View.playClickSound() = playSoundEffect(SoundEffectConstants.CLICK)
