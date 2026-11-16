package app.shutterspeedlabs.prayasnow.data

/**
 * Syllabus coverage: which topics the student has met, and which they have not.
 *
 * The competitive apps advertise a "syllabus tracker" because a student preparing for a long
 * exam needs to know what is left, not just how well they are doing on what they have seen.
 *
 * Derived on the device from the frozen attempt history, so it works offline and needs no new
 * collection.
 */

/** One topic's coverage: has the student met it, and how did they do? */
data class TopicCoverage(
    val topic: String,
    val sectionName: String,
    val total: Int,
    val attempted: Int,
    val correct: Int,
    val incorrect: Int
) {
    /** 0–100: how much of this topic the student has actually seen. */
    val coveragePercent: Int get() = if (total == 0) 0 else Math.round(attempted * 100f / total)
    val accuracyPercent: Int get() = if (attempted == 0) 0 else Math.round(correct * 100f / attempted)
    val untouched: Boolean get() = attempted == 0
}

/**
 * Coverage for one exam, weakest coverage first.
 *
 * "Untouched" topics sort first: they are the biggest gap, and a tracker that buried them
 * under topics the student already knows would be useless.
 */
fun topicCoverage(
    examId: String,
    questions: List<Question>,
    attempts: List<Attempt>
): List<TopicCoverage> {
    val examQuestions = questions.filter { it.examId == examId || it.testId.isBlank() }
        .ifEmpty { questions }

    // Per-question outcome across every attempt: a question counts as attempted if the student
    // answered it in any run, and correct if they ever got it right.
    val answeredCorrectly = HashSet<String>()
    val answeredWrong = HashSet<String>()
    attempts.forEach { attempt ->
        attempt.questions.forEach { frozen ->
            val selected = attempt.responses[frozen.id]?.selectedIndex ?: -1
            if (selected < 0) return@forEach
            if (selected == frozen.correctIndex) answeredCorrectly += frozen.id else answeredWrong += frozen.id
        }
    }

    val byTopic = LinkedHashMap<String, MutableList<Question>>()
    examQuestions.forEach { question ->
        val key = question.topic.ifBlank { "General" }
        byTopic.getOrPut(key) { mutableListOf() } += question
    }

    return byTopic.map { (topic, qs) ->
        val correct = qs.count { it.id in answeredCorrectly }
        val wrong = qs.count { it.id in answeredWrong && it.id !in answeredCorrectly }
        TopicCoverage(
            topic = topic,
            sectionName = qs.first().sectionName,
            total = qs.size,
            attempted = correct + wrong,
            correct = correct,
            incorrect = wrong
        )
    }.sortedWith(
        compareBy<TopicCoverage>({ it.coveragePercent }, { it.topic })
    )
}

/** How much of one exam the student has met overall. */
fun examCoverage(
    examId: String,
    questions: List<Question>,
    attempts: List<Attempt>
): TopicCoverage? {
    val rows = topicCoverage(examId, questions, attempts)
    if (rows.isEmpty()) return null
    val total = rows.sumOf { it.total }
    val attempted = rows.sumOf { it.attempted }
    val correct = rows.sumOf { it.correct }
    val incorrect = rows.sumOf { it.incorrect }
    return TopicCoverage(
        topic = "Whole exam",
        sectionName = "",
        total = total,
        attempted = attempted,
        correct = correct,
        incorrect = incorrect
    )
}