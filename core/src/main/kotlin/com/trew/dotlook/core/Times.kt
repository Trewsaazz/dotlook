package com.trew.dotlook.core

import android.content.Context
import android.text.format.DateFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Hours and minutes in the phone's 12 or 24 hour format. */
fun Context.timeFormat(): DateTimeFormatter = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm", Locale.getDefault())

/** Date format for a skeleton such as "EEEdMMM", ordered the way the current language does it. */
fun day(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), pattern), Locale.getDefault())

/** Spanish writes days and months in lower case; labels start with a capital. */
fun String.cap() = replaceFirstChar { it.uppercase() }
