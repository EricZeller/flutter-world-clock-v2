package de.ericz.worldclockv2.ui.map

/** On which side of its marker a label is. */
enum class LabelSide { Right, Left, Below, Above }

/**
 * Finds a side for each label where it does not cover another one. The
 * markers come in the order of their importance and so do their labels:
 * whoever is first chooses first and may cover the markers of those after it,
 * if there is no better side. Where no side is free there is no label, only
 * the marker.
 *
 * All sizes are in pixels on screen, apart from a common offset.
 */
class LabelPlaces(
    /** How far a label is from the middle of its marker. */
    private val start: Float,
    /** The space between two labels. */
    private val gap: Float,
    /** Where the map ends; labels do not go beyond. */
    private val mapWidth: Float,
    size: Int,
) {
    private val x = FloatArray(size)
    private val y = FloatArray(size)
    private val radius = FloatArray(size)
    private var markers = 0

    /** The left, top, right and bottom edge of each label. */
    private val labels = FloatArray(4 * size)
    private var labelsEnd = 0

    /** The marker of each label. */
    private val owners = IntArray(size)

    fun addMarker(x: Float, y: Float, radius: Float) {
        this.x[markers] = x
        this.y[markers] = y
        this.radius[markers++] = radius
    }

    /**
     * The side for a label of [width] x [height] at the [marker], in the order
     * they were added. One that [isNeeded] gets a side in any case, if need be
     * on top of other labels.
     */
    fun place(marker: Int, width: Float, height: Float, isNeeded: Boolean): LabelSide? {
        var best: LabelSide? = null
        var fewest = Int.MAX_VALUE
        for (side in LabelSide.entries) {
            val left = x[marker] + left(side, width)
            val top = y[marker] + top(side, height)
            if (left < 0 || left + width > mapWidth) continue
            var covered = coveredMarkers(marker, left, top, left + width, top + height)
            if (covered < 0 || coversLabel(left, top, left + width, top + height)) {
                if (!isNeeded) continue
                covered = NEVER_WITHOUT_NEED
            }
            if (covered < fewest) {
                best = side
                fewest = covered
            }
            if (covered == 0) break
        }
        if (best == null) return null
        val left = x[marker] + left(best, width)
        val top = y[marker] + top(best, height)
        owners[labelsEnd / 4] = marker
        labels[labelsEnd++] = left
        labels[labelsEnd++] = top
        labels[labelsEnd++] = left + width
        labels[labelsEnd++] = top + height
        return best
    }

    /** The marker whose label is at a point or at most [reach] away from it, or -1. */
    fun labelAt(x: Float, y: Float, reach: Float): Int {
        for (label in 0 until labelsEnd step 4) {
            if (x >= labels[label] - reach && x <= labels[label + 2] + reach &&
                y >= labels[label + 1] - reach && y <= labels[label + 3] + reach
            ) {
                return owners[label / 4]
            }
        }
        return -1
    }

    /** Where a label begins, seen from the middle of its marker. */
    fun left(side: LabelSide, width: Float) = when (side) {
        LabelSide.Right -> start
        LabelSide.Left -> -start - width
        LabelSide.Below, LabelSide.Above -> -width / 2
    }

    fun top(side: LabelSide, height: Float) = when (side) {
        LabelSide.Right, LabelSide.Left -> -height / 2
        LabelSide.Below -> start
        LabelSide.Above -> -start - height
    }

    private fun coversLabel(left: Float, top: Float, right: Float, bottom: Float): Boolean {
        for (label in 0 until labelsEnd step 4) {
            if (left < labels[label + 2] + gap && labels[label] < right + gap &&
                top < labels[label + 3] + gap && labels[label + 1] < bottom + gap
            ) {
                return true
            }
        }
        return false
    }

    /** How many markers a label of [own] would cover, or -1 if one of them is more important. */
    private fun coveredMarkers(own: Int, left: Float, top: Float, right: Float, bottom: Float): Int {
        var covered = 0
        for (marker in 0 until markers) {
            if (marker == own) continue
            val reach = radius[marker]
            if (x[marker] + reach <= left || x[marker] - reach >= right) continue
            if (y[marker] + reach <= top || y[marker] - reach >= bottom) continue
            if (marker < own) return -1
            covered++
        }
        return covered
    }

    private companion object {
        const val NEVER_WITHOUT_NEED = 10_000
    }
}
