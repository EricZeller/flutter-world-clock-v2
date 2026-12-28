package de.ericz.worldclockv2.ui.components

private val hyphenInName = Regex("(?<=\\p{L})-(?=\\p{L})")

/**
 * [name] as it has to be drawn to be broken after a hyphen, as Flutter does. For Android
 * "Port-au-Prince" is a single word, which it breaks anywhere where the line is too short for it. The
 * space added has no width.
 */
fun breakableAtHyphens(name: String): String = name.replace(hyphenInName, "-\u200B")
