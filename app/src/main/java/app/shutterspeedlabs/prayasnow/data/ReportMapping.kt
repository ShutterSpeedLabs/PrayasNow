package app.shutterspeedlabs.prayasnow.data

import com.google.firebase.firestore.DocumentSnapshot

/**
 * Firestore wire mapping for question reports. The document is written by the reporter's
 * client, so the rules check these exact field names - renaming one silently loosens the
 * rule that guards it.
 */
internal fun QuestionReport.toWire(): Map<String, Any> = mapOf(
    "questionId" to questionId,
    "testId" to testId,
    "examId" to examId,
    "uid" to uid,
    "reason" to reason.name,
    "comment" to comment,
    "questionText" to questionText,
    "markedAnswer" to markedAnswer,
    "status" to status.name,
    "createdAtMs" to createdAtMs,
    "updatedAtMs" to updatedAtMs,
    "resolvedBy" to resolvedBy,
    "resolutionNote" to resolutionNote
)

internal fun DocumentSnapshot.toReportOrNull(): QuestionReport? {
    val questionId = getString("questionId") ?: return null
    val uid = getString("uid") ?: return null
    val reason = ReportReason.from(getString("reason")) ?: return null
    return QuestionReport(
        id = id,
        questionId = questionId,
        testId = getString("testId").orEmpty(),
        examId = getString("examId").orEmpty(),
        uid = uid,
        reason = reason,
        comment = getString("comment").orEmpty(),
        questionText = getString("questionText").orEmpty(),
        markedAnswer = getString("markedAnswer").orEmpty(),
        status = ReportStatus.from(getString("status")),
        createdAtMs = (get("createdAtMs") as? Number)?.toLong() ?: 0L,
        updatedAtMs = (get("updatedAtMs") as? Number)?.toLong() ?: 0L,
        resolvedBy = getString("resolvedBy").orEmpty(),
        resolutionNote = getString("resolutionNote").orEmpty()
    )
}
