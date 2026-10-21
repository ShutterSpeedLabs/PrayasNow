package com.example.prayasnow.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.res.stringResource
import com.example.prayasnow.R
import com.example.prayasnow.viewmodel.QuizViewModel

/**
 * One question at a time, with immediate feedback and explanation. Answers lock once
 * chosen (practice mode), and leaving mid-quiz now asks first instead of silently
 * discarding the run — progress itself is persisted per answer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizTakingScreen(
    quizId: String,
    onBack: () -> Unit,
    onCompleted: () -> Unit,
    viewModel: QuizViewModel = hiltViewModel()
) {
    val state by viewModel.quizState.collectAsState()
    val question by viewModel.currentQuiz.collectAsState()
    var confirmExit by remember { mutableStateOf(false) }
    var completionHandled by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(quizId) { viewModel.loadQuiz(quizId) }

    // Navigation keeps this screen in the back stack, so without the guard returning
    // from the result would immediately push the result again.
    LaunchedEffect(state.completed) {
        if (state.completed && !completionHandled) {
            completionHandled = true
            onCompleted()
        }
    }

    BackHandler(enabled = !state.completed) {
        if (state.answers.isNotEmpty()) confirmExit = true else onBack()
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(R.string.quiz_leave_title)) },
            text = { Text(stringResource(R.string.quiz_leave_message)) },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; onBack() }) {
                    Text(stringResource(R.string.quiz_leave_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmExit = false }) {
                    Text(stringResource(R.string.quiz_leave_stay))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (state.totalQuestions > 0) {
                            stringResource(
                                R.string.quiz_question_counter,
                                state.currentQuestionIndex + 1,
                                state.totalQuestions
                            )
                        } else {
                            stringResource(R.string.quiz_title_fallback)
                        }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (state.answers.isNotEmpty()) confirmExit = true else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (state.timeLimitSeconds > 0) {
                        val timeLeftDescription = stringResource(
                            R.string.quiz_time_remaining,
                            formatClock(state.remainingSeconds)
                        )
                        Text(
                            text = formatClock(state.remainingSeconds),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.remainingSeconds <= 60) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .semantics { contentDescription = timeLeftDescription }
                        )
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            when {
                state.isLoading -> CircularProgressIndicator()

                !state.error.isNullOrBlank() -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(state.error.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                    TextButton(onClick = { viewModel.loadQuiz(quizId) }) {
                        Text(stringResource(R.string.action_try_again))
                    }
                }

                question == null -> Text(stringResource(R.string.quiz_nothing_to_show))

                else -> QuestionBody(
                    question = question!!,
                    state = state,
                    onSelect = viewModel::selectAnswer,
                    onNext = viewModel::nextQuestion
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionBody(
    question: com.example.prayasnow.data.Quiz,
    state: com.example.prayasnow.data.QuizState,
    onSelect: (String) -> Unit,
    onNext: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        LinearProgressIndicator(
            progress = { state.progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = question.question,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(20.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            question.options.forEachIndexed { index, option ->
                AnswerOption(
                    label = "${('A' + index)}. $option",
                    option = option,
                    selected = state.selectedAnswer == option,
                    revealed = state.isAnswerSelected,
                    isCorrectOption = option.trim() == question.answer.trim(),
                    enabled = !state.isAnswerSelected,
                    onClick = { onSelect(option) }
                )
            }

            if (state.isAnswerSelected) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (state.isAnswerCorrect) {
                                stringResource(R.string.quiz_answer_correct)
                            } else {
                                stringResource(R.string.quiz_answer_incorrect)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = question.explanation.ifBlank {
                                stringResource(R.string.quiz_no_explanation)
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }

        TextButton(
            onClick = onNext,
            enabled = state.isAnswerSelected,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        ) {
            Text(
                if (state.isLastQuestion) stringResource(R.string.quiz_finish)
                else stringResource(R.string.quiz_next)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnswerOption(
    label: String,
    option: String,
    selected: Boolean,
    revealed: Boolean,
    isCorrectOption: Boolean,
    enabled: Boolean,
    onClick: (String) -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    val borderColor = when {
        revealed && isCorrectOption -> MaterialTheme.colorScheme.primary
        revealed && selected -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val container = when {
        revealed && isCorrectOption -> MaterialTheme.colorScheme.primaryContainer
        revealed && selected -> MaterialTheme.colorScheme.errorContainer
        selected -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val optionState = when {
        revealed && isCorrectOption -> stringResource(R.string.quiz_option_correct_state)
        revealed && selected -> stringResource(R.string.quiz_option_your_wrong_state)
        revealed -> stringResource(R.string.quiz_option_incorrect_state)
        selected -> stringResource(R.string.quiz_option_selected_state)
        else -> ""
    }

    Card(
        onClick = { if (enabled) onClick(option) },
        modifier = Modifier
            .fillMaxWidth()
            .border(width = if (revealed) 2.dp else 1.dp, color = borderColor, shape = shape)
            .semantics {
                if (optionState.isNotEmpty()) stateDescription = optionState
            },
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            if (revealed && isCorrectOption) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(R.string.cd_correct_answer),
                    modifier = Modifier.width(18.dp)
                )
            }
        }
    }
}

/** Minutes and seconds, clamped at zero. */
private fun formatClock(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    return "%d:%02d".format(safe / 60, safe % 60)
}
