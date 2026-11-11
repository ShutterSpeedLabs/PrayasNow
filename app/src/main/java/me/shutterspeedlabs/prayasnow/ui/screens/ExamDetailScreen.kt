package me.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import me.shutterspeedlabs.prayasnow.R
import me.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import me.shutterspeedlabs.prayasnow.ui.components.EmptyState
import me.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import me.shutterspeedlabs.prayasnow.ui.components.TestCard
import me.shutterspeedlabs.prayasnow.viewmodel.ExamDetailViewModel

@Composable
fun ExamDetailScreen(
    onBack: () -> Unit,
    onOpenTest: (String) -> Unit,
    onOpenLeaderboard: (String) -> Unit,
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
                    items(state.tests, key = { it.id }) { test ->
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
