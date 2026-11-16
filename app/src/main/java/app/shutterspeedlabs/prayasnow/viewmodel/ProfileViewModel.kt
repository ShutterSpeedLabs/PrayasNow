package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.AppLanguage
import app.shutterspeedlabs.prayasnow.data.UserStats
import app.shutterspeedlabs.prayasnow.repository.AttemptRepository
import app.shutterspeedlabs.prayasnow.repository.AuthRepository
import app.shutterspeedlabs.prayasnow.repository.LanguageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ProfileViewModel @Inject constructor(
    authRepository: AuthRepository,
    attemptRepository: AttemptRepository,
    private val languageRepository: LanguageRepository
) : ViewModel() {

    private val uid = authRepository.currentUserId

    val language: StateFlow<AppLanguage> = languageRepository.language

    fun setLanguage(language: AppLanguage) = languageRepository.setLanguage(language)

    val stats: StateFlow<UserStats> = if (uid == null) {
        MutableStateFlow(UserStats())
    } else {
        attemptRepository.stats(uid)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                UserStats()
            )
    }
}
