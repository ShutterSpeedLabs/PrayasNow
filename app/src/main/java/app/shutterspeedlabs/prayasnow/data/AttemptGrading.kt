package app.shutterspeedlabs.prayasnow.data

import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlin.math.roundToInt

data class GradedAttempt(
    val correctCount: Int,
    val incorrectCount: Int,
    val unattemptedCount: Int,
    val scoreHundredths: Int,
    val maxScoreHundredths: Int,
    val accuracyPercent: Int,
    val selections: Map<String, Int>,
    val sectionResults: List<SectionResult>,
    val topicResults: List<TopicResult>
)

/**
 * Scores a set of responses against the questions. Practice runs never apply negative
 * marking, regardless of what the test says, because feedback is shown immediately.
 */
fun gradeAttempt(
    test: Test,
    questions: List<Question>,
    responses: Map<String, QuestionResponse>,
    mode: TestMode
): GradedAttempt {
    val negativePercent = if (mode == TestMode.PRACTICE) 0 else test.negativeMarkingPercent
    var correctCount = 0
    var incorrectCount = 0
    var unattemptedCount = 0
    var score = 0
    var maxScore = 0
    val selections = LinkedHashMap<String, Int>()

    val sections = LinkedHashMap<String, SectionAccumulator>()
    val topics = LinkedHashMap<String, TopicAccumulator>()
    // Wall-clock millis the run started, so per-question time can be bucketed by section.
    val sectionTime = LinkedHashMap<String, Long>()

    for (question in questions) {
        val pointsHundredths = question.points.coerceAtLeast(1) * 100
        maxScore += pointsHundredths
        val sectionName = question.sectionName.ifBlank { "General" }
        val section = sections.getOrPut(question.sectionId.ifBlank { sectionName }) {
            SectionAccumulator(question.sectionId, sectionName)
        }
        val topicKey = question.topic.ifBlank { "General" }
        val topic = topics.getOrPut(topicKey) { TopicAccumulator(topicKey) }

        // Per-question time is accumulated into its section as well as the question, so the
        // result screen can show which section actually consumed the clock.
        val spent = responses[question.id]?.timeSpentMs ?: 0L
        sectionTime[section.id] = (sectionTime[section.id] ?: 0L) + spent.coerceAtLeast(0L)

        val selected = responses[question.id]?.selectedIndex ?: -1
        when {
            selected !in question.options.indices -> {
                unattemptedCount++
                section.unattempted++
                topic.unattempted++
            }

            selected == question.correctIndex -> {
                correctCount++
                score += pointsHundredths
                section.correct++
                section.score += pointsHundredths
                topic.correct++
                topic.score += pointsHundredths
                selections[question.id] = selected
            }

            else -> {
                incorrectCount++
                val penalty = penaltyHundredths(question.points, negativePercent)
                score -= penalty
                section.incorrect++
                section.score -= penalty
                topic.incorrect++
                topic.score -= penalty
                selections[question.id] = selected
            }
        }
        section.maxScore += pointsHundredths
        topic.maxScore += pointsHundredths
    }

    val attempted = correctCount + incorrectCount
    val accuracy = if (attempted == 0) 0 else (correctCount * 100f / attempted).roundToInt()

    val sectionOrder = test.sections.map { it.id }
    val orderedSections = sections.values.sortedBy { section ->
        val index = sectionOrder.indexOf(section.id)
        if (index >= 0) index else Int.MAX_VALUE
    }

    return GradedAttempt(
        correctCount = correctCount,
        incorrectCount = incorrectCount,
        unattemptedCount = unattemptedCount,
        scoreHundredths = score,
        maxScoreHundredths = maxScore,
        accuracyPercent = accuracy,
        selections = selections,
        sectionResults = orderedSections.map { section ->
            section.toResult(sectionTime[section.id] ?: 0L)
        },
        topicResults = topics.values.map { it.toResult() }
    )
}

/** Negative marking of `percent` percent of one question's points, in hundredths. */
fun penaltyHundredths(points: Int, percent: Int): Int =
    (points.coerceAtLeast(1) * 100L * percent.coerceIn(0, 100) / 100L).toInt()

