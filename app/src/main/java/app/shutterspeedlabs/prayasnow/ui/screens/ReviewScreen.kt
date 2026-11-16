package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.ReviewGrade
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.viewmodel.ReviewViewModel

/**
 * The spaced-repetition session.
 *
 * Deliberately plain: a question, a reveal, four grades, next. The value is in *when* the
 * question comes back, not in the session being interesting.
 */
@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    viewModel: ReviewViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.review_title),
                onBack = onBack
            )
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0)
    ) { padding ->
        when {
            state.loading -> LoadingBox(modifier = Modifier.padding(padding))

            state.error != null -> EmptyState(
                icon = Icons.Default.CheckCircle,
                title = stringResource(R.string.review_title),
                message = state.error.orEmpty(),
                modifier = Modifier.padding(padding)
            )

            state.isEmpty -> EmptyState(
                icon = Icons.Default.CheckCircle,
                title = stringResource(R.string.review_empty_title),
                message = stringResource(R.string.review_empty_message),
                modifier = Modifier.padding(padding)
            )

            state.finished -> ReviewFinished(
                reviewed = state.reviewedCount,
                onRestart = viewModel::restart,
                onBack = onBack,
                modifier = Modifier.padding(padding)
            )

            else -> {
                val card = state.current ?: return@Scaffold
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(horizontal = 20.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(
                                R.string.review_progress,
                                state.index + 1,
                                state.total
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.weight(1f))
                        if (card.lapses > 0) {
                            Text(
                                text = stringResource(R.string.review_lapses, card.lapses),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (state.index + 1f) / state.total },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(5.dp)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 16.dp)
                    ) {
                        Text(
                            text = card.text,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (card.topic.isNotBlank()) {
                            Text(
                                text = card.topic,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        card.options.forEachIndexed { index, option ->
                            val correct = index == card.correctIndex
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = if (state.revealed && correct) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            ) {
                                Text(
                                    text = "${'A' + index}. $option",
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (state.revealed) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.review_explanation),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = card.explanation.ifBlank {
                                    stringResource(R.string.review_no_explanation)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }

                    if (!state.revealed) {
                        Button(
                            onClick = viewModel::reveal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.review_reveal))
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.review_grade_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GradeButton(
                                label = stringResource(R.string.review_again),
                                container = MaterialTheme.colorScheme.errorContainer,
                                onClick = { viewModel.grade(ReviewGrade.AGAIN) },
                                modifier = Modifier.weight(1f)
                            )
                            GradeButton(
                                label = stringResource(R.string.review_hard),
                                container = MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { viewModel.grade(ReviewGrade.HARD) },
                                modifier = Modifier.weight(1f)
                            )
                            GradeButton(
                                label = stringResource(R.string.review_good),
                                container = MaterialTheme.colorScheme.primaryContainer,
                                onClick = { viewModel.grade(ReviewGrade.GOOD) },
                                modifier = Modifier.weight(1f)
                            )
                            GradeButton(
                                label = stringResource(R.string.review_easy),
                                container = MaterialTheme.colorScheme.tertiaryContainer,
                                onClick = { viewModel.grade(ReviewGrade.EASY) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeButton(
    label: String,
    container: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = container
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ReviewFinished(
    reviewed: Int,
    onRestart: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.review_done_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.review_done_meta, reviewed),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onBack) {
                Text(stringResource(R.string.action_done))
            }
            Button(onClick = onRestart) {
                Text(stringResource(R.string.review_again_session))
            }
        }
    }
}