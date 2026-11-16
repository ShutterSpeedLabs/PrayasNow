package app.shutterspeedlabs.prayasnow.data

/**
 * Spaced repetition scheduling (a simplified SM-2).
 *
 * Pure arithmetic over a [ReviewItem], so every rule is unit-tested (`ReviewSchedulingTest`)
 * rather than observed over weeks on a device. Nothing here touches Room or Firestore.
 *
 * The point of the exercise is *timing*: a question reviewed just before it is about to be
 * forgotten is worth more than one reviewed while it is still fresh, and far more than one
 * reviewed after it has been forgotten.
 */

/**
 * Grade the student gives themselves after seeing the answer.
 *
 * [AGAIN] means "I could not recall it" and is the only grade that resets the interval; the
 * others stretch it by increasing amounts, which is what makes a well-known item come back
 * months later and a shaky one come back tomorrow.
 */
enum class ReviewGrade(val value: Int) {
    AGAIN(0),
    HARD(1),
    GOOD(2),
    EASY(3);

    companion object {
        fun from(value: Int?): ReviewGrade = entries.firstOrNull { it.value == value } ?: GOOD
    }
}

/**
 * Returns the next schedule for [item] at [nowMs].
 *
 * The rules, in order of importance:
 *  - **AGAIN** drops the ease factor, counts a lapse, and brings the item back within
 *    minutes (never "tomorrow"), because a forgotten item must be seen again in the same
 *    sitting to have any effect.
 *  - The first successful recall has no interval to multiply, so it is a fixed short step.
 *  - Afterwards the interval is multiplied by ease, then adjusted by grade: HARD shortens it
 *    to 60%, EASY lengthens it to 130%.
 *  - Ease is clamped to 1.3–2.8 so a bad run cannot make the item impossible or a good run
 *    make it trivially easy forever.
 */
fun scheduleNext(item: ReviewItem, grade: ReviewGrade, nowMs: Long): ReviewItem {
    if (grade == ReviewGrade.AGAIN) {
        val ease = (item.ease - EASE_PENALTY).coerceAtLeast(MIN_EASE)
        return item.copy(
            ease = ease,
            intervalDays = 0,
            dueAtMs = nowMs + RELEARN_MS,
            lastReviewedAtMs = nowMs,
            lapses = item.lapses + 1
        )
    }

    val eased = item.ease + when (grade) {
        ReviewGrade.HARD -> -EASE_BONUS_HARD
        ReviewGrade.GOOD -> 0.0
        ReviewGrade.EASY -> EASE_BONUS_EASY
        ReviewGrade.AGAIN -> 0.0
    }
    val ease = eased.coerceIn(MIN_EASE, MAX_EASE)

    // No interval yet: the first recall is a short step, and it is the only one that is
    // fixed rather than derived, so a new item cannot jump straight to a month.
    val baseDays: Double = if (item.intervalDays <= 0) {
        FIRST_INTERVAL_DAYS.toDouble()
    } else {
        item.intervalDays.toDouble()
    }
    val factor: Double = when (grade) {
        ReviewGrade.HARD -> HARD_FACTOR
        ReviewGrade.GOOD -> 1.0
        ReviewGrade.EASY -> EASY_FACTOR
        ReviewGrade.AGAIN -> 1.0
    }
    val intervalDays = (baseDays * ease * factor)
        .toInt()
        .coerceIn(1, MAX_INTERVAL_DAYS)

    return item.copy(
        ease = ease,
        intervalDays = intervalDays,
        dueAtMs = nowMs + intervalDays.toLong() * MILLIS_PER_DAY,
        lastReviewedAtMs = nowMs,
        lapses = item.lapses
    )
}

/** Minutes a lapsed item waits before coming back, inside the same sitting. */
private const val RELEARN_MS = 10 * 60 * 1000L

/** Days added on the first successful recall; there is no interval to multiply yet. */
private const val FIRST_INTERVAL_DAYS = 1

/** Multipliers applied to the current interval by grade. */
private const val HARD_FACTOR: Double = 0.6
private const val EASY_FACTOR: Double = 1.3

/** How much each grade moves the ease factor. */
private const val EASE_PENALTY: Double = 0.2
private const val EASE_BONUS_HARD: Double = 0.15
private const val EASE_BONUS_EASY: Double = 0.15

/** Bounds on ease: below 1.3 an item comes back constantly; above 2.8 it never does. */
private const val MIN_EASE = 1.3
private const val MAX_EASE = 2.8

/** One year: beyond this the interval is not meaningfully different for a revision app. */
private const val MAX_INTERVAL_DAYS = 365

private const val MILLIS_PER_DAY = 86_400_000L