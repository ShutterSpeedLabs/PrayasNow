package app.shutterspeedlabs.prayasnow.repository

import android.content.Context
import app.shutterspeedlabs.prayasnow.data.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The chosen language, persisted on the device so it survives restarts and is available
 * before the first frame. A plain SharedPreferences store is enough for one enum value;
 * the StateFlow lets the activity recompose the whole tree the moment it changes.
 */
@Singleton
class LanguageRepository @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _language = MutableStateFlow(AppLanguage.fromTag(prefs.getString(KEY, null)))
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY, language.tag).apply()
        _language.value = language
    }

    private companion object {
        const val PREFS = "prayasnow_settings"
        const val KEY = "app_language"
    }
}