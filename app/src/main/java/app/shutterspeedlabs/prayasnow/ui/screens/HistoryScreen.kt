package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.Attempt
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.components.StatTile
import app.shutterspeedlabs.prayasnow.ui.formatShortDate
import app.shutterspeedlabs.prayasnow.ui.formatStudyTime
import app.shutterspeedlabs.prayasnow.viewmodel.HistoryViewModel

@Composable
fun HistoryScreen(
    onOpenAttempt: (String) -> Unit,
    onExplore: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = { AppTopBar(title = stringResource(R.string.history_title)) },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0)
    ) { padding ->
        if (state.loading) {
            LoadingBox(modifier = Modifier.padding(padding))
        } else if (state.attempts.isEmpty()) {
            EmptyState(
                icon = Icons.Default.History,
                title = stringResource(R.string.history_empty_title),
                message = stringResource(R.string.history_empty_message),
                modifier = Modifier.padding(padding),
                actionLabel = stringResource(R.string.history_explore),
                action = onExplore
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile(
                            value = "${state.stats.totalAttempts}",
                            label = stringResource(R.string.home_stat_tests),
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            value = "${state.stats.averagePercent}%",
                            label = stringResource(R.string.history_avg_score),
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            value = formatStudyTime(state.stats.studyMinutes),
                            label = stringResource(R.string.history_study_time),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                items(state.attempts, key = { it.attemptId }) { attempt ->
                    AttemptRow(attempt = attempt, onClick = { onOpenAttempt(attempt.attemptId) })
                }
            }
        }
    }
}

@Composable
private fun AttemptRow(attempt: Attempt, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attempt.testTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${attempt.examName} • ${formatShortDate(attempt.submittedAtMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.size(2.dp))
                Text(
                    text = stringResource(
                        R.string.history_attempt_meta,
                        attempt.correctCount,
                        attempt.totalQuestions,
                        attempt.accuracyPercent
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${attempt.percent}%",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
