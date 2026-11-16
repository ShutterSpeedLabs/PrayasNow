package app.shutterspeedlabs.prayasnow.data

/** Broad bucket used to split the exam catalogue on the home screen. */
enum class ExamCategory {
    SCHOOL,
    COMPETITIVE,

    /**
     * Dated news-driven content. Its own category because a current-affairs question is
     * only correct for a window of time, so it needs a source and a date that the other
     * two categories do not, and the importer refuses items that lack them.
     */
    CURRENT_AFFAIRS;

    companion object {
        fun from(value: String?): ExamCategory =
            entries.firstOrNull { it.name == value?.uppercase() } ?: COMPETITIVE
    }
}

/** One exam/class the app has content for, e.g. "CBSE Class 10" or "UPSC CSE". */
data class Exam(
    val id: String,
    val name: String,
    val shortName: String,
    val description: String,
    val category: ExamCategory,
    val groupName: String,
    val iconName: String = "quiz",
    val color: String = "#156C4B",
    val sortOrder: Int = 0,
    val isActive: Boolean = true
)

enum class TestType {
    FULL_MOCK,
    SECTIONAL,
    PREVIOUS_YEAR,
    DAILY_QUIZ,
    PRACTICE;

    companion object {
        fun from(value: String?): TestType =
            entries.firstOrNull { it.name == value?.uppercase() } ?: PRACTICE
    }
}

/** A named group of questions inside a test; also drives the section analysis. */
data class TestSection(
    val id: String,
    val name: String,
    val subjectName: String = ""
)

/**
 * A takeable test. `durationMinutes = 0` means untimed. Negative marking is a percentage
 * of the question's points (25 = 1/4, 33 = 1/3 rounded down to hundredths).
 */
data class Test(
    val id: String,
    val examId: String,
    val title: String,
    val description: String,
    val type: TestType,
    val durationMinutes: Int,
    val negativeMarkingPercent: Int,
    val sections: List<TestSection>,
    val questionCount: Int,
    val maxMarks: Int,
    val difficulty: String = "MEDIUM",
    val isPublished: Boolean = true,
    val isActive: Boolean = true,
    val scheduledForMs: Long? = null,
    val sortOrder: Int = 0,
    val titleHi: String = "",
    val descriptionHi: String = ""
) {
    val timed: Boolean get() = durationMinutes > 0
    val hasNegativeMarking: Boolean get() = negativeMarkingPercent > 0

    /**
     * The exam year a previous-year paper belongs to, read from its title.
     *
     * Derived rather than stored: the title already carries the year for every paper in the
     * corpus ("SSC CGL 2023 Tier 1 (Shift 1)"), and adding a column would mean a Room
     * migration and a Firestore field for data that is already present. 0 means the title
     * has no year, which the browse groups under "Undated".
     */
    val pyqYear: Int
        get() = YEAR_IN_TITLE.find(title)?.groupValues?.get(0)?.toIntOrNull() ?: 0

    private companion object {
        /** A four-digit year anywhere in the title, e.g. "SSC CGL 2023 Tier 1 (Shift 1)". */
        val YEAR_IN_TITLE = Regex("""\b(20\d{2})\b""")
    }
}

/** What kind of source a reference points at. Decides which fields carry meaning. */
enum class ReferenceSource {
    NCERT,
    PREVIOUS_YEAR,
    BOOK,
    WEB,
    AUTHORED;

    companion object {
        fun from(value: String?): ReferenceSource? =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) }
    }
}

/**
 * Where the answer comes from. A question with no reference is authored practice and says
 * so: the player shows nothing rather than a citation nobody checked. `locator` is a page
 * for a book or a question number for a paper, and `year` only means anything for
 * [ReferenceSource.PREVIOUS_YEAR].
 */
data class QuestionReference(
    val sourceType: ReferenceSource = ReferenceSource.AUTHORED,
    val source: String = "",
    val detail: String = "",
    val locator: String = "",
    val year: Int = 0,
    val url: String = "",
    /** ISO `yyyy-MM-dd` the underlying fact happened or was published. Current affairs need it. */
    val date: String = ""
) {
    val isCitable: Boolean get() = sourceType != ReferenceSource.AUTHORED && source.isNotBlank()

    /**
     * Date first, then the source. For a current-affairs item the date is the claim being
     * made - "1 Nov 2026, PIB" tells a reader how fresh the fact is, which a bare book
     * citation never does.
     */
    val display: String get() {
        val sourcePart = listOf(
            source,
            detail,
            locator,
            if (year > 0) year.toString() else ""
        ).filter { it.isNotBlank() }.joinToString(" · ")
        val datePart = date.takeIf { it.isNotBlank() }?.let(::formatReferenceDate)
        return listOfNotNull(datePart, sourcePart.ifBlank { null }).joinToString(" · ")
    }

    private fun formatReferenceDate(iso: String): String = runCatching {
        val parsed = java.time.LocalDate.parse(iso)
        parsed.format(java.time.format.DateTimeFormatter.ofPattern("d MMM uuuu"))
    }.getOrDefault(iso)
}

/** One objective question. The correct answer is an index, never option text. */
data class Question(
    val id: String,
    val testId: String,
    val examId: String,
    val sectionId: String,
    val sectionName: String,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val points: Int = 1,
    val topic: String = "",
    val difficulty: String = "MEDIUM",
    val orderIndex: Int = 0,
    val isActive: Boolean = true,
    val textHi: String = "",
    val optionsHi: List<String> = emptyList(),
    val explanationHi: String = "",
    val reference: QuestionReference? = null,
    /** Optional http(s) image shown above the options; empty for text-only questions. */
    val imageUrl: String = "",
    /** Optional LaTeX formula (for future MathJax rendering). */
    val latexFormula: String = "",
    /** Optional Unicode display formula (e.g., "H₂O", "CO₂", "2H₂ + O₂ → 2H₂O"). */
    val formulaDisplay: String = ""
) {
    val isTakeable: Boolean get() = options.size >= 2 && correctIndex in options.indices
}
