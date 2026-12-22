package app.shutterspeedlabs.prayasnow.data

import com.google.firebase.firestore.DocumentSnapshot

internal fun TestSession.toWire(): Map<String, Any> = mapOf(
    "testId" to testId,
    "examId" to examId,
    "mode" to mode.name,
    "state" to state.name,
    "responses" to responses.mapValues { (_, response) -> response.toWire() },
    "currentIndex" to currentIndex,
    "startedAtMs" to startedAtMs,
    "updatedAtMs" to updatedAtMs,
    "remainingSeconds" to remainingSeconds
)

internal fun QuestionResponse.toWire(): Map<String, Any> = mapOf(
    "questionId" to questionId,
    "selectedIndex" to selectedIndex,
    "markedForReview" to markedForReview,
    "visited" to visited,
    "timeSpentMs" to timeSpentMs,
    "updatedAtMs" to updatedAtMs
)

@Suppress("UNCHECKED_CAST")
internal fun DocumentSnapshot.toSessionOrNull(): TestSession? {
    val testId = getString("testId") ?: id
    val startedAtMs = (get("startedAtMs") as? Number)?.toLong() ?: return null
    val rawResponses = get("responses") as? Map<String, Any?> ?: emptyMap()
    return TestSession(
        testId = testId,
        examId = getString("examId").orEmpty(),
        mode = TestMode.from(getString("mode")),
        responses = rawResponses.mapNotNull { (questionId, value) ->
            val map = value as? Map<String, Any?> ?: return@mapNotNull null
            questionId to QuestionResponse(
                questionId = map["questionId"] as? String ?: questionId,
                selectedIndex = (map["selectedIndex"] as? Number)?.toInt() ?: -1,
                markedForReview = map["markedForReview"] as? Boolean ?: false,
                visited = map["visited"] as? Boolean ?: false,
                timeSpentMs = (map["timeSpentMs"] as? Number)?.toLong() ?: 0L,
                updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
            )
        }.toMap(),
        currentIndex = (get("currentIndex") as? Number)?.toInt() ?: 0,
        startedAtMs = startedAtMs,
        updatedAtMs = (get("updatedAtMs") as? Number)?.toLong() ?: startedAtMs,
        remainingSeconds = (get("remainingSeconds") as? Number)?.toInt() ?: 0,
        state = SessionState.from(getString("state"))
    )
}

/** Build a TestSession from an API JSON map. */
@Suppress("UNCHECKED_CAST")
internal fun Map<String, *>.toSessionOrNull(): TestSession? {
    val testId = get("testId") as? String ?: ""
    val startedAtMs = ((get("startedAtMs") as? Number)?.toLong()) ?: return null
    val rawResponses = get("responses") as? Map<String, *> ?: emptyMap<String, Any?>()
    return TestSession(
        testId = testId,
        examId = (get("examId") as? String).orEmpty(),
        mode = TestMode.from(get("mode") as? String),
        responses = rawResponses.mapNotNull { (questionId, value) ->
            val map = value as? Map<String, *> ?: return@mapNotNull null
            questionId to QuestionResponse(
                questionId = map["questionId"] as? String ?: questionId,
                selectedIndex = ((map["selectedIndex"] as? Number)?.toInt()) ?: -1,
                markedForReview = map["markedForReview"] as? Boolean ?: false,
                visited = map["visited"] as? Boolean ?: false,
                timeSpentMs = ((map["timeSpentMs"] as? Number)?.toLong()) ?: 0L,
                updatedAtMs = ((map["updatedAtMs"] as? Number)?.toLong()) ?: 0L
            )
        }.toMap(),
        currentIndex = ((get("currentIndex") as? Number)?.toInt()) ?: 0,
        startedAtMs = startedAtMs,
        updatedAtMs = ((get("updatedAtMs") as? Number)?.toLong()) ?: startedAtMs,
        remainingSeconds = ((get("remainingSeconds") as? Number)?.toInt()) ?: 0,
        state = SessionState.from(get("state") as? String)
    )
}

