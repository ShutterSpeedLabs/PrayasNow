package app.shutterspeedlabs.prayasnow.data

/**
 * The text and numbers that appear on a shared result card.
 *
 * Built as a plain data class so the wording and the arithmetic can be unit-tested without
 * Compose or a device, and so the card cannot drift from what the result screen says.
 */
data class ShareCardContent(
    val testTitle: String,
    val examName: String,
    val scoreLine: String,
    val percentLine: String,
    val statsLine: String,
    val rankLine: String?,
    val footer: String
)

/**
 * Builds the share text for one attempt.
 *
 * [rankLine] is null unless the Cloud Function has written a per-test score, so a student
 * never shares "rank —" as if it were a result. [formatScore] and [formatStats] are passed
 * in rather than imported so the same formatting the result screen uses is reused.
 */
fun buildShareCard(
    attempt: Attempt,
    rank: TestScore?,
    formatScore: (Int) -> String,
    formatStats: (correct: Int, incorrect: Int, unattempted: Int) -> String,
    appLabel: String
): ShareCardContent {
    val scoreLine = "${formatScore(attempt.scoreHundredths)} / ${formatScore(attempt.maxScoreHundredths)}"
    val percentLine = "${attempt.percent}%"
    val statsLine = formatStats(attempt.correctCount, attempt.incorrectCount, attempt.unattemptedCount)
    return ShareCardContent(
        testTitle = attempt.testTitle,
        examName = attempt.examName,
        scoreLine = scoreLine,
        percentLine = percentLine,
        statsLine = statsLine,
        rankLine = rank?.let {
            "All-India rank %d · %dth percentile of %d".format(
                it.estimatedRank,
                it.percentile.toInt(),
                it.entrants
            )
        },
        footer = appLabel
    )
}

/** One-line summary used as the share intent's subject/extra text. */
fun ShareCardContent.toShareText(): String = buildString {
    append(testTitle)
    if (examName.isNotBlank()) append(" — $examName")
    append('\n')
    append("$scoreLine  ($percentLine)")
    append('\n')
    append(statsLine)
    rankLine?.let {
        append('\n')
        append(it)
    }
}