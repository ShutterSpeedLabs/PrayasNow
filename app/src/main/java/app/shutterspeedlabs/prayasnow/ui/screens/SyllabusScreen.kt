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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import app.shutterspeedlabs.prayasnow.data.TopicCoverage
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.viewmodel.SyllabusViewModel

/**
 * Syllabus coverage for one exam.
 *
 * The point of the screen is the untouched topics: a tracker that only shows what the student
 * already practises tells them nothing they did not know.
 */
@Composable
fun SyllabusScreen(
    onBack: () -> Unit,
    onOpenTest: (String) -> Unit,
    viewModel: SyllabusViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            AppTopBar(
                title = state.examName.ifBlank { stringResource(R.string.syllabus_title) },
                onBack = onBack
            )
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0)
    ) { padding ->
        when {
            state.loading -> LoadingBox(modifier = Modifier.padding(padding))

            state.error != null -> EmptyState(
                icon = Icons.Default.Info,
                title = stringResource(R.string.syllabus_title),
                message = state.error.orEmpty(),
                modifier = Modifier.padding(padding)
            )

            state.topics.isEmpty() -> EmptyState(
                icon = Icons.Default.Info,
                title = stringResource(R.string.syllabus_empty_title),
                message = stringResource(R.string.syllabus_empty_message)
            )

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.examCoverage?.let { coverage ->
                    item { CoverageCard(coverage) }
                }

                if (state.untouched.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.syllabus_untouched_title, state.untouched.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                        )
                    }
                    items(state.untouched, key = { "untouched-${it.topic}" }) { topic ->
                        CoverageRow(topic)
                    }
                }

                item {
                    Text(
                        text = stringResource(
                            if (state.untouched.isEmpty()) R.string.syllabus_all_title
                            else R.string.syllabus_started_title
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                }
                // Untouched topics are already listed above, so this list excludes them: the
                // same topic appearing twice in one LazyColumn would be a duplicate key, and a
                // tracker that lists a gap twice is just noise.
                items(state.topics.filterNot { it.untouched }, key = { "started-${it.topic}" }) { topic ->
                    CoverageRow(topic)
                }
            }
        }
    }
}

@Composable
private fun CoverageCard(coverage: TopicCoverage) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.syllabus_overall),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(
                    R.string.syllabus_overall_meta,
                    coverage.attempted,
                    coverage.total,
                    coverage.coveragePercent
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(top = 2.dp)
            )
            LinearProgressIndicator(
                progress = { coverage.coveragePercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .height(6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun CoverageRow(topic: TopicCoverage) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (topic.untouched) Icons.Default.RadioButtonUnchecked
            else Icons.Default.CheckCircle,
            contentDescription = null,
            tint = if (topic.untouched) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp)
        ) {
            Text(
                text = topic.topic,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(
                    R.string.syllabus_topic_meta,
                    topic.attempted,
                    topic.total,
                    topic.accuracyPercent
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = "${topic.coveragePercent}%",
            style = MaterialTheme.typography.labelMedium,
            color = if (topic.untouched) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}