internal fun Attempt.toWire(): Map<String, Any?> = mapOf(
    "attemptId" to attemptId,
    "testId" to testId,
    "examId" to examId,
    "examName" to examName,
    "testTitle" to testTitle,
    "testType" to testType.name,
    "mode" to mode.name,
    "startedAtMs" to startedAtMs,
    "submittedAtMs" to submittedAtMs,
    "timeSpentSeconds" to timeSpentSeconds,
    "totalQuestions" to totalQuestions,
    "correctCount" to correctCount,
    "incorrectCount" to incorrectCount,
    "unattemptedCount" to unattemptedCount,
    "scoreHundredths" to scoreHundredths,
    "maxScoreHundredths" to maxScoreHundredths,
    "accuracyPercent" to accuracyPercent,
    "responses" to responses.mapValues { (_, response) -> response.toWire() },
    "questions" to questions.map { it.toWire() },
    "sectionResults" to sectionResults.map { it.toWire() },
    "topicResults" to topicResults.map { it.toWire() },
    "createdAtMs" to submittedAtMs
)

internal fun AttemptQuestion.toWire(): Map<String, Any> = mapOf(
    "id" to id,
    "sectionId" to sectionId,
    "sectionName" to sectionName,
    "text" to text,
    "options" to options,
    "correctIndex" to correctIndex,
    "explanation" to explanation,
    "points" to points,
    "topic" to topic,
    "difficulty" to difficulty,
    "reference" to (reference?.toWire() ?: emptyMap<String, Any>()),
    "imageUrl" to imageUrl,
    "latexFormula" to latexFormula,
    "formulaDisplay" to formulaDisplay
)

internal fun SectionResult.toWire(): Map<String, Any> = mapOf(
    "sectionId" to sectionId,
    "name" to name,
    "correct" to correct,
    "incorrect" to incorrect,
    "unattempted" to unattempted,
    "scoreHundredths" to scoreHundredths,
    "maxScoreHundredths" to maxScoreHundredths,
    "timeSpentMs" to timeSpentMs
)

internal fun TopicResult.toWire(): Map<String, Any> = mapOf(
    "topic" to topic,
    "correct" to correct,
    "incorrect" to incorrect,
    "unattempted" to unattempted,
    "scoreHundredths" to scoreHundredths,
    "maxScoreHundredths" to maxScoreHundredths
)

