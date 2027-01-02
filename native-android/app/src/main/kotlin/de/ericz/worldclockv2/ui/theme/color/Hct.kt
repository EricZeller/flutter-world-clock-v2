/*
 * Copyright 2021 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Changed: translated to Kotlin from the Dart package material_color_utilities 0.13.0
 * (Cam16, HctSolver, ViewingConditions, ColorUtils, Blend) and reduced to what this app uses.
 */
package de.ericz.worldclockv2.ui.theme.color

import de.ericz.worldclockv2.util.dartRound
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A color by hue in degrees, chroma (how colorful it is) and tone (how light it is, from 0 to 100).
 */
class Hct(val hue: Double, val chroma: Double, val tone: Double)

/** The hue, chroma and tone of [argb], whose alpha does not matter. */
fun hctOf(argb: Int): Hct {
    val linear = DoubleArray(3) { linearized((argb shr (16 - 8 * it) and 255).toDouble()) }
    val xyz = linear * linearToXyz
    val (red, green, blue) = Viewing.adapted(xyz * xyzToCone)
    val a = (11 * red - 12 * green + blue) / 11
    val b = (red + green - 2 * blue) / 9
    val hue = (atan2(b, a) * 180 / PI).let { if (it < 0) it + 360 else it }

    val achromatic = (40 * red + 20 * green + blue) / 20 * Viewing.nbb
    val lightness = 100 * (achromatic / Viewing.aw).pow(Viewing.C * Viewing.z)
    val eccentricity = 0.25 * (cos((if (hue < 20.14) hue + 360 else hue) * PI / 180 + 2) + 3.8)
    val t = 50000.0 / 13 * eccentricity * Viewing.nbb * sqrt(a * a + b * b) /
        ((20 * red + 20 * green + 21 * blue) / 20 + 0.305)
    val chroma = t.pow(0.9) * Viewing.chromaFactor * sqrt(lightness / 100)
    return Hct(hue, chroma, tone = toneOf(xyz[1]))
}

/**
 * The color with this [hue], [chroma] and [tone]. If a screen cannot show it, the hue and tone are
 * kept and the chroma is as high as possible.
 */
fun argbOf(hue: Double, chroma: Double, tone: Double): Int {
    val y = luminanceOf(tone)
    if (chroma < 0.0001 || tone < 0.0001 || tone > 99.9999) return argbOf(doubleArrayOf(y, y, y))
    val radians = hue.mod(360.0) / 180 * PI
    return argbOf(findColor(radians, chroma, y) ?: findMostColorful(radians, y))
}

/**
 * Shifts the hue of [argb] by up to 15 degrees towards the one of [source], so that both go well
 * together.
 */
fun harmonize(argb: Int, source: Int): Int {
    if (argb == source) return argb
    val from = hctOf(argb)
    val to = hctOf(source)
    val difference = 180 - abs(abs(from.hue - to.hue) - 180)
    val direction = if ((to.hue - from.hue).mod(360.0) <= 180) 1 else -1
    return argbOf(from.hue + minOf(difference * 0.5, 15.0) * direction, from.chroma, from.tone)
}

/** The surroundings in which a screen is looked at, the default ones of the color model CAM16. */
private object Viewing {
    const val C = 0.69
    private val background = luminanceOf(50.0) / 100
    val z = 1.48 + sqrt(background)
    val nbb = 0.725 / background.pow(0.2)
    val chromaFactor = (1.64 - 0.29.pow(background)).pow(0.73)

    private val white = doubleArrayOf(95.047, 100.0, 108.883) * xyzToCone
    private val fl: Double
    private val discount: DoubleArray
    val aw: Double

    init {
        val luminance = 200 / PI * background
        val k = 1 / (5 * luminance + 1)
        val k4 = k * k * k * k
        fl = k4 * luminance + 0.1 * (1 - k4) * (1 - k4) * (5 * luminance).pow(1.0 / 3)
        val d = 1 - 1 / 3.6 * exp((-luminance - 42) / 92)
        discount = DoubleArray(3) { d * (100 / white[it]) + 1 - d }
        val (red, green, blue) = adapted(white)
        aw = (40 * red + 20 * green + blue) / 20 * nbb
    }

    /** What the cones of an eye that is used to the light make of a color. */
    fun adapted(cone: DoubleArray) = DoubleArray(3) { adapt(fl * discount[it] * cone[it] / 100) }
}

