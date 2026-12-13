package uk.hideapp.hide

import android.icu.number.NumberFormatter
import android.icu.text.NumberFormat
import android.os.Build
import java.util.Locale

/**
 * [number] as the language writes it, as the iPhone writes it: grouped from the size at which the
 * language groups, so «2560» in Portuguese and Spanish and «2,560» in English. Before Android 11
 * the system groups every number of four digits or more.
 */
fun formatCount(number: Int, locale: Locale = Locale.getDefault()): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        NumberFormatter.withLocale(locale).grouping(NumberFormatter.GroupingStrategy.AUTO).format(number).toString()
    } else {
        NumberFormat.getIntegerInstance(locale).format(number.toLong())
    }
