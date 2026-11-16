package app.shutterspeedlabs.prayasnow.data

/**
 * The mistake notebook and the weak-topic engine.
 *
 * Both read only what an [Attempt] already freezes, so they work for attempts written before
 * any of this existed. Everything here is pure so the selection rules are unit-tested rather
 * than observed on a device.
 */

/** One question the student got wrong, newest first. */
data class MistakeEntry(
    val question: AttemptQuestion,
    val attemptId: String,
    val submittedAtMs: Long,
    val testTitle: String,
    val examName: String,
    val selectedIndex: Int,
    /** How many times this question has been answered incorrectly, across all attempts. */
    val timesWrong: Int
)

/** How well a student knows one topic, derived from every attempt they have made. */
data class TopicMastery(
    val topic: String,
    val correct: Int,
    val incorrect: Int,
    val unattempted: Int,
    val attempts: Int
) {
    val attempted: Int get() = correct + incorrect
    val accuracyPercent: Int get() = if (attempted == 0) 0 else Math.round(correct * 100f / attempted)

    /**
     * 0–100, low means "practise this".
     *
     * Coverage is measured by how many questions of the topic the student has actually
     * attempted, not by correct/attempted: that ratio is always 100% when every question
     * seen was answered, so it would report full coverage after a single question and never
     * rise again. Coverage here is attempts against a saturation point ([COVERAGE_TARGET]),
     * which keeps a one-question topic near the bottom until the student has met more of it.
     */
    val masteryPercent: Int
        get() {
            val coverage = (attempted * 100 / COVERAGE_TARGET).coerceIn(0, 100)
            return ((accuracyPercent * 0.6) + (coverage * 0.4)).toInt()
        }

    private companion object {
        /** Questions attempted before coverage counts as full, for this weighting. */
        const val COVERAGE_TARGET = 4
    }
}

/**
 * Every question answered incorrectly, newest first, with how often each one has gone wrong.
 *
 * A question that is still wrong after being practised is the highest-value revision item, so
 * the count is carried rather than recomputed from the history each time.
 */
fun collectMistakes(attempts: List<Attempt>): List<MistakeEntry> {
    val counts = HashMap<String, Int>()
    val entries = ArrayList<MistakeEntry>()

    attempts.sortedByDescending { it.submittedAtMs }.forEach { attempt ->
        attempt.questions.forEach { question ->
            val response = attempt.responses[question.id]
            val selected = response?.selectedIndex ?: -1
            if (selected < 0 || selected == question.correctIndex) return@forEach
            counts[question.id] = (counts[question.id] ?: 0) + 1
            entries += MistakeEntry(
                question = question,
                attemptId = attempt.attemptId,
                submittedAtMs = attempt.submittedAtMs,
                testTitle = attempt.testTitle,
                examName = attempt.examName,
                selectedIndex = selected,
                timesWrong = counts[question.id]!!
            )
        }
    }
    return entries
}

/**
 * One entry per distinct question, newest first, with the running wrong-count.
 *
 * [collectMistakes] returns a row per wrong attempt; this collapses to the question, which is
 * what a revision list wants. `timesWrong` is the final count, not the count at that moment.
 */
fun mistakeNotebook(attempts: List<Attempt>): List<MistakeEntry> {
    val all = collectMistakes(attempts)
    val totals = HashMap<String, Int>()
    all.forEach { entry -> totals[entry.question.id] = entry.timesWrong }
    val seen = HashSet<String>()
    return all.filter { entry -> seen.add(entry.question.id) }
        .map { entry -> entry.copy(timesWrong = totals[entry.question.id] ?: entry.timesWrong) }
}

/**
 * Topic mastery across every attempt, weakest first.
 *
 * `MIN_ATTEMPTS` keeps a single lucky correct answer from being read as mastery: with one
 * attempt there is no signal, so it stays near the bottom until the student has tried more.
 */
fun topicMastery(attempts: List<Attempt>): List<TopicMastery> {
    val byTopic = LinkedHashMap<String, TopicMastery>()
    attempts.forEach { attempt ->
        attempt.questions.forEach { question ->
            val key = question.topic.ifBlank { "General" }
            val response = attempt.responses[question.id]
            val selected = response?.selectedIndex ?: -1
            val current = byTopic[key] ?: TopicMastery(key, 0, 0, 0, 0)
            byTopic[key] = when {
                selected < 0 -> current.copy(unattempted = current.unattempted + 1)
                selected == question.correctIndex -> current.copy(correct = current.correct + 1)
                else -> current.copy(incorrect = current.incorrect + 1)
            }
        }
    }
    // Count only attempts where the topic was actually attempted. An attempt that merely
    // included a question the student skipped is not "seeing" that topic, and counting it
    // would rank an untouched topic as established.
    val attemptsPerTopic = HashMap<String, Int>()
    attempts.forEach { attempt ->
        val attemptedHere = HashSet<String>()
        attempt.questions.forEach { question ->
            val key = question.topic.ifBlank { "General" }
            if (attempt.responses[question.id]?.answered == true) attemptedHere += key
        }
        attemptedHere.forEach { topic ->
            attemptsPerTopic[topic] = (attemptsPerTopic[topic] ?: 0) + 1
        }
    }
    return byTopic.values
        .map { it.copy(attempts = attemptsPerTopic[it.topic] ?: 0) }
        .sortedWith(compareBy<TopicMastery> { masteryScore(it) }.thenBy { it.topic })
}

private fun masteryScore(topic: TopicMastery): Int = topic.masteryPercent

/**
 * Topics to practise next, weakest first.
 *
 * A topic with fewer than [minAttempts] attempts is included but ranked last, because an
 * unseen topic is an unknown rather than a known weakness.
 */
fun weakestTopics(attempts: List<Attempt>, limit: Int = 5, minAttempts: Int = 2): List<TopicMastery> {
    val ranked = topicMastery(attempts)
    val established = ranked.filter { it.attempts >= minAttempts }
    val unseen = ranked.filter { it.attempts < minAttempts }
    // Established weaknesses first, then the not-yet-tried ones.
    return (established + unseen).take(limit)
}

/**
 * Picks practice question ids for a topic, cycling through the question bank.
 *
 * Selection is deterministic so a given weak topic always produces the same set — a student
 * retrying "Photosynthesis" should get the same questions, or they cannot see progress.
 * Questions already answered correctly most recently are deprioritised rather than excluded:
 * a mixed set is better practice than a repeat of only the ones they already know.
 */
fun selectPracticeQuestions(
    questions: List<Question>,
    attempts: List<Attempt>,
    topic: String,
    limit: Int = 10
): List<Question> {
    val inTopic = questions.filter { it.topic.equals(topic, ignoreCase = true) }
    if (inTopic.isEmpty()) return emptyList()

    val wrongIds = HashSet<String>()
    val correctIds = HashSet<String>()
    attempts.forEach { attempt ->
        attempt.questions.forEach { frozen ->
            val selected = attempt.responses[frozen.id]?.selectedIndex ?: -1
            if (selected < 0) return@forEach
            if (selected == frozen.correctIndex) correctIds += frozen.id else wrongIds += frozen.id
        }
    }

    // Wrong first (highest value), then unseen, then already-correct last.
    return inTopic.sortedWith(
        compareBy<Question>({ it.id !in wrongIds }, { it.id in correctIds }, { it.orderIndex })
    ).take(limit)
}