@Suppress("UNCHECKED_CAST")
internal fun DocumentSnapshot.toAttemptOrNull(): Attempt? {
    val testId = getString("testId") ?: return null
    val submittedAtMs = (get("submittedAtMs") as? Number)?.toLong() ?: return null
    val rawResponses = get("responses") as? Map<String, Any?> ?: emptyMap()
    val rawQuestions = get("questions") as? List<Any?> ?: emptyList()

    val responses = rawResponses.mapNotNull { (questionId, value) ->
        val map = value as? Map<String, Any?> ?: return@mapNotNull null
        questionId to QuestionResponse(
            questionId = map["questionId"] as? String ?: questionId,
            selectedIndex = (map["selectedIndex"] as? Number)?.toInt() ?: -1,
            markedForReview = map["markedForReview"] as? Boolean ?: false,
            visited = map["visited"] as? Boolean ?: false,
            timeSpentMs = (map["timeSpentMs"] as? Number)?.toLong() ?: 0L,
            updatedAtMs = (map["updatedAtMs"] as? Number)?.toLong() ?: 0L
        )
    }.toMap()

    val questions = rawQuestions.mapNotNull { raw ->
        val map = raw as? Map<String, Any?> ?: return@mapNotNull null
        val questionId = map["id"] as? String ?: return@mapNotNull null
        AttemptQuestion(
            id = questionId,
            sectionId = map["sectionId"] as? String ?: "",
            sectionName = map["sectionName"] as? String ?: "General",
            text = map["text"] as? String ?: "",
            options = (map["options"] as? List<*>).orEmpty().map { it?.toString().orEmpty() },
            correctIndex = (map["correctIndex"] as? Number)?.toInt() ?: -1,
            explanation = map["explanation"] as? String ?: "",
            points = (map["points"] as? Number)?.toInt() ?: 1,
            topic = map["topic"] as? String ?: "General",
            difficulty = map["difficulty"] as? String ?: "MEDIUM",
            reference = (map["reference"] as? Map<*, *>).toReferenceOrNull(),
            imageUrl = map["imageUrl"] as? String ?: "",
            latexFormula = map["latexFormula"] as? String ?: "",
            formulaDisplay = map["formulaDisplay"] as? String ?: ""
        )
    }

    val sectionResults = (get("sectionResults") as? List<Any?>).orEmpty().mapNotNull { raw ->
        val map = raw as? Map<String, Any?> ?: return@mapNotNull null
        SectionResult(
            sectionId = map["sectionId"] as? String ?: "",
            name = map["name"] as? String ?: "",
            correct = (map["correct"] as? Number)?.toInt() ?: 0,
            incorrect = (map["incorrect"] as? Number)?.toInt() ?: 0,
            unattempted = (map["unattempted"] as? Number)?.toInt() ?: 0,
            scoreHundredths = (map["scoreHundredths"] as? Number)?.toInt() ?: 0,
            maxScoreHundredths = (map["maxScoreHundredths"] as? Number)?.toInt() ?: 0,
            timeSpentMs = (map["timeSpentMs"] as? Number)?.toLong() ?: 0L
        )
    }

    val topicResults = (get("topicResults") as? List<Any?>).orEmpty().mapNotNull { raw ->
        val map = raw as? Map<String, Any?> ?: return@mapNotNull null
        val correct = (map["correct"] as? Number)?.toInt() ?: 0
        val incorrect = (map["incorrect"] as? Number)?.toInt() ?: 0
        TopicResult(
            topic = map["topic"] as? String ?: "General",
            correct = correct,
            incorrect = incorrect,
            unattempted = (map["unattempted"] as? Number)?.toInt() ?: 0,
            scoreHundredths = (map["scoreHundredths"] as? Number)?.toInt() ?: 0,
            maxScoreHundredths = (map["maxScoreHundredths"] as? Number)?.toInt() ?: 0
        )
    }

    return Attempt(
        attemptId = getString("attemptId") ?: id,
        testId = testId,
        examId = getString("examId").orEmpty(),
        examName = getString("examName").orEmpty(),
        testTitle = getString("testTitle").orEmpty(),
        testType = TestType.from(getString("testType")),
        mode = TestMode.from(getString("mode")),
        startedAtMs = (get("startedAtMs") as? Number)?.toLong() ?: 0L,
        submittedAtMs = submittedAtMs,
        timeSpentSeconds = (get("timeSpentSeconds") as? Number)?.toInt() ?: 0,
        totalQuestions = (get("totalQuestions") as? Number)?.toInt() ?: questions.size,
        correctCount = (get("correctCount") as? Number)?.toInt() ?: 0,
        incorrectCount = (get("incorrectCount") as? Number)?.toInt() ?: 0,
        unattemptedCount = (get("unattemptedCount") as? Number)?.toInt() ?: 0,
        scoreHundredths = (get("scoreHundredths") as? Number)?.toInt() ?: 0,
        maxScoreHundredths = (get("maxScoreHundredths") as? Number)?.toInt() ?: 0,
        accuracyPercent = (get("accuracyPercent") as? Number)?.toInt() ?: 0,
        responses = responses,
        questions = questions,
        sectionResults = sectionResults,
        topicResults = topicResults
    )
}

