package app.shutterspeedlabs.prayasnow.data

import com.google.firebase.firestore.DocumentSnapshot

/**
 * Conversions between the domain models, Room rows and the Firestore documents.
 * Firestore timestamps are plain millis in the new collections so both mirrors and
 * exports stay easy to inspect.
 */

internal fun CachedExam.toModel() = Exam(
    id = id,
    name = name,
    shortName = shortName,
    description = description,
    category = ExamCategory.from(category),
    groupName = groupName,
    iconName = iconName,
    color = color,
    sortOrder = sortOrder,
    isActive = isActive
)

internal fun Exam.toCache() = CachedExam(
    id = id,
    name = name,
    shortName = shortName,
    description = description,
    category = category.name,
    groupName = groupName,
    iconName = iconName,
    color = color,
    sortOrder = sortOrder,
    isActive = isActive
)

internal fun CachedTest.toModel() = Test(
    id = id,
    examId = examId,
    title = title,
    description = description,
    type = TestType.from(type),
    durationMinutes = durationMinutes,
    negativeMarkingPercent = negativeMarkingPercent,
    sections = OfflineJson.decodeSections(sectionsJson),
    questionCount = questionCount,
    maxMarks = maxMarks,
    difficulty = difficulty,
    isPublished = isPublished,
    isActive = isActive,
    scheduledForMs = scheduledForMs,
    sortOrder = sortOrder,
    titleHi = titleHi,
    descriptionHi = descriptionHi
)

internal fun Test.toCache() = CachedTest(
    id = id,
    examId = examId,
    title = title,
    description = description,
    type = type.name,
    durationMinutes = durationMinutes,
    negativeMarkingPercent = negativeMarkingPercent,
    sectionsJson = OfflineJson.encodeSections(sections),
    questionCount = questionCount,
    maxMarks = maxMarks,
    difficulty = difficulty,
    isPublished = isPublished,
    isActive = isActive,
    scheduledForMs = scheduledForMs,
    sortOrder = sortOrder,
    titleHi = titleHi,
    descriptionHi = descriptionHi
)

internal fun CachedQuestion.toModel() = Question(
    id = id,
    testId = testId,
    examId = examId,
    sectionId = sectionId,
    sectionName = sectionName,
    text = text,
    options = OfflineJson.decodeStrings(optionsJson),
    correctIndex = correctIndex,
    explanation = explanation,
    points = points,
    topic = topic,
    difficulty = difficulty,
    orderIndex = orderIndex,
    isActive = isActive,
    textHi = textHi,
    optionsHi = OfflineJson.decodeStrings(optionsHiJson),
    explanationHi = explanationHi,
    reference = OfflineJson.decodeReference(referenceJson),
    imageUrl = imageUrl,
    latexFormula = latexFormula,
    formulaDisplay = formulaDisplay
)

internal fun Question.toCache() = CachedQuestion(
    id = id,
    testId = testId,
    examId = examId,
    sectionId = sectionId,
    sectionName = sectionName,
    text = text,
    optionsJson = OfflineJson.encodeStrings(options),
    correctIndex = correctIndex,
    explanation = explanation,
    points = points,
    topic = topic,
    difficulty = difficulty,
    orderIndex = orderIndex,
    isActive = isActive,
    textHi = textHi,
    optionsHiJson = OfflineJson.encodeStrings(optionsHi),
    explanationHi = explanationHi,
    referenceJson = reference?.let { OfflineJson.encodeReference(it) }.orEmpty(),
    imageUrl = imageUrl,
    latexFormula = latexFormula,
    formulaDisplay = formulaDisplay
)

internal fun Exam.toWire(): Map<String, Any> = mapOf(
    "id" to id,
    "name" to name,
    "shortName" to shortName,
    "description" to description,
    "category" to category.name,
    "groupName" to groupName,
    "iconName" to iconName,
    "color" to color,
    "sortOrder" to sortOrder,
    "isActive" to isActive,
    "updatedAtMs" to System.currentTimeMillis()
)

internal fun Test.toWire(): Map<String, Any?> = buildMap {
    put("id", id)
    put("examId", examId)
    put("title", title)
    put("description", description)
    put("type", type.name)
    put("durationMinutes", durationMinutes)
    put("negativeMarkingPercent", negativeMarkingPercent)
    put(
        "sections",
        sections.map {
            mapOf("id" to it.id, "name" to it.name, "subjectName" to it.subjectName)
        }
    )
    put("questionCount", questionCount)
    put("maxMarks", maxMarks)
    put("difficulty", difficulty)
    put("isPublished", isPublished)
    put("isActive", isActive)
    scheduledForMs?.let { put("scheduledForMs", it) }
    put("sortOrder", sortOrder)
    put("titleHi", titleHi)
    put("descriptionHi", descriptionHi)
    put("updatedAtMs", System.currentTimeMillis())
}

