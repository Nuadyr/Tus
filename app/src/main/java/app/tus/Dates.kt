package app.tus

import java.text.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val MILLIS_PER_MINUTE = 60_000

/** Locale-aware date for the list and editor headers (presentation only). */
fun formatDate(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** The device's UTC offset at [millis], handed to the C# core so exports show the writer's local time. */
fun utcOffsetMinutesAt(millis: Long = System.currentTimeMillis()): Int =
    TimeZone.getDefault().getOffset(millis) / MILLIS_PER_MINUTE

/** Today on the device's calendar as yyyy-MM-dd, the key the C# core stores each check-in under. */
fun todayIso(): String = LocalDate.now().toString()

/** Short weekday name for a yyyy-MM-dd date, e.g. "Mon" (presentation only). */
fun weekdayShort(date: String): String =
    LocalDate.parse(date).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

/** Weekday and date for screen readers, e.g. "Monday, 7 Dec 2026". */
fun dateMedium(date: String): String {
    val parsed = LocalDate.parse(date)
    val weekday = parsed.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    return "$weekday, ${parsed.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))}"
}
