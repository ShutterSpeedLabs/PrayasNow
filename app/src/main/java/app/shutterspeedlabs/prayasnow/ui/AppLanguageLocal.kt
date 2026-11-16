package app.shutterspeedlabs.prayasnow.ui

import androidx.compose.runtime.staticCompositionLocalOf
import app.shutterspeedlabs.prayasnow.data.AppLanguage

/**
 * The reader's language, provided once at the activity root. Content composables read it
 * to pick the Hindi or English copy of a question; UI strings follow the localized context
 * the same root provides, so the two never disagree.
 */
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.ENGLISH }