package app.shutterspeedlabs.prayasnow.data

import kotlin.math.roundToInt

/**
 * A student's standing on a test, computed on the device from their own attempts.
 *
 * The all-India variant of this is written by a Cloud Function (`functions/index.js`), which
 * needs the Blaze plan. On the free Spark plan there is no server to compute it, and the
 * honest substitute is a percentile over the attempts this device holds — not a claim about
 * students it has never seen.
 *
 * That distinction matters for what the UI is allowed to say. A percentile against the local
 * history is a statement about the student's own progress, so it is labelled that way; it is
 * never presented as an all-India rank, because that would be a fabrication.
 */
data class LocalStanding(
    /** Best percentage across the attempts considered, 0-100. */
    val bestPercent: Int,
    /** Share of the considered attempts this best score beat, 0-100. */
    val percentile: Int,
    /** How many attempts the percentile is drawn from. */
    val sampleSize: Int
) {
    /** True when there is too little history for a percentile to mean anything. */
    val isMeaningful: Boolean get() = sampleSize >= MIN_SAMPLE
}

/**
 * Percentile of [bestPercent] within [percents].
 *
 * Uses the "share strictly below" definition: a score beats every attempt it is better than,
 * and ties do not beat each other. That keeps the result stable when a student repeats the
 * same score, which is common in practice mode.
 *
 * An empty sample has no percentile, and returning 0 would read as "bottom of the field"
 * rather than "not enough data", so the caller checks [LocalStanding.isMeaningful] first.
 */
fun percentileWithin(bestPercent: Int, percents: List<Int>): Int {
    if (percents.isEmpty()) return 0
    val beaten = percents.count { it < bestPercent }
    return (beaten * 100.0 / percents.size).roundToInt()
}

/**
 * Standing for [attemptPercents] given the student's best percentage.
 *
 * The best attempt is part of the sample it is compared against, so a student with one
 * attempt is at the 0th percentile of one attempt. That is why [LocalStanding.isMeaningful]
 * exists: the number is arithmetically defined but not worth showing.
 */
fun localStanding(attemptPercents: List<Int>, bestPercent: Int = attemptPercents.maxOrNull() ?: 0): LocalStanding {
    val sample = attemptPercents
    return LocalStanding(
        bestPercent = bestPercent,
        percentile = percentileWithin(bestPercent, sample),
        sampleSize = sample.size
    )
}

/** Below this many attempts a percentile is arithmetic, not insight. */
const val MIN_SAMPLE = 5