internal fun Question.toWire(): Map<String, Any> = mapOf(
    "id" to id,
    "testId" to testId,
    "examId" to examId,
    "sectionId" to sectionId,
    "sectionName" to sectionName,
    "text" to text,
    "options" to options,
    "correctOptionIndex" to correctIndex,
    "explanation" to explanation,
    "points" to points,
    "topic" to topic,
    "difficulty" to difficulty,
    "orderIndex" to orderIndex,
    "isActive" to isActive,
    "textHi" to textHi,
    "optionsHi" to optionsHi,
    "explanationHi" to explanationHi,
    "reference" to (reference?.toWire() ?: emptyMap<String, Any>()),
    "imageUrl" to imageUrl,
    "latexFormula" to latexFormula,
    "formulaDisplay" to formulaDisplay,
    "updatedAtMs" to System.currentTimeMillis()
)

internal fun QuestionReference.toWire(): Map<String, Any> = mapOf(
    "sourceType" to sourceType.name,
    "source" to source,
    "detail" to detail,
    "locator" to locator,
    "year" to year,
    "url" to url,
    "date" to date
)

/** Null when the document carries no citation, so the player says nothing rather than inventing one. */
internal fun Map<*, *>?.toReferenceOrNull(): QuestionReference? {
    val map = this ?: return null
    val source = (map["source"] as? String).orEmpty().trim()
    val detail = (map["detail"] as? String).orEmpty().trim()
    val locator = (map["locator"] as? String).orEmpty().trim()
    val url = (map["url"] as? String).orEmpty().trim()
    val year = (map["year"] as? Number)?.toInt() ?: 0
    val date = (map["date"] as? String).orEmpty().trim()
    val sourceType = ReferenceSource.from(map["sourceType"] as? String) ?: ReferenceSource.AUTHORED
    if (sourceType == ReferenceSource.AUTHORED && source.isEmpty() && detail.isEmpty() &&
        url.isEmpty() && date.isEmpty()
    ) {
        return null
    }
    return QuestionReference(sourceType, source, detail, locator, year, url, date)
}

internal fun DocumentSnapshot.toExamOrNull(): Exam? {
    val name = getString("name") ?: return null
    return Exam(
        id = id,
        name = name,
        shortName = getString("shortName").orEmpty().ifEmpty { name },
        description = getString("description").orEmpty(),
        category = ExamCategory.from(getString("category")),
        groupName = getString("groupName").orEmpty(),
        iconName = getString("iconName").orEmpty().ifEmpty { "quiz" },
        color = getString("color").orEmpty().ifEmpty { "#156C4B" },
        sortOrder = number("sortOrder"),
        isActive = getBoolean("isActive") ?: true
    )
}

/** Build an Exam from an API JSON map. */
internal fun Map<String, *>.toExamOrNull(): Exam? {
    val name = get("name") as? String ?: return null
    return Exam(
        id = get("id") as? String ?: "",
        name = name,
        shortName = (get("shortName") as? String).orEmpty().ifEmpty { name },
        description = (get("description") as? String).orEmpty(),
        category = ExamCategory.from(get("category") as? String),
        groupName = (get("groupName") as? String).orEmpty(),
        iconName = (get("iconName") as? String).orEmpty().ifEmpty { "quiz" },
        color = (get("color") as? String).orEmpty().ifEmpty { "#156C4B" },
        sortOrder = ((get("sortOrder") as? Number)?.toInt() ?: 0),
        isActive = (get("isActive") as? Boolean) ?: true
    )
}

internal fun DocumentSnapshot.toTestOrNull(): Test? {
    val examId = getString("examId") ?: return null
    val title = getString("title") ?: return null
    val type = TestType.entries.firstOrNull { it.name == getString("type")?.uppercase() }
        ?: TestType.PRACTICE
    val sections = (get("sections") as? List<*>).orEmpty().mapNotNull { raw ->
        val map = raw as? Map<*, *> ?: return@mapNotNull null
        val id = map["id"] as? String ?: return@mapNotNull null
        TestSection(
            id = id,
            name = map["name"] as? String ?: "General",
            subjectName = map["subjectName"] as? String ?: ""
        )
    }
    return Test(
        id = id,
        examId = examId,
        title = title,
        description = getString("description").orEmpty(),
        type = type,
        durationMinutes = number("durationMinutes"),
        negativeMarkingPercent = number("negativeMarkingPercent"),
        sections = sections,
        questionCount = number("questionCount"),
        maxMarks = number("maxMarks"),
        difficulty = getString("difficulty") ?: "MEDIUM",
        isPublished = getBoolean("isPublished") ?: true,
        isActive = getBoolean("isActive") ?: true,
        scheduledForMs = (get("scheduledForMs") as? Number)?.toLong(),
        sortOrder = number("sortOrder"),
        titleHi = getString("titleHi").orEmpty(),
        descriptionHi = getString("descriptionHi").orEmpty()
    )
}

