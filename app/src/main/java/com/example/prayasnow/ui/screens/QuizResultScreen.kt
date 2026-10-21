package com.example.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.res.stringResource
import com.example.prayasnow.R
import com.example.prayasnow.viewmodel.QuizResultViewModel
import com.example.prayasnow.viewmodel.ReviewRow

/**
 * Shows the submitted attempt. The denominator comes from the attempt's own
 * `maxScore`, which fixes the previous `"score / 1"` hardcode that rendered a
 * 10-question result as 400%.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizResultScreen(
    quizId: String,
    onRetry: () -> Unit,
    onBackHome: () -> Unit,
    viewModel: QuizResultViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(quizId) { viewModel.load(quizId) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.result_title)) })
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                state.isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }

                state.attempt == null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        state.error ?: stringResource(R.string.result_none),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = onBackHome) {
                        Text(stringResource(R.string.result_back_home))
                    }
                }

                else -> {
                    val attempt = state.attempt!!
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        stringResource(R.string.result_score_label),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = stringResource(R.string.result_score, attempt.score, attempt.maxScore),
                                        style = MaterialTheme.typography.displaySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.result_summary,
                                            attempt.percent,
                                            attempt.correctCount,
                                            attempt.totalQuestions
                                        ),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    if (attempt.timeSpentSeconds > 0) {
                                        Text(
                                            text = stringResource(
                                                R.string.result_time,
                                                attempt.timeSpentSeconds / 60,
                                                attempt.timeSpentSeconds % 60
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        item { Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(onClick = onRetry, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.action_try_again))
                            }
                            Spacer(Modifier.width(12.dp))
                            TextButton(onClick = onBackHome, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.result_back_home))
                            }
                        } }

                        if (state.review.isNotEmpty()) {
                            item {
                                Text(
                                    stringResource(R.string.result_review),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            itemsIndexed(state.review, key = { index, _ -> index }) { index, row ->
                                ReviewCard(number = index + 1, row = row)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(number: Int, row: ReviewRow) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (row.isCorrect) Icons.Default.CheckCircle else Icons.Default.Cancel,
                    contentDescription = if (row.isCorrect) {
                        stringResource(R.string.result_correct)
                    } else {
                        stringResource(R.string.result_incorrect)
                    },
                    tint = if (row.isCorrect) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.result_question, number, row.question),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.result_your_answer,
                    row.yourAnswer ?: stringResource(R.string.result_left_blank)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = if (row.isCorrect) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
            if (!row.isCorrect) {
                Text(
                    text = stringResource(R.string.result_correct_answer, row.correctAnswer),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (row.explanation.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = row.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
