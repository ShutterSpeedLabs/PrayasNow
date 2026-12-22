package app.shutterspeedlabs.prayasnow.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shutterspeedlabs.prayasnow.data.Exam
import app.shutterspeedlabs.prayasnow.data.ExamCategory
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.repository.CatalogueSyncRepository
import app.shutterspeedlabs.prayasnow.repository.ContentRepository
import app.shutterspeedlabs.prayasnow.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class ExamFilter { ALL, SCHOOL, COMPETITIVE, CURRENT_AFFAIRS }

data class ExamsUiState(
    val exams: List<Exam> = emptyList(),
    val testCounts: Map<String, Int> = emptyMap(),
    val query: String = "",
    val filter: ExamFilter = ExamFilter.ALL,
    val loading: Boolean = true
)

@HiltViewModel
class ExamsViewModel @Inject constructor(
    private val contentRepository: ContentRepository,
    private val catalogueSyncRepository: CatalogueSyncRepository,
    private val searchRepository: SearchRepository
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow(ExamFilter.ALL)

    val uiState: StateFlow<ExamsUiState> = combine(
        contentRepository.exams,
        contentRepository.publishedTests,
        query,
        filter
    ) { exams, tests, text, selectedFilter ->
        val counts = tests.groupingBy { it.examId }.eachCount()
        val visible = exams
            .filter { exam -> counts[exam.id] != null }
            .filter { exam ->
                when (selectedFilter) {
                    ExamFilter.ALL -> true
                    ExamFilter.SCHOOL -> exam.category == ExamCategory.SCHOOL
                    ExamFilter.COMPETITIVE -> exam.category == ExamCategory.COMPETITIVE
                    ExamFilter.CURRENT_AFFAIRS -> exam.category == ExamCategory.CURRENT_AFFAIRS
                }
            }
            .filter { exam ->
                val needle = text.trim()
                needle.isEmpty() ||
                    exam.name.contains(needle, ignoreCase = true) ||
                    exam.shortName.contains(needle, ignoreCase = true) ||
                    exam.groupName.contains(needle, ignoreCase = true)
            }
        ExamsUiState(
            exams = visible,
            testCounts = counts,
            query = text,
            filter = selectedFilter,
            loading = false
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ExamsUiState()
    )

    fun setQuery(value: String) {
        query.value = value
    }

    fun setFilter(value: ExamFilter) {
        filter.value = value
    }

    /** Pull-to-refresh: force-sync the catalogue now, bypassing the 6h staleness gate. */
    suspend fun refreshCatalogue() {
        if (contentRepository.syncCatalogue()) {
            catalogueSyncRepository.markSynced()
        }
        searchRepository.rebuildIndex()
    }
}
