package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.shutterspeedlabs.prayasnow.repository.SearchResult
import app.shutterspeedlabs.prayasnow.repository.SearchRepository

data class SearchUiState(
    val query: String = "",
    val results: List<SearchResult> = emptyList(),
    val searching: Boolean = false,
    /** How many questions the local index can search; 0 means nothing is indexed yet. */
    val indexedCount: Int = 0,
    val searched: Boolean = false
) {
    val isEmpty: Boolean get() = !searching && results.isEmpty() && query.isNotBlank()
    val showIndexNote: Boolean get() = indexedCount > 0
}

/**
 * Offline full-text search.
 *
 * Debounced so typing does not run a query per keystroke, and local: the results come from the
 * Room FTS index, not from Firestore. A search that works with no connection is the point.
 */
@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchRepository: SearchRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val query = MutableStateFlow("")

    init {
        viewModelScope.launch {
            searchRepository.indexedCountFlow().collect { count ->
                _uiState.update { it.copy(indexedCount = count) }
                // A query typed before the first index rebuild finishes would otherwise
                // stay empty forever: re-run it once the index has questions.
                val text = query.value
                if (count > 0 && text.isNotBlank()) {
                    runSearch(text)
                }
            }
        }
        viewModelScope.launch {
            query.debounce(DEBOUNCE_MS).collect { text ->
                if (text.isBlank()) {
                    _uiState.update { it.copy(results = emptyList(), searching = false, searched = false) }
                } else {
                    runSearch(text)
                }
            }
        }
    }

    private suspend fun runSearch(text: String) {
        _uiState.update { it.copy(searching = true) }
        val results = searchRepository.search(text)
        _uiState.update {
            it.copy(results = results, searching = false, searched = true)
        }
    }

    fun setQuery(value: String) {
        _uiState.update { it.copy(query = value) }
        query.value = value
    }

    fun clear() {
        _uiState.update { it.copy(query = "", results = emptyList(), searched = false) }
        query.value = ""
    }

    private companion object {
        const val DEBOUNCE_MS = 200L
    }
}