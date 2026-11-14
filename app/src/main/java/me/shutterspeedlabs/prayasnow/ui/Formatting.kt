package me.shutterspeedlabs.prayasnow.ui

import me.shutterspeedlabs.prayasnow.data.Test
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import me.shutterspeedlabs.prayasnow.R
import me.shutterspeedlabs.prayasnow.data.TestMode
import me.shutterspeedlabs.prayasnow.data.TestType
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

@Composable
fun formatShortDate(epochMs: Long): String {
    val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when {
        date == today -> stringResource(R.string.date_today)
        date == today.minusDays(1) -> stringResource(R.string.date_yesterday)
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

@Composable
fun Test.durationLabel(): String =
    if (timed) stringResource(R.string.duration_minutes, durationMinutes)
    else stringResource(R.string.duration_untimed)

@Composable
fun TestMode.label(): String = stringResource(
    if (this == TestMode.EXAM) R.string.mode_exam else R.string.mode_practice
)

@Composable
fun TestType.label(): String = stringResource(
    when (this) {
        TestType.FULL_MOCK -> R.string.test_type_full_mock
        TestType.SECTIONAL -> R.string.test_type_sectional
        TestType.PREVIOUS_YEAR -> R.string.test_type_previous_year
        TestType.DAILY_QUIZ -> R.string.test_type_daily_quiz
        TestType.PRACTICE -> R.string.test_type_practice
    }
)

fun Test.negativeLabel(): String =
    if (hasNegativeMarking) "-${negativeMarkingPercent}% marking" else "No negative marking"
