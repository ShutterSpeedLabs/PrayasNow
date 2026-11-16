package app.shutterspeedlabs.prayasnow.data

/**
 * Conflict policy for a resumable session edited on more than one device.
 *
 * Answers merge per question, not per session: two devices that answered different
 * questions keep both sets, and a question both touched resolves to the response with the
 * later [QuestionResponse.updatedAtMs]. Every rule is a join over a total order, so the
 * merge is commutative, associative and idempotent — devices converge on the same run no
 * matter what order their writes arrive in.
 */

/** More recent edit of one question wins; equal stamps break on content so the pick is order-independent. */
internal fun mergeResponses(a: QuestionResponse, b: QuestionResponse): QuestionResponse {
    if (a.updatedAtMs != b.updatedAtMs) {
        return if (a.updatedAtMs > b.updatedAtMs) a else b
    }
    return if (a.contentKey() >= b.contentKey()) a else b
}

/**
 * Joins two snapshots of the same test. Disjoint answers union; shared questions use
 * [mergeResponses]. Session-level fields come from the more recently updated snapshot
 * (chosen by a total order so the pick is order-independent), the start is the earliest of
 * the two, and a run either side has submitted stays submitted.
 */
internal fun mergeSessions(a: TestSession, b: TestSession): TestSession {
    val newer = if (preferSession(a, b)) a else b
    val older = if (preferSession(a, b)) b else a
    val responses = buildMap {
        putAll(a.responses)
        b.responses.forEach { (id, right) ->
            val left = a.responses[id]
            put(id, if (left == null) right else mergeResponses(left, right))
        }
    }
    return TestSession(
        testId = newer.testId,
        examId = newer.examId.ifBlank { older.examId },
        mode = newer.mode,
        responses = responses,
        currentIndex = newer.currentIndex,
        startedAtMs = minOf(a.startedAtMs, b.startedAtMs),
        updatedAtMs = maxOf(a.updatedAtMs, b.updatedAtMs),
        remainingSeconds = newer.remainingSeconds,
        state = if (a.state == SessionState.SUBMITTED || b.state == SessionState.SUBMITTED) {
            SessionState.SUBMITTED
        } else {
            SessionState.IN_PROGRESS
        }
    )
}

/** Total order over snapshots: the later update wins, then a stable content key breaks ties. */
private fun preferSession(a: TestSession, b: TestSession): Boolean {
    if (a.updatedAtMs != b.updatedAtMs) return a.updatedAtMs > b.updatedAtMs
    return a.sessionKey() >= b.sessionKey()
}

private fun QuestionResponse.contentKey(): String =
    "$selectedIndex|$markedForReview|$visited|$timeSpentMs|$questionId"

private fun TestSession.sessionKey(): String =
    "$currentIndex|$remainingSeconds|${mode.name}|${state.name}|$startedAtMs|$examId|$testId"