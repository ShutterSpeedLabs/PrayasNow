package app.shutterspeedlabs.prayasnow.data

import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import java.util.UUID

/**
 * Bulk import format shared by the bundled starter content, the admin file importer and
 * the "publish starter content" action. Every field is nullable because Gson bypasses
 * Kotlin defaults on absent JSON fields; the validator turns nulls into clear errors
 * instead of letting them reach the UI.
 */
data class ContentPack(
    val exams: List<Exam>,
    val tests: List<Test>,
    val questions: List<Question>
) {
    val questionCount: Int get() = questions.size
    val testCount: Int get() = tests.size
}

data class PackParseResult(
    val pack: ContentPack?,
    val errors: List<String>
) {
    val isSuccess: Boolean get() = pack != null && errors.isEmpty()
}

private data class PackDto(
    val exams: List<ExamDto>? = null
)

private data class ExamDto(
    val id: String? = null,
    val name: String? = null,
    val shortName: String? = null,
    val description: String? = null,
    val category: String? = null,
    val groupName: String? = null,
    val iconName: String? = null,
    val color: String? = null,
    val sortOrder: Int? = null,
    val isActive: Boolean? = null,
    val tests: List<TestDto>? = null
)

private data class TestDto(
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val type: String? = null,
    val durationMinutes: Int? = null,
    val negativeMarkingPercent: Int? = null,
    val difficulty: String? = null,
    val sections: List<SectionDto>? = null,
    val sectionName: String? = null,
    val scheduledForMs: Long? = null,
    val sortOrder: Int? = null,
    val isPublished: Boolean? = null,
    val isActive: Boolean? = null,
    val titleHi: String? = null,
    val descriptionHi: String? = null,
    val questions: List<QuestionDto>? = null
)

private data class SectionDto(
    val id: String? = null,
    val name: String? = null,
    val subjectName: String? = null
)

private data class ReferenceDto(
    val sourceType: String? = null,
    val source: String? = null,
    val detail: String? = null,
    val locator: String? = null,
    val year: Int? = null,
    val url: String? = null,
    val date: String? = null
)

private data class QuestionDto(
    val id: String? = null,
    val text: String? = null,
    val options: List<String?>? = null,
    val correctIndex: Int? = null,
    val correctAnswer: String? = null,
    val explanation: String? = null,
    val points: Int? = null,
    val topic: String? = null,
    val difficulty: String? = null,
    val sectionId: String? = null,
    val textHi: String? = null,
    val optionsHi: List<String?>? = null,
    val explanationHi: String? = null,
    val reference: ReferenceDto? = null,
    val imageUrl: String? = null,
    val latexFormula: String? = null,
    val formulaDisplay: String? = null
)

private val gson = Gson()

