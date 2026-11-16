package app.shutterspeedlabs.prayasnow.data

/** What a reporter thinks is wrong. Drives triage order, so the labels stay short. */
enum class ReportReason {
    WRONG_ANSWER,
    BAD_REFERENCE,
    LANGUAGE,
    OUT_OF_SCOPE;

    companion object {
        fun from(value: String?): ReportReason? =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
    }
}

enum class ReportStatus {
    OPEN,
    RESOLVED,
    DISMISSED;

    companion object {
        fun from(value: String?): ReportStatus =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) } ?: OPEN
    }
}

/**
 * A user's flag on one question, stored at `questionReports/{id}`.
 *
 * The question text and the marked answer are copied in rather than looked up later: an
 * admin opening the queue needs to see what the reporter saw, and the live question may
 * have been edited or retired by the time the report is read. `uid` is written by the
 * client and checked by the rules, so a report can only ever be filed as yourself.
 */
data class QuestionReport(
    val id: String = "",
    val questionId: String,
    val testId: String,
    val examId: String,
    val uid: String,
    val reason: ReportReason,
    val comment: String = "",
    val questionText: String = "",
    val markedAnswer: String = "",
    val status: ReportStatus = ReportStatus.OPEN,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val resolvedBy: String = "",
    val resolutionNote: String = ""
)