/** Build a Test from an API JSON map. */
internal fun Map<String, *>.toTestOrNull(): Test? {
    val examId = get("examId") as? String ?: return null
    val title = get("title") as? String ?: return null
    val typeName = get("type") as? String ?: "PRACTICE"
    val type = TestType.entries.firstOrNull { it.name == typeName.uppercase() } ?: TestType.PRACTICE
    val sectionsRaw = get("sections") as? List<*>
    val sections = sectionsRaw.orEmpty().mapNotNull { raw ->
        val map = raw as? Map<*, *> ?: return@mapNotNull null
        val id = map["id"] as? String ?: return@mapNotNull null
        TestSection(
            id = id,
            name = (map["name"] as? String).orEmpty().ifEmpty { "General" },
            subjectName = (map["subjectName"] as? String).orEmpty()
        )
    }
    return Test(
        id = get("id") as? String ?: "",
        examId = examId,
        title = title,
        description = (get("description") as? String).orEmpty(),
        type = type,
        durationMinutes = number("durationMinutes"),
        negativeMarkingPercent = number("negativeMarkingPercent"),
        sections = sections,
        questionCount = number("questionCount"),
        maxMarks = number("maxMarks"),
        difficulty = (get("difficulty") as? String) ?: "MEDIUM",
        isPublished = (get("isPublished") as? Boolean) ?: true,
        isActive = (get("isActive") as? Boolean) ?: true,
        scheduledForMs = ((get("scheduledForMs") as? Number)?.toLong()),
        sortOrder = ((get("sortOrder") as? Number)?.toInt() ?: 0),
        titleHi = (get("titleHi") as? String).orEmpty(),
        descriptionHi = (get("descriptionHi") as? String).orEmpty()
    )
}

internal fun DocumentSnapshot.toQuestionOrNull(): Question? {
    val testId = getString("testId") ?: return null
    val text = getString("text") ?: return null
    val options = (get("options") as? List<*>).orEmpty().map { it?.toString().orEmpty() }
    if (options.size < 2) return null
    return Question(
        id = id,
        testId = testId,
        examId = getString("examId").orEmpty(),
        sectionId = getString("sectionId").orEmpty(),
        sectionName = getString("sectionName").orEmpty(),
        text = text,
        options = options,
        correctIndex = number("correctOptionIndex", -1),
        explanation = getString("explanation").orEmpty(),
        points = number("points", 1).coerceAtLeast(1),
        topic = getString("topic").orEmpty(),
        difficulty = getString("difficulty") ?: "MEDIUM",
        orderIndex = number("orderIndex"),
        isActive = getBoolean("isActive") ?: true,
        textHi = getString("textHi").orEmpty(),
        optionsHi = (get("optionsHi") as? List<*>).orEmpty().map { it?.toString().orEmpty() },
        explanationHi = getString("explanationHi").orEmpty(),
        reference = (get("reference") as? Map<*, *>).toReferenceOrNull(),
        imageUrl = getString("imageUrl").orEmpty(),
        latexFormula = getString("latexFormula").orEmpty(),
        formulaDisplay = getString("formulaDisplay").orEmpty()
    )
}

/** Build a Question from an API JSON map. */
internal fun Map<String, *>.toQuestionOrNull(): Question? {
    val testId = get("testId") as? String ?: return null
    val text = get("text") as? String ?: return null
    val optionsRaw = get("options") as? List<*>
    val options = optionsRaw.orEmpty().map { it?.toString().orEmpty() }
    if (options.size < 2) return null
    return Question(
        id = get("id") as? String ?: "",
        testId = testId,
        examId = (get("examId") as? String).orEmpty(),
        sectionId = (get("sectionId") as? String).orEmpty(),
        sectionName = (get("sectionName") as? String).orEmpty(),
        text = text,
        options = options,
        correctIndex = ((get("correctOptionIndex") as? Number)?.toInt() ?: -1),
        explanation = (get("explanation") as? String).orEmpty(),
        points = ((get("points") as? Number)?.toInt() ?: 1).coerceAtLeast(1),
        topic = (get("topic") as? String).orEmpty(),
        difficulty = (get("difficulty") as? String) ?: "MEDIUM",
        orderIndex = ((get("orderIndex") as? Number)?.toInt() ?: 0),
        isActive = (get("isActive") as? Boolean) ?: true,
        textHi = (get("textHi") as? String).orEmpty(),
        optionsHi = (get("optionsHi") as? List<*>).orEmpty().map { it?.toString().orEmpty() },
        explanationHi = (get("explanationHi") as? String).orEmpty(),
        imageUrl = (get("imageUrl") as? String).orEmpty()
    )
}

private fun DocumentSnapshot.number(field: String, default: Int = 0): Int =
    (get(field) as? Number)?.toInt() ?: default

/** MySQL DECIMAL columns arrive from the API as strings (e.g. "33.00"), not numbers. */
private fun Map<String, *>.number(field: String, default: Int = 0): Int =
    when (val value = get(field)) {
        is Number -> value.toInt()
        is String -> value.toDoubleOrNull()?.toInt() ?: default
        else -> default
    }
