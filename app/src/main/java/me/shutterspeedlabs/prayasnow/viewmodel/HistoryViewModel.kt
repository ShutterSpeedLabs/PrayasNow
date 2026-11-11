package me.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import me.shutterspeedlabs.prayasnow.data.Attempt
import me.shutterspeedlabs.prayasnow.data.UserStats
import me.shutterspeedlabs.prayasnow.repository.AttemptRepository
import me.shutterspeedlabs.prayasnow.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val loading: Boolean = true,
    val attempts: List<Attempt> = emptyList(),
    val stats: UserStats = UserStats()
)

@HiltViewModel
class HistoryViewModel @Inject constructor(
    authRepository: AuthRepository,
    attemptRepository: AttemptRepository
) : ViewModel() {

    private val uid = authRepository.currentUserId

    val uiState: StateFlow<HistoryUiState> = if (uid == null) {
        MutableStateFlow(HistoryUiState(loading = false))
    } else {
        combine(
            attemptRepository.attempts(uid),
            attemptRepository.stats(uid)
        ) { attempts, stats ->
            HistoryUiState(loading = false, attempts = attempts, stats = stats)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            HistoryUiState()
        )
    }

    init {
        if (uid != null) viewModelScope.launch { attemptRepository.refresh(uid) }
    }
}