/** Build an Attempt from an API JSON map. */
@Suppress("UNCHECKED_CAST")
internal fun Map<String, *>.toAttemptOrNull(): Attempt? {
    val testId = get("testId") as? String ?: return null
    val submittedAtMs = ((get("submittedAtMs") as? Number)?.toLong()) ?: return null
    val rawResponses = get("responses") as? Map<String, *> ?: emptyMap<String, Any?>()
    val rawQuestions = get("questions") as? List<*> ?: emptyList<Any?>()

    val responses = rawResponses.mapNotNull { (questionId, value) ->
        val map = value as? Map<String, *> ?: return@mapNotNull null
        questionId to QuestionResponse(
            questionId = map["questionId"] as? String ?: questionId,
            selectedIndex = ((map["selectedIndex"] as? Number)?.toInt()) ?: -1,
            markedForReview = map["markedForReview"] as? Boolean ?: false,
            visited = map["visited"] as? Boolean ?: false,
            timeSpentMs = ((map["timeSpentMs"] as? Number)?.toLong()) ?: 0L,
            updatedAtMs = ((map["updatedAtMs"] as? Number)?.toLong()) ?: 0L
        )
    }.toMap()

    val questions = rawQuestions.mapNotNull { raw ->
        val map = raw as? Map<String, *> ?: return@mapNotNull null
        val questionId = map["id"] as? String ?: return@mapNotNull null
        AttemptQuestion(
            id = questionId,
            sectionId = (map["sectionId"] as? String).orEmpty(),
            sectionName = (map["sectionName"] as? String).orEmpty() ?: "General",
            text = (map["text"] as? String).orEmpty(),
            options = (map["options"] as? List<*>).orEmpty().map { it?.toString().orEmpty() },
            correctIndex = ((map["correctIndex"] as? Number)?.toInt()) ?: -1,
            explanation = (map["explanation"] as? String).orEmpty(),
            points = ((map["points"] as? Number)?.toInt()) ?: 1,
            topic = (map["topic"] as? String).orEmpty() ?: "General",
            difficulty = (map["difficulty"] as? String).orEmpty() ?: "MEDIUM",
            reference = (map["reference"] as? Map<*, *>).toReferenceOrNull(),
            imageUrl = (map["imageUrl"] as? String).orEmpty(),
            latexFormula = (map["latexFormula"] as? String).orEmpty(),
            formulaDisplay = (map["formulaDisplay"] as? String).orEmpty()
        )
    }

    val sectionResults = (get("sectionResults") as? List<*>).orEmpty().mapNotNull { raw ->
        val map = raw as? Map<String, *> ?: return@mapNotNull null
        SectionResult(
            sectionId = (map["sectionId"] as? String).orEmpty(),
            name = (map["name"] as? String).orEmpty(),
            correct = ((map["correct"] as? Number)?.toInt()) ?: 0,
            incorrect = ((map["incorrect"] as? Number)?.toInt()) ?: 0,
            unattempted = ((map["unattempted"] as? Number)?.toInt()) ?: 0,
            scoreHundredths = ((map["scoreHundredths"] as? Number)?.toInt()) ?: 0,
            maxScoreHundredths = ((map["maxScoreHundredths"] as? Number)?.toInt()) ?: 0,
            timeSpentMs = ((map["timeSpentMs"] as? Number)?.toLong()) ?: 0L
        )
    }

    val topicResults = (get("topicResults") as? List<*>).orEmpty().mapNotNull { raw ->
        val map = raw as? Map<String, *> ?: return@mapNotNull null
        val correct = ((map["correct"] as? Number)?.toInt()) ?: 0
        val incorrect = ((map["incorrect"] as? Number)?.toInt()) ?: 0
        TopicResult(
            topic = (map["topic"] as? String).orEmpty() ?: "General",
            correct = correct,
            incorrect = incorrect,
            unattempted = ((map["unattempted"] as? Number)?.toInt()) ?: 0,
            scoreHundredths = ((map["scoreHundredths"] as? Number)?.toInt()) ?: 0,
            maxScoreHundredths = ((map["maxScoreHundredths"] as? Number)?.toInt()) ?: 0
        )
    }

    return Attempt(
        attemptId = get("attemptId") as? String ?: "",
        testId = testId,
        examId = (get("examId") as? String).orEmpty(),
        examName = (get("examName") as? String).orEmpty(),
        testTitle = (get("testTitle") as? String).orEmpty(),
        testType = TestType.from(get("testType") as? String),
        mode = TestMode.from(get("mode") as? String),
        startedAtMs = ((get("startedAtMs") as? Number)?.toLong()) ?: 0L,
        submittedAtMs = submittedAtMs,
        timeSpentSeconds = ((get("timeSpentSeconds") as? Number)?.toInt()) ?: 0,
        totalQuestions = ((get("totalQuestions") as? Number)?.toInt()) ?: questions.size,
        correctCount = ((get("correctCount") as? Number)?.toInt()) ?: 0,
        incorrectCount = ((get("incorrectCount") as? Number)?.toInt()) ?: 0,
        unattemptedCount = ((get("unattemptedCount") as? Number)?.toInt()) ?: 0,
        scoreHundredths = ((get("scoreHundredths") as? Number)?.toInt()) ?: 0,
        maxScoreHundredths = ((get("maxScoreHundredths") as? Number)?.toInt()) ?: 0,
        accuracyPercent = ((get("accuracyPercent") as? Number)?.toInt()) ?: 0,
        responses = responses,
        questions = questions,
        sectionResults = sectionResults,
        topicResults = topicResults
    )
}

/** Firestore numbers decode as Long/Double, so every numeric field is narrowed above. */

