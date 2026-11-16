package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.TestType
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.components.TestCard
import app.shutterspeedlabs.prayasnow.viewmodel.ExamDetailViewModel

@Composable
fun ExamDetailScreen(
    onBack: () -> Unit,
    onOpenTest: (String) -> Unit,
    onOpenLeaderboard: (String) -> Unit,
    onOpenSyllabus: (String) -> Unit,
    viewModel: ExamDetailViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            AppTopBar(
                title = state.exam?.name ?: stringResource(R.string.exams_title),
                onBack = onBack,
                actions = {
                    val examId = state.exam?.id
                    if (examId != null) {
                        IconButton(onClick = { onOpenLeaderboard(examId) }) {
                            Icon(
                                Icons.Default.EmojiEvents,
                                contentDescription = stringResource(R.string.leaderboard_action)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.loading -> LoadingBox(modifier = Modifier.padding(padding))
            state.exam == null -> EmptyState(
                icon = Icons.Default.Quiz,
                title = stringResource(R.string.exam_missing_title),
                message = stringResource(R.string.exam_missing_message),
                modifier = Modifier.padding(padding),
                actionLabel = stringResource(R.string.action_back),
                action = onBack
            )
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column {
                        if (state.exam!!.description.isNotBlank()) {
                            Text(
                                text = state.exam!!.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        Text(
                            text = stringResource(R.string.exam_tests_title, state.tests.size),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        SyllabusEntry(onOpen = { onOpenSyllabus(state.exam!!.id) })
                    }
                }
                if (state.tests.isEmpty()) {
                    item {
                        EmptyState(
                            icon = Icons.Default.Quiz,
                            title = stringResource(R.string.exam_no_tests_title),
                            message = stringResource(R.string.exam_no_tests_message)
                        )
                    }
                } else {
                    // Group previous-year papers by the year of the paper, newest first:
                    // a PYQ browse is "what was asked in 2024", not one flat list of 364
                    // papers. Other test types keep the flat list below.
                    val pyq = state.tests.filter { it.type == TestType.PREVIOUS_YEAR }
                    val others = state.tests.filterNot { it.type == TestType.PREVIOUS_YEAR }
                    val pyqByYear = pyq.groupBy { it.pyqYear }.entries
                        .sortedByDescending { it.key }

                    pyqByYear.forEach { (year, papers) ->
                        item(key = "pyq-year-$year") {
                            Text(
                                text = if (year > 0) {
                                    stringResource(R.string.pyq_year_header, year, papers.size)
                                } else {
                                    stringResource(R.string.pyq_year_undated, papers.size)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                            )
                        }
                        items(papers, key = { it.id }) { test ->
                            TestCard(
                                test = test,
                                onClick = { onOpenTest(test.id) },
                                bestPercent = state.bestPercentByTest[test.id],
                                attemptCount = state.attemptsByTest[test.id] ?: 0
                            )
                        }
                    }

                    if (others.isNotEmpty()) {
                        item(key = "other-tests-header") {
                            Text(
                                text = stringResource(R.string.exam_other_tests, others.size),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)
                            )
                        }
                        items(others, key = { it.id }) { test ->
                            TestCard(
                                test = test,
                                onClick = { onOpenTest(test.id) },
                                bestPercent = state.bestPercentByTest[test.id],
                                attemptCount = state.attemptsByTest[test.id] ?: 0
                            )
                        }
                    }
                }
            }
        }
    }
}


/** Entry to syllabus coverage: what the student has met, and what is left. */
@Composable
private fun SyllabusEntry(onOpen: () -> Unit) {
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Checklist,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    text = stringResource(R.string.syllabus_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.syllabus_entry_meta),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
