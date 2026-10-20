package com.example.prayasnow.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.prayasnow.viewmodel.QuizViewModel

@Composable
fun QuizTakingScreen(
    quizId: String,
    viewModel: QuizViewModel = hiltViewModel(),
    onQuizComplete: () -> Unit
) {
    val quizState by viewModel.quizState.collectAsState()
    val currentQuiz by viewModel.currentQuiz.collectAsState()

    LaunchedEffect(quizId) {
        println("🔍 QuizTakingScreen: Loading quiz with ID: $quizId")
        viewModel.loadQuiz(quizId)
    }

    LaunchedEffect(currentQuiz) {
        currentQuiz?.let { viewModel.startQuiz(it) }
    }

    LaunchedEffect(quizState.completed) {
        if (quizState.completed) {
            onQuizComplete()
        }
    }

    currentQuiz?.let { quiz ->
        // Since Quiz represents a single question, use the quiz directly
        Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Progress indicator for multiple questions
                LinearProgressIndicator(
                    progress = if (quizState.totalQuestions > 0) 
                        (quizState.currentQuestionIndex + 1).toFloat() / quizState.totalQuestions.toFloat() 
                    else 1.0f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Question counter for multiple questions
                Text(
                    text = "Question ${quizState.currentQuestionIndex + 1}/${quizState.totalQuestions}",
                    style = MaterialTheme.typography.titleMedium
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Question text
                Text(
                    text = quiz.question,
                    style = MaterialTheme.typography.titleLarge
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Answer options
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quiz.options.forEach { option ->
                        val isSelected = quizState.selectedAnswer == option
                        val isCorrect = quiz.answer == option
                        val showCorrect = quizState.isAnswerSelected && isCorrect
                        val showIncorrect = quizState.isAnswerSelected && isSelected && !isCorrect

                        val backgroundColor = when {
                            showCorrect -> Color.Green.copy(alpha = 0.2f)
                            showIncorrect -> Color.Red.copy(alpha = 0.2f)
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }

                        val borderColor = when {
                            showCorrect -> Color.Green
                            showIncorrect -> Color.Red
                            isSelected -> MaterialTheme.colorScheme.primary
                            else -> Color.Transparent
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = borderColor,
                                    shape = MaterialTheme.shapes.medium
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = backgroundColor
                            ),
                            onClick = {
                                if (!quizState.isAnswerSelected) {
                                    viewModel.selectAnswer(option)
                                }
                            }
                        ) {
                            Text(
                                text = option,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                // Explanation (shown after answer)
                if (quizState.isAnswerSelected) {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = "Explanation:",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = quiz.explanation,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                // Next/Finish button
                Button(
                    onClick = {
                        if (quizState.isAnswerSelected) {
                            viewModel.nextQuestion()
                        }
                    },
                    enabled = run {
                        val key = if (quiz.firebaseId.isNotEmpty()) quiz.firebaseId else quizState.currentQuestionIndex.toString()
                        quizState.isAnswerSelected || quizState.userAnswers[key] != null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp)
                ) {
                    Text(
                        text = if (quizState.currentQuestionIndex + 1 < quizState.totalQuestions) 
                            "Next Question" 
                        else 
                            "Finish Quiz"
                    )
                }
            }
    } ?: run {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    }
}