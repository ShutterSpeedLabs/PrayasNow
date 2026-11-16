package app.shutterspeedlabs.prayasnow.data

/**
 * Difficulty-adaptive practice.
 *
 * The other two learning features answer *what* to study (the mistake notebook) and *when* to
 * come back (spaced repetition). This answers *at what level*: a student who is 90% on medium
 * questions is wasting time there and needs hard ones, while a student failing hard questions
 * needs to consolidate at medium before being shown them again.
 *
 * Everything here is pure over the frozen attempt history, so the rules are unit-tested
 * (`AdaptivePracticeTest`) rather than observed over weeks.
 */

/** Accuracy in one difficulty band across every attempt. */
data class DifficultyAccuracy(
    val difficulty: String,
    val correct: Int,
    val incorrect: Int,
    val unattempted: Int
) {
    val attempted: Int get() = correct + incorrect
    val accuracyPercent: Int get() = if (attempted == 0) 0 else Math.round(correct * 100f / attempted)
}

/** Easy → hard, so band comparisons are a numeric distance rather than string surgery. */
private val BAND_ORDER = listOf("EASY", "MEDIUM", "HARD")

private fun bandIndex(difficulty: String): Int =
    BAND_ORDER.indexOf(difficulty.uppercase().trim()).let { if (it < 0) 1 else it }

/**
 * Accuracy per difficulty band, in easy → hard order, skipping bands with no attempts.
 *
 * A band with no attempts is omitted rather than reported as 0%: "you have never been shown a
 * hard question" is not the same claim as "you got every hard question wrong", and treating
 * them alike would make the adaptive engine refuse to ever introduce harder material.
 */
fun difficultyAccuracy(attempts: List<Attempt>): List<DifficultyAccuracy> {
    val byBand = LinkedHashMap<String, DifficultyAccuracy>()
    attempts.forEach { attempt ->
        attempt.questions.forEach { question ->
            val band = normalizeBand(question.difficulty)
            val response = attempt.responses[question.id]
            val selected = response?.selectedIndex ?: -1
            val current = byBand[band] ?: DifficultyAccuracy(band, 0, 0, 0)
            byBand[band] = when {
                selected < 0 -> current.copy(unattempted = current.unattempted + 1)
                selected == question.correctIndex -> current.copy(correct = current.correct + 1)
                else -> current.copy(incorrect = current.incorrect + 1)
            }
        }
    }
    return byBand.values.sortedBy { bandIndex(it.difficulty) }
}

/**
 * Maps a stored difficulty to one of the three bands, matching
 * `ContentPack.normalizeDifficulty`: an unknown value is data that got past validation, and
 * MEDIUM is the documented fallback. Keeping the raw string would let "TRICKY" and "MEDIUM"
 * become two separate bands that the engine then treats identically.
 */
private fun normalizeBand(difficulty: String): String {
    val band = difficulty.uppercase().trim()
    return if (band in BAND_ORDER) band else "MEDIUM"
}

/** The band a student should practise at next. */
fun targetDifficulty(
    attempts: List<Attempt>,
    masteryThreshold: Int = 75,
    minAttemptsPerBand: Int = 3
): String {
    val measured = difficultyAccuracy(attempts).filter { it.attempted >= minAttemptsPerBand }
    if (measured.isEmpty()) return DEFAULT_DIFFICULTY

    val allMastered = measured.all { it.accuracyPercent >= masteryThreshold }
    if (allMastered) {
        // Mastered the highest band they have been measured on: step up into the band above,
        // even though it has no measurements yet. That is the whole point of adaptive — the
        // student who is 100% on everything they have seen should not be handed the same
        // paper forever. Capped at HARD, which has nothing above it.
        val highest = measured.maxOf { bandIndex(it.difficulty) }
        return BAND_ORDER.getOrNull(highest + 1) ?: BAND_ORDER.last()
    }

    // Something is below the threshold, so the target is the highest band still mastered; if
    // none is, it is the easiest band they have actually met. A student failing everything is
    // not served by being shown the hardest paper.
    val mastered = measured
        .filter { it.accuracyPercent >= masteryThreshold }
        .maxByOrNull { bandIndex(it.difficulty) }
    val fallback = measured.minByOrNull { bandIndex(it.difficulty) }
    return mastered?.difficulty ?: fallback?.difficulty ?: DEFAULT_DIFFICULTY
}

/** How far [difficulty] is from [target], as a band distance. */
private fun bandDistance(difficulty: String, target: String): Int =
    kotlin.math.abs(bandIndex(difficulty) - bandIndex(target))

/**
 * Picks questions for an adaptive session.
 *
 * Order of preference:
 *  1. **Nearest the target band** — that is the whole point of adaptive practice.
 *  2. **Wrong before unseen before already-correct** — within a band, the questions that will
 *     teach the most come first, and a set is never only questions the student already knows.
 *  3. **Bank order** — so the same session is reproducible and progress is comparable.
 *
 * Selection is deterministic: a given history produces the same set, which is what lets a
 * student see whether the last session actually moved their accuracy.
 */
fun selectAdaptiveQuestions(
    questions: List<Question>,
    attempts: List<Attempt>,
    limit: Int = 10,
    masteryThreshold: Int = 75,
    minAttemptsPerBand: Int = 3,
    topic: String? = null
): List<Question> {
    val pool = if (topic.isNullOrBlank()) {
        questions
    } else {
        questions.filter { it.topic.equals(topic, ignoreCase = true) }
    }
    if (pool.isEmpty()) return emptyList()

    val target = targetDifficulty(attempts, masteryThreshold, minAttemptsPerBand)

    val wrongIds = HashSet<String>()
    val correctIds = HashSet<String>()
    attempts.forEach { attempt ->
        attempt.questions.forEach { frozen ->
            val selected = attempt.responses[frozen.id]?.selectedIndex ?: -1
            if (selected < 0) return@forEach
            if (selected == frozen.correctIndex) correctIds += frozen.id else wrongIds += frozen.id
        }
    }

    return pool.sortedWith(
        compareBy<Question>(
            { bandDistance(it.difficulty, target) },
            { it.id !in wrongIds },
            { it.id in correctIds },
            { it.orderIndex }
        )
    ).take(limit)
}

/**
 * The test whose questions best cover [targetDifficulty], for the player to run.
 *
 * The player serves questions by test id and filters them by difficulty, so an adaptive
 * session needs a test that actually has questions at that level. Picking the richest one
 * keeps the session full rather than falling back to a different difficulty.
 */
fun testIdForDifficulty(questions: List<Question>, target: String): String? =
    questions.asSequence()
        .filter { it.difficulty.equals(target, ignoreCase = true) }
        .groupingBy { it.testId }
        .eachCount()
        .maxByOrNull { it.value }
        ?.key

/** The band to start a new student at, before any attempt exists. */
private const val DEFAULT_DIFFICULTY = "MEDIUM"