private val xyzToCone = arrayOf(
    doubleArrayOf(0.401288, 0.650173, -0.051461),
    doubleArrayOf(-0.250268, 1.204414, 0.045854),
    doubleArrayOf(-0.002079, 0.048952, 0.953127),
)
private val linearToXyz = arrayOf(
    doubleArrayOf(0.41233895, 0.35762064, 0.18051042),
    doubleArrayOf(0.2126, 0.7152, 0.0722),
    doubleArrayOf(0.01932141, 0.11916382, 0.95034478),
)
private val linearToCone = arrayOf(
    doubleArrayOf(0.001200833568784504, 0.002389694492170889, 0.0002795742885861124),
    doubleArrayOf(0.0005891086651375999, 0.0029785502573438758, 0.0003270666104008398),
    doubleArrayOf(0.00010146692491640572, 0.0005364214359186694, 0.0032979401770712076),
)
private val coneToLinear = arrayOf(
    doubleArrayOf(1373.2198709594231, -1100.4251190754821, -7.278681089101213),
    doubleArrayOf(-271.815969077903, 559.6580465940733, -32.46047482791194),
    doubleArrayOf(1.9622899599665666, -57.173814538844006, 308.7233197812385),
)
private val linearToLuminance = linearToXyz[1]

private operator fun DoubleArray.times(matrix: Array<DoubleArray>) =
    DoubleArray(3) { this[0] * matrix[it][0] + this[1] * matrix[it][1] + this[2] * matrix[it][2] }

/** The amount of light, from 0 to 100, of a red, green or blue of 0 to 255. */
private fun linearized(component: Double): Double {
    val normalized = component / 255
    return 100 *
        if (normalized <= 0.040449936) normalized / 12.92 else ((normalized + 0.055) / 1.055).pow(2.4)
}

private fun delinearized(linear: Double): Double {
    val normalized = linear / 100
    return 255 * if (normalized <= 0.0031308) normalized * 12.92 else 1.055 * normalized.pow(1 / 2.4) - 0.055
}

private fun argbOf(linear: DoubleArray): Int {
    val (red, green, blue) = linear.map { delinearized(it).dartRound().toInt().coerceIn(0, 255) }
    return 255 shl 24 or (red shl 16) or (green shl 8) or blue
}

private const val LAB_E = 216.0 / 24389
private const val LAB_KAPPA = 24389.0 / 27

private fun luminanceOf(tone: Double): Double {
    val f = (tone + 16) / 116
    return 100 * if (f * f * f > LAB_E) f * f * f else (116 * f - 16) / LAB_KAPPA
}

private fun toneOf(luminance: Double): Double {
    val t = luminance / 100
    return 116 * (if (t > LAB_E) t.pow(1.0 / 3) else (LAB_KAPPA * t + 16) / 116) - 16
}

private fun adapt(cone: Double): Double {
    val power = abs(cone).pow(0.42)
    return sign(cone) * 400 * power / (power + 27.13)
}

private fun unadapt(adapted: Double): Double =
    sign(adapted) * maxOf(0.0, 27.13 * abs(adapted) / (400 - abs(adapted))).pow(1 / 0.42)

/** The color of this hue in radians, chroma and luminance, or `null` if a screen cannot show it. */
private fun findColor(hue: Double, chroma: Double, luminance: Double): DoubleArray? {
    val hueSin = sin(hue)
    val hueCos = cos(hue)
    val p1 = 0.25 * (cos(hue + 2) + 3.8) * (50000.0 / 13) * Viewing.nbb
    // Newton's method: the lightness that leads to the luminance.
    var lightness = sqrt(luminance) * 11
    for (round in 0..4) {
        val alpha = if (lightness == 0.0) 0.0 else chroma / sqrt(lightness / 100)
        val t = (alpha / Viewing.chromaFactor).pow(1 / 0.9)
        val p2 = Viewing.aw * (lightness / 100).pow(1 / Viewing.C / Viewing.z) / Viewing.nbb
        val gamma = 23 * (p2 + 0.305) * t / (23 * p1 + 11 * t * hueCos + 108 * t * hueSin)
        val a = gamma * hueCos
        val b = gamma * hueSin
        val linear = doubleArrayOf(
            unadapt((460 * p2 + 451 * a + 288 * b) / 1403),
            unadapt((460 * p2 - 891 * a - 261 * b) / 1403),
            unadapt((460 * p2 - 220 * a - 6300 * b) / 1403),
        ) * coneToLinear
        if (linear.any { it < 0 }) return null
        val found = linear[0] * linearToLuminance[0] + linear[1] * linearToLuminance[1] +
            linear[2] * linearToLuminance[2]
        if (found <= 0) return null
        if (round == 4 || abs(found - luminance) < 0.002) {
            return linear.takeIf { rgb -> rgb.all { it <= 100.01 } }
        }
        lightness -= (found - luminance) * lightness / (2 * found)
    }
    return null
}

