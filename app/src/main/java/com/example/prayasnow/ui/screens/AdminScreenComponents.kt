package com.example.prayasnow.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.prayasnow.R
import com.example.prayasnow.data.FirebaseQuestion
import com.example.prayasnow.data.FirebaseQuiz
import com.example.prayasnow.data.FirebaseSubject

// ==================== SUBJECTS ====================

@Composable
fun SubjectsContent(
    subjects: List<FirebaseSubject>,
    quizCounts: Map<String, Int>,
    selectedSubject: FirebaseSubject?,
    onSubjectSelect: (FirebaseSubject) -> Unit,
    onAddSubject: () -> Unit,
    onEditSubject: (FirebaseSubject) -> Unit,
    onDeleteSubject: (FirebaseSubject) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Button(onClick = onAddSubject, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.admin_add_subject))
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text(
                    text = stringResource(R.string.admin_subjects_count, subjects.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (subjects.isEmpty()) {
                    EmptyState(
                        icon = Icons.Default.School,
                        title = stringResource(R.string.admin_no_subjects),
                        detail = stringResource(R.string.admin_no_subjects_detail)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(subjects, key = { it.id }) { subject ->
                            SubjectCard(
                                subject = subject,
                                quizCount = quizCounts[subject.id] ?: 0,
                                isSelected = selectedSubject?.id == subject.id,
                                onSelect = { onSubjectSelect(subject) },
                                onEdit = { onEditSubject(subject) },
                                onDelete = { onDeleteSubject(subject) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubjectCard(
    subject: FirebaseSubject,
    quizCount: Int,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        onClick = onSelect
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subject.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subject.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (quizCount == 1) {
                        stringResource(R.string.admin_quiz_count_one, quizCount)
                    } else {
                        stringResource(R.string.admin_quiz_count_many, quizCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = stringResource(R.string.admin_edit_named, subject.name),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.admin_deactivate_named, subject.name),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

// ==================== QUIZZES ====================

@Composable
fun QuizzesContent(
    subjects: List<FirebaseSubject>,
    selectedSubject: FirebaseSubject?,
    quizzes: List<FirebaseQuiz>,
    onSubjectSelect: (FirebaseSubject) -> Unit,
    onAddQuiz: (String) -> Unit,
    onEditQuiz: (FirebaseQuiz) -> Unit,
    onDeleteQuiz: (FirebaseQuiz) -> Unit,
    onAddQuestion: (FirebaseQuiz) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (subjects.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.admin_subject_label),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 184.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(subjects, key = { it.id }) { subject ->
                            FilterChip(
                                onClick = { onSubjectSelect(subject) },
                                label = { Text(subject.name) },
                                selected = selectedSubject?.id == subject.id,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        Button(
            onClick = { selectedSubject?.let { onAddQuiz(it.id) } },
            enabled = selectedSubject != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.admin_add_quiz))
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text(
                    text = when {
                        selectedSubject == null -> stringResource(R.string.admin_select_subject)
                        quizzes.isEmpty() ->
                            stringResource(R.string.admin_no_quizzes_in, selectedSubject.name)
                        else -> stringResource(
                            R.string.admin_quizzes_for,
                            selectedSubject.name,
                            quizzes.size
                        )
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                when {
                    selectedSubject == null -> EmptyState(
                        icon = Icons.Default.Quiz,
                        title = stringResource(R.string.admin_no_subject_selected),
                        detail = stringResource(R.string.admin_pick_subject)
                    )
                    quizzes.isEmpty() -> EmptyState(
                        icon = Icons.Default.Quiz,
                        title = stringResource(R.string.admin_no_quizzes),
                        detail = stringResource(R.string.admin_no_quizzes_detail)
                    )
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quizzes, key = { it.id }) { quiz ->
                            QuizCard(
                                quiz = quiz,
                                onEdit = { onEditQuiz(quiz) },
                                onDelete = { onDeleteQuiz(quiz) },
                                onAddQuestion = { onAddQuestion(quiz) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuizCard(
    quiz: FirebaseQuiz,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddQuestion: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = quiz.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = quiz.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            MetaChip(
                                quiz.difficulty.lowercase()
                                    .replaceFirstChar { it.uppercase() }
                            )
                        }
                        item {
                            MetaChip(stringResource(R.string.admin_minutes, quiz.timeLimit))
                        }
                        item {
                            val count = quiz.questionIds.size
                            MetaChip(
                                if (count == 1) {
                                    stringResource(R.string.admin_question_count_one, count)
                                } else {
                                    stringResource(R.string.admin_question_count_many, count)
                                }
                            )
                        }
                        if (!quiz.isActive) {
                            item { MetaChip(stringResource(R.string.admin_inactive)) }
                        }
                    }
                }

                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.admin_edit_named, quiz.title),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.admin_deactivate_named, quiz.title),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(onClick = onAddQuestion, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.admin_add_question_to_quiz))
            }
        }
    }
}

// ==================== QUESTIONS ====================

@Composable
fun QuestionsContent(
    questions: List<FirebaseQuestion>,
    quizzes: List<FirebaseQuiz>,
    onAddQuestion: () -> Unit,
    onEditQuestion: (FirebaseQuestion) -> Unit,
    onDeleteQuestion: (FirebaseQuestion) -> Unit,
    modifier: Modifier = Modifier
) {
    var filterQuizId by rememberSaveable { mutableStateOf<String?>(null) }
    val quizTitles = quizzes.associate { it.id to it.title }
    val visibleQuestions = questions.filter {
        filterQuizId == null || it.quizId == filterQuizId
    }

    Column(modifier = modifier.fillMaxSize()) {
        Button(
            onClick = onAddQuestion,
            enabled = quizzes.any { it.isActive },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.admin_add_question))
        }

        if (quizzes.none { it.isActive }) {
            Text(
                text = stringResource(R.string.admin_create_quiz_first),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (quizzes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        onClick = { filterQuizId = null },
                        label = { Text(stringResource(R.string.admin_all_questions, questions.size)) },
                        selected = filterQuizId == null
                    )
                }
                items(quizzes.filter { it.isActive }, key = { it.id }) { quiz ->
                    FilterChip(
                        onClick = { filterQuizId = quiz.id },
                        label = { Text(quiz.title) },
                        selected = filterQuizId == quiz.id
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text(
                    text = stringResource(R.string.admin_questions_count, visibleQuestions.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))

                if (visibleQuestions.isEmpty()) {
                    EmptyState(
                        icon = Icons.Default.QuestionAnswer,
                        title = if (questions.isEmpty()) {
                            stringResource(R.string.admin_no_questions)
                        } else {
                            stringResource(R.string.admin_no_questions_in_quiz)
                        },
                        detail = stringResource(R.string.admin_no_questions_detail)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleQuestions, key = { it.id }) { question ->
                            QuestionCard(
                                question = question,
                                quizTitle = quizTitles[question.quizId],
                                onEdit = { onEditQuestion(question) },
                                onDelete = { onDeleteQuestion(question) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuestionCard(
    question: FirebaseQuestion,
    quizTitle: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = question.question,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = quizTitle ?: stringResource(R.string.admin_quiz_id_fallback, question.quizId),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    question.options.forEach { option ->
                        val isCorrect = option == question.correctAnswer
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Icon(
                                if (isCorrect) Icons.Default.CheckCircle
                                else Icons.Default.RadioButtonUnchecked,
                                contentDescription = if (isCorrect) {
                                    stringResource(R.string.cd_correct_answer_option)
                                } else {
                                    null
                                },
                                tint = if (isCorrect) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isCorrect) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    if (question.explanation.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.admin_explanation, question.explanation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetaChip(
                            question.difficulty.lowercase()
                                .replaceFirstChar { it.uppercase() }
                        )
                    }
                }

                Row {
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = stringResource(R.string.admin_edit_question),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.admin_deactivate_question),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

/** A label, not a control: AssistChip's required onClick made these look tappable. */
@Composable
private fun MetaChip(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