fun Question.toAttemptQuestion(): AttemptQuestion = AttemptQuestion(
    id = id,
    sectionId = sectionId,
    sectionName = sectionName.ifBlank { "General" },
    text = text,
    options = options,
    correctIndex = correctIndex,
    explanation = explanation,
    points = points,
    topic = topic.ifBlank { "General" },
    difficulty = difficulty,
    reference = reference,
    imageUrl = imageUrl,
    latexFormula = latexFormula,
    formulaDisplay = formulaDisplay
)

/** Freezes the run into an immutable attempt, including the question snapshots. */
fun createAttempt(
    test: Test,
    examName: String,
    questions: List<Question>,
    responses: Map<String, QuestionResponse>,
    mode: TestMode,
    startedAtMs: Long,
    submittedAtMs: Long,
    attemptId: String = UUID.randomUUID().toString()
): Attempt {
    val graded = gradeAttempt(test, questions, responses, mode)
    val attemptQuestionIds = questions.mapTo(mutableSetOf()) { it.id }
    return Attempt(
        attemptId = attemptId,
        testId = test.id,
        examId = test.examId,
        examName = examName,
        testTitle = test.title,
        testType = test.type,
        mode = mode,
        startedAtMs = startedAtMs,
        submittedAtMs = submittedAtMs,
        timeSpentSeconds = ((submittedAtMs - startedAtMs).coerceAtLeast(0) / 1000).toInt(),
        totalQuestions = questions.size,
        correctCount = graded.correctCount,
        incorrectCount = graded.incorrectCount,
        unattemptedCount = graded.unattemptedCount,
        scoreHundredths = graded.scoreHundredths,
        maxScoreHundredths = graded.maxScoreHundredths,
        accuracyPercent = graded.accuracyPercent,
        responses = responses.filter { (questionId, response) ->
            questionId in attemptQuestionIds && (response.answered || response.markedForReview)
        },
        questions = questions.map { it.toAttemptQuestion() },
        sectionResults = graded.sectionResults,
        topicResults = graded.topicResults
    )
}

/** Aggregate numbers shown on Home and Profile; pure so it can be unit tested. */
fun calculateStats(
    attempts: List<Attempt>,
    bookmarkCount: Int,
    nowMs: Long = System.currentTimeMillis()
): UserStats {
    if (attempts.isEmpty()) return UserStats(bookmarked = bookmarkCount)
    val totalCorrect = attempts.sumOf { it.correctCount }
    val totalAttempted = attempts.sumOf { it.attemptedCount }
    return UserStats(
        testsAttempted = attempts.map { it.testId }.distinct().size,
        totalAttempts = attempts.size,
        averagePercent = attempts.sumOf { it.percent } / attempts.size,
        bestPercent = attempts.maxOf { it.percent },
        accuracyPercent = if (totalAttempted == 0) 0
        else (totalCorrect * 100f / totalAttempted).roundToInt(),
        studyMinutes = attempts.sumOf { it.timeSpentSeconds } / 60,
        streakDays = streakDays(attempts.map { it.submittedAtMs }, nowMs),
        bookmarked = bookmarkCount
    )
}

/** Consecutive local calendar days with a submission, ending today or yesterday. */
fun streakDays(submittedAtMs: List<Long>, nowMs: Long): Int {
    if (submittedAtMs.isEmpty()) return 0
    val zone = ZoneId.systemDefault()
    val days = submittedAtMs
        .map { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
        .distinct()
        .sortedDescending()
    val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().toEpochDay()
    if (today - days.first() > 1) return 0
    var streak = 1
    var cursor = days.first()
    for (day in days.drop(1)) {
        if (cursor - day == 1L) {
            streak++
            cursor = day
        } else {
            break
        }
    }
    return streak
}

private class SectionAccumulator(val id: String, val name: String) {
    var correct = 0
    var incorrect = 0
    var unattempted = 0
    var score = 0
    var maxScore = 0

    fun toResult(timeSpentMs: Long = 0L) = SectionResult(
        id,
        name,
        correct,
        incorrect,
        unattempted,
        score,
        maxScore,
        timeSpentMs
    )
}

private class TopicAccumulator(val topic: String) {
    var correct = 0
    var incorrect = 0
    var unattempted = 0
    var score = 0
    var maxScore = 0

    fun toResult() = TopicResult(topic, correct, incorrect, unattempted, score, maxScore)
}
