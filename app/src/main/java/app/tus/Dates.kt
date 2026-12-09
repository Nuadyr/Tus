package app.tus

import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

private const val MILLIS_PER_MINUTE = 60_000

/** Locale-aware date for the list and editor headers (presentation only). */
fun formatDate(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))

/** The device's UTC offset at [millis], handed to the C# core so exports show the writer's local time. */
fun utcOffsetMinutesAt(millis: Long = System.currentTimeMillis()): Int =
    TimeZone.getDefault().getOffset(millis) / MILLIS_PER_MINUTE
