package me.shutterspeedlabs.prayasnow.ui

import me.shutterspeedlabs.prayasnow.data.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Scores are stored in hundredths so a 1/3 penalty stays exact. */
fun formatMarks(hundredths: Int): String {
    val sign = if (hundredths < 0) "-" else ""
    val absolute = abs(hundredths)
    val whole = absolute / 100
    val fraction = absolute % 100
    return when {
        fraction == 0 -> "$sign$whole"
        fraction % 10 == 0 -> "$sign$whole.${fraction / 10}"
        else -> "$sign$whole.${fraction.toString().padStart(2, '0')}"
    }
}

fun formatClock(totalSeconds: Int): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val rest = seconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, rest)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, rest)
    }
}

fun formatStudyTime(minutes: Int): String {
    if (minutes < 60) return "${minutes}m"
    val hours = minutes / 60
    val rest = minutes % 60
    return if (rest == 0) "${hours}h" else "${hours}h ${rest}m"
}

fun formatDate(epochMs: Long): String {
    val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    return date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
}

fun formatShortDate(epochMs: Long): String {
    val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when {
        date == today -> "Today"
        date == today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
    }
}

fun formatSeconds(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val minutes = safe / 60
    val rest = safe % 60
    return when {
        minutes == 0 -> "${rest}s"
        rest == 0 -> "${minutes}m"
        else -> "${minutes}m ${rest}s"
    }
}

fun Test.durationLabel(): String = if (timed) "${durationMinutes} min" else "Untimed"

fun Test.negativeLabel(): String =
    if (hasNegativeMarking) "-${negativeMarkingPercent}% marking" else "No negative marking"
