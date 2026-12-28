package de.ericz.worldclockv2.widget

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import de.ericz.worldclockv2.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

/** Tells how much room the clocks of a widget need, so that it can leave out what does not fit. */
class WidgetTexts(private val context: Context) {
    /**
     * Only from Android 8 to 10 launchers draw the widgets with the font of the app. Before, a layout cannot
     * name one, and later Android no longer lets them load it; both take that of the phone.
     */
    private val font: Typeface? =
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.O..Build.VERSION_CODES.Q) {
            ResourcesCompat.getFont(context, R.font.red_hat_display)
        } else {
            Typeface.DEFAULT
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textSize = MEASURED_SIZE }

    /**
     * The width of a TextClock with this [format] in dp, whatever the time and the day are: it goes on while
     * the widget is not updated.
     */
    fun width(format: String, size: Float, isBold: Boolean = false): Float {
        val clock = SimpleDateFormat(format, Locale.getDefault())
        paint.typeface = Typeface.create(font, if (isBold) Typeface.BOLD else Typeface.NORMAL)
        return moments.map(clock::format).distinct().maxOf(paint::measureText) * size / MEASURED_SIZE
    }

    private companion object {
        const val MEASURED_SIZE = 100f

        /** All weekdays in all months, at the times that take the most room, which are 00:00, 04:00 AM and 04:00 PM. */
        val moments: List<Date> = (Calendar.JANUARY..Calendar.DECEMBER).flatMap { month ->
            (20..26).map { day -> GregorianCalendar(2026, month, day, listOf(0, 4, 16)[day % 3], 0).time }
        }
    }
}
