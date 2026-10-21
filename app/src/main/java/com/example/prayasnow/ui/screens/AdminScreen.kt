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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.res.stringResource
import com.example.prayasnow.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.prayasnow.data.AdminScreen
import com.example.prayasnow.data.FirebaseQuestion
import com.example.prayasnow.data.FirebaseQuiz
import com.example.prayasnow.data.FirebaseSubject
import com.example.prayasnow.viewmodel.AdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(
    adminViewModel: AdminViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val subjects by adminViewModel.subjects.collectAsStateWithLifecycle()
    val selectedSubject by adminViewModel.selectedSubject.collectAsStateWithLifecycle()
    val subjectQuizzes by adminViewModel.subjectQuizzes.collectAsStateWithLifecycle()
    val allQuizzes by adminViewModel.allQuizzes.collectAsStateWithLifecycle()
    val allQuestions by adminViewModel.allQuestions.collectAsStateWithLifecycle()
    val isLoading by adminViewModel.isLoading.collectAsStateWithLifecycle()
    val errorMessage by adminViewModel.errorMessage.collectAsStateWithLifecycle()
    val successMessage by adminViewModel.successMessage.collectAsStateWithLifecycle()
    val adminScreen by adminViewModel.adminScreen.collectAsStateWithLifecycle()
    val hasAdminAccess by adminViewModel.hasAdminAccess.collectAsStateWithLifecycle()
    val isCheckingAccess by adminViewModel.isCheckingAccess.collectAsStateWithLifecycle()

    var showSubjectDialog by remember { mutableStateOf(false) }
    var showQuizDialog by remember { mutableStateOf(false) }
    var showQuestionDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDelete?>(null) }

    if (isCheckingAccess) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (!hasAdminAccess) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                Icons.Default.Lock,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.admin_access_required),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
text = stringResource(R.string.admin_access_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onNavigateBack) {
                Text(stringResource(R.string.admin_go_back))
            }
        }
        return
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.admin_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminScreen.entries.forEach { screen ->
                    FilterChip(
                        onClick = { adminViewModel.setAdminScreen(screen) },
                        label = {
                            Text(
                                when (screen) {
                                    AdminScreen.SUBJECTS ->
                                        stringResource(R.string.admin_tab_subjects)
                                    AdminScreen.QUIZZES ->
                                        stringResource(R.string.admin_tab_quizzes)
                                    AdminScreen.QUESTIONS ->
                                        stringResource(R.string.admin_tab_questions)
                                }
                            )
                        },
                        selected = adminScreen == screen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (errorMessage != null || successMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                MessageCard(
                    message = successMessage ?: errorMessage.orEmpty(),
                    isError = errorMessage != null,
                    onDismiss = adminViewModel::clearMessages
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (adminScreen) {
                AdminScreen.SUBJECTS -> SubjectsContent(
                    subjects = subjects,
                    quizCounts = remember(allQuizzes) {
                        allQuizzes.groupingBy { it.subjectId }.eachCount()
                    },
                    selectedSubject = selectedSubject,
                    onSubjectSelect = adminViewModel::selectSubject,
                    onAddSubject = {
                        adminViewModel.startAddingSubject()
                        showSubjectDialog = true
                    },
                    onEditSubject = { subject ->
                        adminViewModel.startEditingSubject(subject)
                        showSubjectDialog = true
                    },
                    onDeleteSubject = { pendingDelete = PendingDelete.Subject(it) },
                    modifier = Modifier.weight(1f)
                )

                AdminScreen.QUIZZES -> QuizzesContent(
                    subjects = subjects,
                    selectedSubject = selectedSubject,
                    quizzes = subjectQuizzes,
                    onSubjectSelect = adminViewModel::selectSubject,
                    onAddQuiz = { subjectId ->
                        adminViewModel.startAddingQuiz(subjectId)
                        showQuizDialog = true
                    },
                    onEditQuiz = { quiz ->
                        adminViewModel.startEditingQuiz(quiz)
                        showQuizDialog = true
                    },
                    onDeleteQuiz = { pendingDelete = PendingDelete.Quiz(it) },
                    onAddQuestion = { quiz ->
                        adminViewModel.startAddingQuestion(quiz.id)
                        showQuestionDialog = true
                    },
                    modifier = Modifier.weight(1f)
                )

                AdminScreen.QUESTIONS -> QuestionsContent(
                    questions = allQuestions,
                    quizzes = allQuizzes,
                    onAddQuestion = {
                        adminViewModel.startAddingQuestion()
                        showQuestionDialog = true
                    },
                    onEditQuestion = { question ->
                        adminViewModel.startEditingQuestion(question)
                        showQuestionDialog = true
                    },
                    onDeleteQuestion = { pendingDelete = PendingDelete.Question(it) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showSubjectDialog) {
        SubjectFormDialog(
            adminViewModel = adminViewModel,
            onDismiss = {
                showSubjectDialog = false
                adminViewModel.cancelEdit()
            }
        )
    }

    if (showQuizDialog) {
        QuizFormDialog(
            adminViewModel = adminViewModel,
            onDismiss = {
                showQuizDialog = false
                adminViewModel.cancelEdit()
            }
        )
    }

    if (showQuestionDialog) {
        QuestionFormDialog(
            adminViewModel = adminViewModel,
            onDismiss = {
                showQuestionDialog = false
                adminViewModel.cancelEdit()
            }
        )
    }

    pendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.admin_deactivate_title)) },
            text = {
                Text(
                    stringResource(R.string.admin_deactivate_message, pending.label)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        when (pending) {
                            is PendingDelete.Subject -> adminViewModel.deleteSubject(pending.subject)
                            is PendingDelete.Quiz -> adminViewModel.deleteQuiz(pending.quiz)
                            is PendingDelete.Question -> adminViewModel.deleteQuestion(pending.question)
                        }
                        pendingDelete = null
                    }
                ) { Text(stringResource(R.string.admin_deactivate)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                Text(stringResource(R.string.action_cancel))
            }
            }
        )
    }
}

@Composable
private fun MessageCard(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isError) Icons.Default.Error else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.cd_dismiss_message))
            }
        }
    }
}

private sealed interface PendingDelete {
    val label: String

    data class Subject(val subject: FirebaseSubject) : PendingDelete {
        override val label: String get() = subject.name
    }

    data class Quiz(val quiz: FirebaseQuiz) : PendingDelete {
        override val label: String get() = quiz.title
    }

    data class Question(val question: FirebaseQuestion) : PendingDelete {
        override val label: String get() = question.question.take(80)
    }
}
