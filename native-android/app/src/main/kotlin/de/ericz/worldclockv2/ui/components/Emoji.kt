package de.ericz.worldclockv2.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle

/** An emoji that only decorates what is written beside it, so screen readers leave it out. */
@Composable
fun Emoji(symbol: String, style: TextStyle) = Box(Modifier.clearAndSetSemantics {}) { Text(symbol, style = style) }
