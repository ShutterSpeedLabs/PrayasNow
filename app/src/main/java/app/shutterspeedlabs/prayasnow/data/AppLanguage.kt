package app.shutterspeedlabs.prayasnow.data

/**
 * The language the reader chose in the app. It drives two things at once: which UI
 * string resources resolve (via a localized context) and which copy of the bilingual
 * content is shown. Hindi is optional per item, so every accessor falls back to the
 * English copy when the Hindi one is blank rather than showing an empty question.
 */
enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    HINDI("hi");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            entries.firstOrNull { it.tag == tag } ?: ENGLISH
    }
}

fun Question.textFor(language: AppLanguage): String =
    if (language == AppLanguage.HINDI) textHi.ifBlank { text } else text

fun Question.explanationFor(language: AppLanguage): String =
    if (language == AppLanguage.HINDI) explanationHi.ifBlank { explanation } else explanation

/**
 * Options are matched by position, not as a whole list: a partially translated question
 * still shows its Hindi options where they exist and the English ones where they do not,
 * so the correct index keeps pointing at the same answer in either language.
 */
fun Question.optionsFor(language: AppLanguage): List<String> =
    if (language == AppLanguage.HINDI) {
        options.mapIndexed { index, english -> optionsHi.getOrElse(index) { "" }.ifBlank { english } }
    } else {
        options
    }

fun Test.titleFor(language: AppLanguage): String =
    if (language == AppLanguage.HINDI) titleHi.ifBlank { title } else title

fun Test.descriptionFor(language: AppLanguage): String =
    if (language == AppLanguage.HINDI) descriptionHi.ifBlank { description } else description