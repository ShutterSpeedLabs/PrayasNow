package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.ExamCategory
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.ExamCard
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.components.PullRefreshBox
import app.shutterspeedlabs.prayasnow.viewmodel.ExamFilter
import app.shutterspeedlabs.prayasnow.viewmodel.ExamsViewModel

@Composable
fun ExamsScreen(
    onOpenExam: (String) -> Unit,
    viewModel: ExamsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = { AppTopBar(title = stringResource(R.string.exams_title)) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0)
    ) { padding ->
        if (state.loading) {
            LoadingBox(modifier = Modifier.padding(padding))
        } else {
            PullRefreshBox(
                onRefresh = { viewModel.refreshCatalogue() },
                modifier = Modifier.padding(padding)
            ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = state.query,
                        onValueChange = viewModel::setQuery,
                        placeholder = { Text(stringResource(R.string.exams_search_hint)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = state.filter == ExamFilter.ALL,
                                onClick = { viewModel.setFilter(ExamFilter.ALL) },
                                label = { Text(stringResource(R.string.exams_filter_all)) }
                            )
                            FilterChip(
                                selected = state.filter == ExamFilter.SCHOOL,
                                onClick = { viewModel.setFilter(ExamFilter.SCHOOL) },
                                label = { Text(stringResource(R.string.exams_filter_school)) }
                            )
                            FilterChip(
                                selected = state.filter == ExamFilter.COMPETITIVE,
                                onClick = { viewModel.setFilter(ExamFilter.COMPETITIVE) },
                                label = { Text(stringResource(R.string.exams_filter_competitive)) }
                            )
                            FilterChip(
                                selected = state.filter == ExamFilter.CURRENT_AFFAIRS,
                                onClick = { viewModel.setFilter(ExamFilter.CURRENT_AFFAIRS) },
                                label = { Text(stringResource(R.string.exams_filter_current_affairs)) }
                            )
                        }
                    }
                }

                val currentAffairs =
                    state.exams.filter { it.category == ExamCategory.CURRENT_AFFAIRS }
                val school = state.exams.filter { it.category == ExamCategory.SCHOOL }
                val competitive = state.exams.filter { it.category == ExamCategory.COMPETITIVE }

                // First, because a month-old current-affairs set is worth less every week.
                if (currentAffairs.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.exams_group_current_affairs),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                        )
                    }
                    items(currentAffairs, key = { it.id }) { exam ->
                        ExamCard(
                            exam = exam,
                            testCount = state.testCounts[exam.id] ?: 0,
                            onClick = { onOpenExam(exam.id) }
                        )
                    }
                }

                if (school.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.exams_group_school),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                        )
                    }
                    items(school, key = { it.id }) { exam ->
                        ExamCard(
                            exam = exam,
                            testCount = state.testCounts[exam.id] ?: 0,
                            onClick = { onOpenExam(exam.id) }
                        )
                    }
                }

                if (competitive.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.exams_group_competitive),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp, bottom = 2.dp)
                        )
                    }
                    items(competitive, key = { it.id }) { exam ->
                        ExamCard(
                            exam = exam,
                            testCount = state.testCounts[exam.id] ?: 0,
                            onClick = { onOpenExam(exam.id) }
                        )
                    }
                }

                if (state.exams.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.exams_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 32.dp)
                        )
                    }
                }
            }
            }
        }
    }
}
