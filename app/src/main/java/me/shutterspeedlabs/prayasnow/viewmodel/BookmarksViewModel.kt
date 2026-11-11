package me.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import me.shutterspeedlabs.prayasnow.data.Bookmark
import me.shutterspeedlabs.prayasnow.repository.AttemptRepository
import me.shutterspeedlabs.prayasnow.repository.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BookmarksUiState(
    val loading: Boolean = true,
    val bookmarks: List<Bookmark> = emptyList()
)

@HiltViewModel
class BookmarksViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val attemptRepository: AttemptRepository
) : ViewModel() {

    private val uid = authRepository.currentUserId

    val uiState: StateFlow<BookmarksUiState> = if (uid == null) {
        MutableStateFlow(BookmarksUiState(loading = false))
    } else {
        attemptRepository.bookmarks(uid)
            .map { BookmarksUiState(loading = false, bookmarks = it) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                BookmarksUiState()
            )
    }

    fun remove(bookmark: Bookmark) {
        val user = uid ?: return
        viewModelScope.launch { attemptRepository.setBookmark(user, bookmark, add = false) }
    }
}