internal fun Bookmark.toWire(): Map<String, Any> = mapOf(
    "questionId" to questionId,
    "testId" to testId,
    "examId" to examId,
    "examName" to examName,
    "testTitle" to testTitle,
    "sectionName" to sectionName,
    "topic" to topic,
    "text" to text,
    "options" to options,
    "correctIndex" to correctIndex,
    "explanation" to explanation,
    "reference" to (reference?.toWire() ?: emptyMap<String, Any>()),
    "imageUrl" to imageUrl,
    "latexFormula" to latexFormula,
    "formulaDisplay" to formulaDisplay,
    "createdAtMs" to createdAtMs
)

@Suppress("UNCHECKED_CAST")
internal fun DocumentSnapshot.toBookmarkOrNull(): Bookmark? {
    val questionId = getString("questionId") ?: id
    val text = getString("text") ?: return null
    val options = (get("options") as? List<*>).orEmpty().map { it?.toString().orEmpty() }
    if (options.size < 2) return null
    return Bookmark(
        questionId = questionId,
        testId = getString("testId").orEmpty(),
        examId = getString("examId").orEmpty(),
        examName = getString("examName").orEmpty(),
        testTitle = getString("testTitle").orEmpty(),
        sectionName = getString("sectionName").orEmpty(),
        topic = getString("topic").orEmpty(),
        text = text,
        options = options,
        correctIndex = (get("correctIndex") as? Number)?.toInt() ?: -1,
        explanation = getString("explanation").orEmpty(),
        reference = (get("reference") as? Map<*, *>).toReferenceOrNull(),
        imageUrl = getString("imageUrl").orEmpty(),
        latexFormula = getString("latexFormula").orEmpty(),
        formulaDisplay = getString("formulaDisplay").orEmpty(),
        createdAtMs = (get("createdAtMs") as? Number)?.toLong() ?: System.currentTimeMillis()
    )
}

/** Build a Bookmark from an API JSON map. */
@Suppress("UNCHECKED_CAST")
internal fun Map<String, *>.toBookmarkOrNull(): Bookmark? {
    val questionId = get("questionId") as? String ?: ""
    val text = get("text") as? String ?: return null
    val options = (get("options") as? List<*>).orEmpty().map { it?.toString().orEmpty() }
    if (options.size < 2) return null
    return Bookmark(
        questionId = questionId,
        testId = (get("testId") as? String).orEmpty(),
        examId = (get("examId") as? String).orEmpty(),
        examName = (get("examName") as? String).orEmpty(),
        testTitle = (get("testTitle") as? String).orEmpty(),
        sectionName = (get("sectionName") as? String).orEmpty(),
        topic = (get("topic") as? String).orEmpty(),
        text = text,
        options = options,
        correctIndex = ((get("correctIndex") as? Number)?.toInt()) ?: -1,
        explanation = (get("explanation") as? String).orEmpty(),
        reference = (get("reference") as? Map<*, *>).toReferenceOrNull(),
        imageUrl = (get("imageUrl") as? String).orEmpty(),
        latexFormula = (get("latexFormula") as? String).orEmpty(),
        formulaDisplay = (get("formulaDisplay") as? String).orEmpty(),
        createdAtMs = ((get("createdAtMs") as? Number)?.toLong()) ?: System.currentTimeMillis()
    )
}

internal fun QuestionNote.toWire(): Map<String, Any> = mapOf(
    "questionId" to questionId,
    "testId" to testId,
    "examId" to examId,
    "body" to body,
    "updatedAtMs" to updatedAtMs
)

internal fun DocumentSnapshot.toNoteOrNull(): QuestionNote? {
    val questionId = getString("questionId") ?: id
    val body = getString("body")
    // An empty body is a deleted note, not a note with nothing in it.
    if (body.isNullOrBlank()) return null
    return QuestionNote(
        questionId = questionId,
        testId = getString("testId").orEmpty(),
        examId = getString("examId").orEmpty(),
        body = body,
        updatedAtMs = (get("updatedAtMs") as? Number)?.toLong() ?: 0L
    )
}

/** Build a QuestionNote from an API JSON map. */
@Suppress("UNCHECKED_CAST")
internal fun Map<String, *>.toNoteOrNull(): QuestionNote? {
    val questionId = get("questionId") as? String ?: ""
    val body = get("body") as? String
    if (body.isNullOrBlank()) return null
    return QuestionNote(
        questionId = questionId,
        testId = (get("testId") as? String).orEmpty(),
        examId = (get("examId") as? String).orEmpty(),
        body = body,
        updatedAtMs = ((get("updatedAtMs") as? Number)?.toLong()) ?: 0L
    )
}