/** Parses and validates a pack. The pack is null unless every error list is empty. */
fun parseContentPack(json: String): PackParseResult {
    val dto = try {
        gson.fromJson(json, PackDto::class.java)
    } catch (e: JsonSyntaxException) {
        return PackParseResult(null, listOf("Invalid JSON: ${e.message ?: "could not parse file"}"))
    } ?: return PackParseResult(null, listOf("The file is empty."))

    val errors = mutableListOf<String>()
    val exams = mutableListOf<Exam>()
    val tests = mutableListOf<Test>()
    val questions = mutableListOf<Question>()

    val rawExams = dto.exams.orEmpty()
    if (rawExams.isEmpty()) errors += "No exams found. The file must contain an \"exams\" array."

    val examIds = mutableSetOf<String>()
    val testIds = mutableSetOf<String>()
    val questionIds = mutableSetOf<String>()

    rawExams.forEachIndexed { examIndex, examDto ->
        val at = "exams[$examIndex]"
        val name = examDto.name?.trim().orEmpty()
        if (name.isEmpty()) errors += "$at: name is required."
        val examId = examDto.id?.trim().orEmpty().ifEmpty { UUID.randomUUID().toString() }
        if (!SAFE_ID.matches(examId)) {
            errors += "$at: id may only contain letters, digits, '-' and '_'."
        }
        if (!examIds.add(examId)) errors += "$at: duplicate exam id '$examId'."

        val exam = Exam(
            id = examId,
            name = name.ifEmpty { "Untitled exam" },
            shortName = examDto.shortName?.trim().orEmpty().ifEmpty { name.take(18) },
            description = examDto.description?.trim().orEmpty(),
            category = ExamCategory.from(examDto.category),
            groupName = examDto.groupName?.trim().orEmpty(),
            iconName = examDto.iconName?.trim().orEmpty().ifEmpty { "quiz" },
            color = examDto.color?.trim().orEmpty().ifEmpty { "#156C4B" },
            sortOrder = examDto.sortOrder ?: exams.size,
            isActive = examDto.isActive ?: true
        )
        exams += exam

        val rawTests = examDto.tests.orEmpty()
        if (rawTests.isEmpty()) errors += "$at: at least one test is required."
        rawTests.forEachIndexed { testIndex, testDto ->
            val testAt = "$at.tests[$testIndex]"
            val testId = testDto.id?.trim().orEmpty().ifEmpty { UUID.randomUUID().toString() }
            if (!SAFE_ID.matches(testId)) {
                errors += "$testAt: id may only contain letters, digits, '-' and '_'."
            }
            if (!testIds.add(testId)) errors += "$testAt: duplicate test id '$testId'."

            val title = testDto.title?.trim().orEmpty()
            if (title.isEmpty()) errors += "$testAt: title is required."

            val type = TestType.entries.firstOrNull { it.name == testDto.type?.uppercase() }
            if (type == null) {
                errors += "$testAt: type must be one of ${TestType.entries.joinToString()}."
            }

            val duration = testDto.durationMinutes ?: 0
            if (duration !in 0..600) errors += "$testAt: durationMinutes must be 0-600."
            val negative = testDto.negativeMarkingPercent ?: 0
            if (negative !in 0..100) {
                errors += "$testAt: negativeMarkingPercent must be 0-100."
            }

            val sections = mutableListOf<TestSection>()
            val rawSections = testDto.sections.orEmpty()
            if (rawSections.isNotEmpty()) {
                rawSections.forEachIndexed { sectionIndex, sectionDto ->
                    val sectionAt = "$testAt.sections[$sectionIndex]"
                    val sectionName = sectionDto.name?.trim().orEmpty()
                    if (sectionName.isEmpty()) errors += "$sectionAt: name is required."
                    val sectionId = sectionDto.id?.trim().orEmpty()
                        .ifEmpty { "$testId-s${sectionIndex + 1}" }
                    if (sections.any { it.id == sectionId }) {
                        errors += "$sectionAt: duplicate section id '$sectionId'."
                    }
                    sections += TestSection(
                        id = sectionId,
                        name = sectionName.ifEmpty { "Section ${sectionIndex + 1}" },
                        subjectName = sectionDto.subjectName?.trim().orEmpty()
                    )
                }
            } else {
                val sectionName = testDto.sectionName?.trim().orEmpty().ifEmpty { "General" }
                sections += TestSection(id = "$testId-s1", name = sectionName)
            }

            val rawQuestions = testDto.questions.orEmpty()
            if (rawQuestions.isEmpty()) errors += "$testAt: at least one question is required."

            val testQuestions = mutableListOf<Question>()
            rawQuestions.forEachIndexed { questionIndex, questionDto ->
                val questionAt = "$testAt.questions[$questionIndex]"
                val questionId = questionDto.id?.trim().orEmpty()
                    .ifEmpty { "$testId-q${questionIndex + 1}" }
                if (!SAFE_ID.matches(questionId)) {
                    errors += "$questionAt: id may only contain letters, digits, '-' and '_'."
                }
                if (!questionIds.add(questionId)) {
                    errors += "$questionAt: duplicate question id '$questionId'."
                }

                val text = questionDto.text?.trim().orEmpty()
                if (text.isEmpty()) errors += "$questionAt: question text is required."

                val options = questionDto.options.orEmpty()
                    .map { it?.trim().orEmpty() }
                if (options.size !in 2..6) {
                    errors += "$questionAt: provide 2-6 options (found ${options.size})."
                }
                if (options.any { it.isEmpty() }) {
                    errors += "$questionAt: options cannot be blank."
                }
                if (options.map { it.lowercase() }.distinct().size != options.size) {
                    errors += "$questionAt: options must be different from each other."
                }

                val correctIndex = questionDto.correctIndex
                    ?: questionDto.correctAnswer?.trim()?.let { answer ->
                        options.indexOfFirst { it.equals(answer, ignoreCase = true) }
                            .takeIf { it >= 0 }
                    }
                    ?: -1
                if (correctIndex !in options.indices) {
                    errors += "$questionAt: correctIndex must point at one of the options."
                }

                val points = questionDto.points ?: 1
                if (points !in 1..100) errors += "$questionAt: points must be 1-100."

                val sectionId = questionDto.sectionId?.trim().orEmpty()
                    .ifEmpty { sections.first().id }
                val section = sections.firstOrNull { it.id == sectionId }
                if (section == null) {
                    errors += "$questionAt: sectionId '$sectionId' is not declared on the test."
                }

                val reference = questionDto.reference?.let { ref ->
                    val sourceType = ReferenceSource.from(ref.sourceType)
                    if (sourceType == null && !ref.sourceType.isNullOrBlank()) {
                        errors += "$questionAt: reference.sourceType must be one of " +
                            ReferenceSource.entries.joinToString() + "."
                    }
                    val source = ref.source?.trim().orEmpty()
                    val resolvedType = sourceType ?: ReferenceSource.AUTHORED
                    if (resolvedType != ReferenceSource.AUTHORED && source.isEmpty()) {
                        errors += "$questionAt: reference.source is required for a " +
                            "${resolvedType.name.lowercase().replace('_', ' ')} reference."
                    }
                    val year = ref.year ?: 0
                    if (year != 0 && year !in 1900..2100) {
                        errors += "$questionAt: reference.year must be between 1900 and 2100."
                    }
                    val url = ref.url?.trim().orEmpty()
                    if (url.isNotEmpty() && !url.startsWith("https://") && !url.startsWith("http://")) {
                        errors += "$questionAt: reference.url must start with http:// or https://."
                    }
                    val date = ref.date?.trim().orEmpty()
                    if (date.isNotEmpty() && !ISO_DATE.matches(date)) {
                        errors += "$questionAt: reference.date must be yyyy-MM-dd (found '$date')."
                    }
                    QuestionReference(
                        sourceType = resolvedType,
                        source = source,
                        detail = ref.detail?.trim().orEmpty(),
                        locator = ref.locator?.trim().orEmpty(),
                        year = year,
                        url = url,
                        date = date
                    )
                }

                // Checked outside the reference block: the commonest failure is a
                // current-affairs item that carries no reference at all.
                if (exam.category == ExamCategory.CURRENT_AFFAIRS &&
                    (reference?.source.isNullOrBlank() || reference?.date.isNullOrBlank())
                ) {
                    errors += "$questionAt: a current-affairs question needs reference.source " +
                        "and reference.date - an undated news fact cannot be checked by a reader."
                }

                val imageUrl = questionDto.imageUrl?.trim().orEmpty()
                if (imageUrl.isNotEmpty() &&
                    !imageUrl.startsWith("https://") && !imageUrl.startsWith("http://")
                ) {
                    errors += "$questionAt: imageUrl must start with http:// or https://."
                }

                testQuestions += Question(
                    id = questionId,
                    testId = testId,
                    examId = examId,
                    sectionId = section?.id ?: sections.first().id,
                    sectionName = section?.name ?: sections.first().name,
                    text = text,
                    options = options,
                    correctIndex = correctIndex,
                    explanation = questionDto.explanation?.trim().orEmpty(),
                    points = points,
                    topic = questionDto.topic?.trim().orEmpty(),
                    difficulty = normalizeDifficulty(questionDto.difficulty),
                    orderIndex = questionIndex,
                    textHi = questionDto.textHi?.trim().orEmpty(),
                    optionsHi = questionDto.optionsHi.orEmpty().map { it?.trim().orEmpty() },
                    explanationHi = questionDto.explanationHi?.trim().orEmpty(),
                    reference = reference,
                    imageUrl = imageUrl,
                    latexFormula = questionDto.latexFormula?.trim().orEmpty(),
                    formulaDisplay = questionDto.formulaDisplay?.trim().orEmpty()
                )
            }

            tests += Test(
                id = testId,
                examId = examId,
                title = title.ifEmpty { "Untitled test" },
                description = testDto.description?.trim().orEmpty(),
                type = type ?: TestType.PRACTICE,
                durationMinutes = duration.coerceIn(0, 600),
                negativeMarkingPercent = negative.coerceIn(0, 100),
                sections = sections,
                questionCount = testQuestions.size,
                maxMarks = testQuestions.sumOf { it.points },
                difficulty = normalizeDifficulty(testDto.difficulty),
                isPublished = testDto.isPublished ?: true,
                isActive = testDto.isActive ?: true,
                scheduledForMs = testDto.scheduledForMs,
                sortOrder = testDto.sortOrder ?: testIndex,
                titleHi = testDto.titleHi?.trim().orEmpty(),
                descriptionHi = testDto.descriptionHi?.trim().orEmpty()
            )
            questions += testQuestions
        }
    }

    if (errors.isNotEmpty()) {
        return PackParseResult(null, errors.take(MAX_ERRORS))
    }
    return PackParseResult(ContentPack(exams, tests, questions), emptyList())
}

private fun normalizeDifficulty(value: String?): String {
    val upper = value?.uppercase()
    return if (upper in setOf("EASY", "MEDIUM", "HARD")) upper!! else "MEDIUM"
}

private const val MAX_ERRORS = 40
private val ISO_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val SAFE_ID = Regex("^[A-Za-z0-9_-]{1,120}$")
