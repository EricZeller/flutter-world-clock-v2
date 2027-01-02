package de.ericz.worldclockv2.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

// Flutter's `Curves` of these names. Those of Compose with the same names are other curves.

internal val easeOutCubic = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)
internal val easeInOutQuart = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
internal val easeInCirc = CubicBezierEasing(0.6f, 0.04f, 0.98f, 0.335f)
