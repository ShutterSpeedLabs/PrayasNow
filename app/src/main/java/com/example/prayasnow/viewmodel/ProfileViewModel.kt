package com.example.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.prayasnow.data.AppLanguage
import com.example.prayasnow.data.UserStats
import com.example.prayasnow.repository.AttemptRepository
import com.example.prayasnow.repository.AuthRepository
import com.example.prayasnow.repository.LanguageRepository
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