/**
 * Halfway between a red, green or blue and the next one, where rounding begins to give the next.
 */
private val roundingLimits = DoubleArray(255) { linearized(it + 0.5) }

/**
 * The color of this hue in radians and luminance on the surface of the cube of all colors. It lies
 * on the edge [findEdge] returns, which is halved until its ends are the same color.
 */
private fun findMostColorful(hue: Double, luminance: Double): DoubleArray {
    var (left, right) = findEdge(hue, luminance)
    var leftHue = hueOf(left)
    for (axis in 0..2) {
        if (left[axis] == right[axis]) continue
        fun limitBelow(linear: Double) = floor(delinearized(linear) - 0.5).toInt()
        fun limitAbove(linear: Double) = ceil(delinearized(linear) - 0.5).toInt()
        val isRising = left[axis] < right[axis]
        var leftLimit = if (isRising) limitBelow(left[axis]) else limitAbove(left[axis])
        var rightLimit = if (isRising) limitAbove(right[axis]) else limitBelow(right[axis])
        while (abs(rightLimit - leftLimit) > 1) {
            val middleLimit = (leftLimit + rightLimit).floorDiv(2)
            val t = (roundingLimits[middleLimit] - left[axis]) / (right[axis] - left[axis])
            val middle = DoubleArray(3) { left[it] + (right[it] - left[it]) * t }
            val middleHue = hueOf(middle)
            if (isBetween(leftHue, hue, middleHue)) {
                right = middle
                rightLimit = middleLimit
            } else {
                left = middle
                leftHue = middleHue
                leftLimit = middleLimit
            }
        }
    }
    return DoubleArray(3) { (left[it] + right[it]) / 2 }
}

/**
 * The colors of one luminance are a slice through the cube of all colors. Returns the ends of the
 * edge of the slice that has the hue.
 */
private fun findEdge(hue: Double, luminance: Double): Pair<DoubleArray, DoubleArray> {
    val corners = (0..11).mapNotNull { cornerOfSlice(luminance, it) }
    var left = corners.first()
    var right = left
    var leftHue = hueOf(left)
    var rightHue = leftHue
    for ((index, corner) in corners.withIndex().drop(1)) {
        val cornerHue = hueOf(corner)
        if (index > 1 && !isBetween(leftHue, cornerHue, rightHue)) continue
        if (isBetween(leftHue, hue, cornerHue)) {
            right = corner
            rightHue = cornerHue
        } else {
            left = corner
            leftHue = cornerHue
        }
    }
    return left to right
}

/**
 * Where the slice of this luminance meets one of the twelve edges of the cube, or `null` if it does
 * not.
 */
private fun cornerOfSlice(luminance: Double, edge: Int): DoubleArray? {
    val axis = edge / 4
    val second = (axis + 1) % 3
    val third = (axis + 2) % 3
    val corner = DoubleArray(3)
    corner[second] = if (edge % 4 <= 1) 0.0 else 100.0
    corner[third] = if (edge % 2 == 0) 0.0 else 100.0
    corner[axis] = (luminance - corner[second] * linearToLuminance[second] -
        corner[third] * linearToLuminance[third]) / linearToLuminance[axis]
    return corner.takeIf { corner[axis] in 0.0..100.0 }
}

private fun hueOf(linear: DoubleArray): Double {
    val (red, green, blue) = (linear * linearToCone).map(::adapt)
    return atan2((red + green - 2 * blue) / 9, (11 * red - 12 * green + blue) / 11)
}

/** Whether a turn from the hue [start] to the hue [end] passes [hue]. */
private fun isBetween(start: Double, hue: Double, end: Double): Boolean =
    (hue - start + PI * 8).mod(PI * 2) < (end - start + PI * 8).mod(PI * 2)
