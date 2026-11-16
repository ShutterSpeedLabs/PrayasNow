package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.Exam
import app.shutterspeedlabs.prayasnow.data.ExamCategory
import app.shutterspeedlabs.prayasnow.data.Question
import app.shutterspeedlabs.prayasnow.data.QuestionReport
import app.shutterspeedlabs.prayasnow.data.QuestionReference
import app.shutterspeedlabs.prayasnow.data.ReferenceSource
import app.shutterspeedlabs.prayasnow.data.Test
import app.shutterspeedlabs.prayasnow.data.TestSection
import app.shutterspeedlabs.prayasnow.data.TestType
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.ConfirmDialog
import app.shutterspeedlabs.prayasnow.ui.label
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.formatDate
import app.shutterspeedlabs.prayasnow.ui.components.reportReasonLabel
import app.shutterspeedlabs.prayasnow.ui.components.TypeBadge
import app.shutterspeedlabs.prayasnow.viewmodel.AdminUiState
import app.shutterspeedlabs.prayasnow.viewmodel.AdminViewModel
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AdminScreen(
    onBack: () -> Unit,
    viewModel: AdminViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Ids, not objects, so an open dialog survives recreation (rotation) pointing at
    // the same row; a fresh "add" keeps the id null and the dialog generates one.
    var showExamForm by rememberSaveable { mutableStateOf(false) }
    var editingExamId by rememberSaveable { mutableStateOf<String?>(null) }
    var showTestForm by rememberSaveable { mutableStateOf(false) }
    var editingTestId by rememberSaveable { mutableStateOf<String?>(null) }
    var showQuestionForm by rememberSaveable { mutableStateOf(false) }
    var editingQuestionId by rememberSaveable { mutableStateOf<String?>(null) }

    var deactivateExamId by rememberSaveable { mutableStateOf<String?>(null) }
    var deactivateTestId by rememberSaveable { mutableStateOf<String?>(null) }
    var deactivateQuestionId by rememberSaveable { mutableStateOf<String?>(null) }

    val editingExam = state.exams.find { it.id == editingExamId }
    // A still-set id whose row vanished (deleted elsewhere) must not reopen the dialog
    // as an "add" that would recycle the old id.
    if (showExamForm && (editingExamId == null || editingExam != null)) {
        ExamFormDialog(
            existing = editingExam,
            suggestedSortOrder = state.exams.size,
            onSave = {
                showExamForm = false
                viewModel.saveExam(it)
            },
            onDismiss = { showExamForm = false }
        )
    }

    val editingTest = state.tests.find { it.id == editingTestId }
    if (showTestForm && (editingTestId == null || editingTest != null)) {
        val examId = state.selectedExamId
        if (examId == null) {
            // Deferred: writing here during composition restarts AdminScreen every frame.
            LaunchedEffect(Unit) { showTestForm = false }
        } else {
            TestFormDialog(
                examId = examId,
                existing = editingTest,
                suggestedSortOrder = state.tests.size,
                onSave = {
                    showTestForm = false
                    viewModel.saveTest(it)
                },
                onDismiss = { showTestForm = false }
            )
        }
    }

    val editingQuestion = state.questions.find { it.id == editingQuestionId }
    if (showQuestionForm && (editingQuestionId == null || editingQuestion != null)) {
        val test = state.selectedTest
        if (test == null) {
            LaunchedEffect(Unit) { showQuestionForm = false }
        } else {
            QuestionFormDialog(
                test = test,
                existing = editingQuestion,
                onSave = {
                    showQuestionForm = false
                    viewModel.saveQuestion(it)
                },
                onDismiss = { showQuestionForm = false }
            )
        }
    }

    state.exams.find { it.id == deactivateExamId }?.let { exam ->
        ConfirmDialog(
            title = stringResource(R.string.admin_deactivate_exam_title),
            message = stringResource(R.string.admin_deactivate_exam_message, exam.name),
            confirmLabel = stringResource(R.string.admin_deactivate),
            destructive = true,
            onConfirm = {
                deactivateExamId = null
                viewModel.deactivateExam(exam)
            },
            onDismiss = { deactivateExamId = null }
        )
    }
    state.tests.find { it.id == deactivateTestId }?.let { test ->
        ConfirmDialog(
            title = stringResource(R.string.admin_deactivate_test_title),
            message = stringResource(R.string.admin_deactivate_test_message, test.title),
            confirmLabel = stringResource(R.string.admin_deactivate),
            destructive = true,
            onConfirm = {
                deactivateTestId = null
                viewModel.deactivateTest(test)
            },
            onDismiss = { deactivateTestId = null }
        )
    }
    state.questions.find { it.id == deactivateQuestionId }?.let { question ->
        ConfirmDialog(
            title = stringResource(R.string.admin_remove_question_title),
            message = stringResource(R.string.admin_remove_question_message),
            confirmLabel = stringResource(R.string.admin_remove),
            destructive = true,
            onConfirm = {
                deactivateQuestionId = null
                viewModel.deactivateQuestion(question)
            },
            onDismiss = { deactivateQuestionId = null }
        )
    }

    Scaffold(
        topBar = {
            AppTopBar(title = stringResource(R.string.admin_title), onBack = onBack)
        }
    ) { padding ->
        when {
            state.checkingAccess -> LoadingBox(modifier = Modifier.padding(padding))
            !state.isAdmin -> EmptyState(
                icon = Icons.Default.Info,
                title = stringResource(R.string.admin_access_required),
                message = stringResource(R.string.admin_access_explanation),
                modifier = Modifier.padding(padding),
                actionLabel = stringResource(R.string.admin_go_back),
                action = onBack
            )
            else -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                if (state.busy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                TabRow(selectedTabIndex = tab) {
                    Tab(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        text = { Text(stringResource(R.string.admin_tab_content)) }
                    )
                    Tab(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        text = { Text(stringResource(R.string.admin_tab_import)) }
                    )
                    Tab(
                        selected = tab == 2,
                        onClick = { tab = 2; viewModel.loadReports() },
                        text = { Text(stringResource(R.string.admin_reports_title)) }
                    )
                }
                state.message?.let { message ->
                    AdminBanner(message = message, isError = false, onDismiss = viewModel::clearMessages)
                }
                state.error?.let { message ->
                    AdminBanner(message = message, isError = true, onDismiss = viewModel::clearMessages)
                }
                if (tab == 0) {
                    ContentTab(
                        state = state,
                        onAddExam = {
                            editingExamId = null
                            showExamForm = true
                        },
                        onEditExam = { exam ->
                            editingExamId = exam.id
                            showExamForm = true
                        },
                        onDeactivateExam = { deactivateExamId = it.id },
                        onSelectExam = viewModel::selectExam,
                        onAddTest = {
                            editingTestId = null
                            showTestForm = true
                        },
                        onEditTest = { test ->
                            editingTestId = test.id
                            showTestForm = true
                        },
                        onDeactivateTest = { deactivateTestId = it.id },
                        onSelectTest = viewModel::selectTest,
                        onAddQuestion = {
                            editingQuestionId = null
                            showQuestionForm = true
                        },
                        onEditQuestion = { question ->
                            editingQuestionId = question.id
                            showQuestionForm = true
                        },
                        onDeactivateQuestion = { deactivateQuestionId = it.id }
                    )
                } else if (tab == 1) {
                    ImportTab(
                        state = state,
                        onImport = viewModel::importJson,
                        onPublishStarter = viewModel::publishStarterContent
                    )
                } else {
                    ReportsTab(
                        reports = state.reports,
                        loading = state.reportsLoading,
                        onResolve = viewModel::resolveReport,
                        onDismiss = viewModel::dismissReport
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminBanner(message: String, isError: Boolean, onDismiss: () -> Unit) {
    Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer
        else MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        }
    }
}

@Composable
private fun ContentTab(
    state: AdminUiState,
    onAddExam: () -> Unit,
    onEditExam: (Exam) -> Unit,
    onDeactivateExam: (Exam) -> Unit,
    onSelectExam: (String) -> Unit,
    onAddTest: () -> Unit,
    onEditTest: (Test) -> Unit,
    onDeactivateTest: (Test) -> Unit,
    onSelectTest: (String) -> Unit,
    onAddQuestion: () -> Unit,
    onEditQuestion: (Question) -> Unit,
    onDeactivateQuestion: (Question) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item {
            AdminSectionHeader(
                title = stringResource(R.string.admin_exams_count, state.exams.size),
                actionLabel = stringResource(R.string.admin_add_exam),
                onAction = onAddExam
            )
        }
        if (state.exams.isEmpty()) {
            item { Text(stringResource(R.string.admin_no_exams), style = MaterialTheme.typography.bodyMedium) }
        }
        items(state.exams, key = { it.id }) { exam ->
            AdminExamRow(
                exam = exam,
                selected = state.selectedExamId == exam.id,
                onClick = { onSelectExam(exam.id) },
                onEdit = { onEditExam(exam) },
                onDeactivate = { onDeactivateExam(exam) }
            )
        }

        state.selectedExamId?.let { examId ->
            item {
                AdminSectionHeader(
                    title = stringResource(R.string.admin_tests_in_exam, examId, state.tests.size),
                    actionLabel = stringResource(R.string.admin_add_test),
                    onAction = onAddTest
                )
            }
            if (state.tests.isEmpty()) {
                item { Text(stringResource(R.string.admin_no_tests), style = MaterialTheme.typography.bodySmall) }
            }
            items(state.tests, key = { it.id }) { test ->
                AdminTestRow(
                    test = test,
                    selected = state.selectedTest?.id == test.id,
                    onClick = { onSelectTest(test.id) },
                    onEdit = { onEditTest(test) },
                    onDeactivate = { onDeactivateTest(test) }
                )
            }

            val selectedTest = state.selectedTest
            if (selectedTest != null) {
                item {
                    AdminSectionHeader(
                        title = stringResource(R.string.admin_questions_in_test, selectedTest.title, state.questions.size),
                        actionLabel = stringResource(R.string.admin_add_question),
                        onAction = onAddQuestion
                    )
                }
                if (state.questions.isEmpty()) {
                    item { Text(stringResource(R.string.admin_no_questions), style = MaterialTheme.typography.bodySmall) }
                }
                items(state.questions, key = { it.id }) { question ->
                    AdminQuestionRow(
                        question = question,
                        onEdit = { onEditQuestion(question) },
                        onDeactivate = { onDeactivateQuestion(question) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminSectionHeader(title: String, actionLabel: String, onAction: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAction) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(actionLabel, modifier = Modifier.padding(start = 2.dp))
        }
    }
}

@Composable
private fun AdminExamRow(
    exam: Exam,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDeactivate: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = exam.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(
                        R.string.admin_exam_meta,
                        exam.category.name.lowercase(),
                        exam.groupName,
                        exam.id
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!exam.isActive) Badge(stringResource(R.string.admin_inactive))
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.admin_edit_exam))
            }
            IconButton(onClick = onDeactivate) {
                Icon(Icons.Default.Block, contentDescription = stringResource(R.string.admin_deactivate_exam_cd))
            }
        }
    }
}

@Composable
private fun AdminTestRow(
    test: Test,
    selected: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDeactivate: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = test.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TypeBadge(test.type)
                    Text(
                        text = stringResource(
                            R.string.admin_test_meta,
                            test.questionCount,
                            if (test.timed) stringResource(R.string.test_minutes, test.durationMinutes)
                            else stringResource(R.string.test_untimed)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!test.isActive) Badge(stringResource(R.string.admin_inactive))
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.admin_edit_test))
            }
            IconButton(onClick = onDeactivate) {
                Icon(Icons.Default.Block, contentDescription = stringResource(R.string.admin_deactivate_test_cd))
            }
        }
    }
}

@Composable
private fun AdminQuestionRow(
    question: Question,
    onEdit: () -> Unit,
    onDeactivate: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = question.text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.admin_answer_meta,
                        question.options.getOrElse(question.correctIndex) { "?" },
                        question.topic
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.admin_edit_question))
            }
            IconButton(onClick = onDeactivate) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.admin_remove_question_cd))
            }
        }
    }
}

@Composable
private fun Badge(text: String) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/**
 * The pending queue. Each card carries the question text and the marked answer as they were
 * when the report was filed, so an admin can judge the flag without opening the catalogue,
 * and without the entry having moved underneath them.
 */
@Composable
private fun ReportsTab(
    reports: List<QuestionReport>,
    loading: Boolean,
    onResolve: (String) -> Unit,
    onDismiss: (String) -> Unit
) {
    if (loading && reports.isEmpty()) {
        LoadingBox(Modifier.fillMaxSize())
        return
    }
    if (reports.isEmpty()) {
        EmptyState(
            icon = Icons.Outlined.Flag,
            title = stringResource(R.string.admin_reports_title),
            message = stringResource(R.string.admin_reports_empty),
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(reports, key = { it.id }) { report ->
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = reportReasonLabel(report.reason),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatDate(report.createdAtMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = report.questionText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    if (report.markedAnswer.isNotBlank()) {
                        Text(
                            text = stringResource(
                                R.string.admin_report_answer_label
                            ) + ": " + report.markedAnswer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    Text(
                        text = report.comment.ifBlank {
                            stringResource(R.string.admin_report_no_comment)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onResolve(report.id) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.admin_report_resolve))
                        }
                        OutlinedButton(
                            onClick = { onDismiss(report.id) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.admin_report_dismiss))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportTab(
    state: AdminUiState,
    onImport: (String) -> Unit,
    onPublishStarter: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importText by rememberSaveable { mutableStateOf("") }
    var importName by rememberSaveable { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (text != null) {
                importText = text
                importName = uri.lastPathSegment?.substringAfterLast('/') ?: "content.json"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Text(stringResource(R.string.admin_bulk_import), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.admin_bulk_import_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        OutlinedButton(
            onClick = { picker.launch(arrayOf("application/json", "text/plain")) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            enabled = !state.busy
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = null)
            Text(
                text = if (importName.isBlank()) stringResource(R.string.admin_choose_file) else importName,
                modifier = Modifier.padding(start = 8.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (importText.isNotBlank()) {
            Text(
                text = stringResource(R.string.admin_chars_loaded, importText.length),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Button(
            onClick = { onImport(importText) },
            enabled = importText.isNotBlank() && !state.busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        ) {
            if (state.busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text(stringResource(R.string.admin_import_button))
            }
        }

        if (state.importErrors.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.admin_problems_found),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                    state.importErrors.take(20).forEach { error ->
                        Text(
                            text = stringResource(R.string.admin_error_bullet, error),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
        Text(stringResource(R.string.admin_starter_content), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.admin_starter_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        OutlinedButton(
            onClick = onPublishStarter,
            enabled = !state.busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
        ) {
            Icon(Icons.Default.Check, contentDescription = null)
            Text(stringResource(R.string.admin_publish_starter), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun ExamFormDialog(
    existing: Exam?,
    suggestedSortOrder: Int,
    onSave: (Exam) -> Unit,
    onDismiss: () -> Unit
) {
    val id = remember { existing?.id ?: "exam-${UUID.randomUUID().toString().take(8)}" }
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var shortName by remember { mutableStateOf(existing?.shortName.orEmpty()) }
    var groupName by remember { mutableStateOf(existing?.groupName.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var category by remember { mutableStateOf(existing?.category ?: ExamCategory.COMPETITIVE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.admin_add_exam else R.string.admin_edit_exam)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.admin_exam_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortName,
                    onValueChange = { shortName = it },
                    label = { Text(stringResource(R.string.admin_short_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text(stringResource(R.string.admin_group)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.admin_description)) },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                Row(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = category == ExamCategory.SCHOOL,
                        onClick = { category = ExamCategory.SCHOOL },
                        label = { Text(stringResource(R.string.exams_filter_school)) }
                    )
                    FilterChip(
                        selected = category == ExamCategory.COMPETITIVE,
                        onClick = { category = ExamCategory.COMPETITIVE },
                        label = { Text(stringResource(R.string.exams_filter_competitive)) }
                    )
                    FilterChip(
                        selected = category == ExamCategory.CURRENT_AFFAIRS,
                        onClick = { category = ExamCategory.CURRENT_AFFAIRS },
                        label = { Text(stringResource(R.string.exams_filter_current_affairs)) }
                    )
                }
                Text(
                    text = stringResource(R.string.admin_id_label, id),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        (existing ?: Exam(
                            id = id,
                            name = "",
                            shortName = "",
                            description = "",
                            category = category,
                            groupName = "",
                            sortOrder = suggestedSortOrder
                        )).copy(
                            name = name.trim(),
                            shortName = shortName.trim().ifBlank { name.trim().take(18) },
                            groupName = groupName.trim(),
                            description = description.trim(),
                            category = category
                        )
                    )
                },
                enabled = name.isNotBlank()
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun TestFormDialog(
    examId: String,
    existing: Test?,
    suggestedSortOrder: Int,
    onSave: (Test) -> Unit,
    onDismiss: () -> Unit
) {
    val id = remember { existing?.id ?: "test-${UUID.randomUUID().toString().take(8)}" }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type ?: TestType.SECTIONAL) }
    var duration by remember { mutableStateOf((existing?.durationMinutes ?: 0).toString()) }
    var negative by remember { mutableStateOf((existing?.negativeMarkingPercent ?: 0).toString()) }
    var sectionName by remember {
        mutableStateOf(existing?.sections?.firstOrNull()?.name.orEmpty())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.admin_add_test else R.string.admin_edit_test)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.admin_test_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.admin_description)) },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                Text(stringResource(R.string.admin_type), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TestType.entries.toList()) { entry ->
                        FilterChip(
                            selected = type == entry,
                            onClick = { type = entry },
                            label = { Text(entry.label()) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = duration,
                        onValueChange = { duration = it.filter { char -> char.isDigit() }.take(3) },
                        label = { Text(stringResource(R.string.admin_minutes)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = negative,
                        onValueChange = { negative = it.filter { char -> char.isDigit() }.take(3) },
                        label = { Text(stringResource(R.string.admin_negative_percent)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = sectionName,
                    onValueChange = { sectionName = it },
                    label = { Text(stringResource(R.string.admin_section_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                Text(
                    text = stringResource(R.string.admin_id_label, id),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val resolvedDuration = duration.toIntOrNull()?.coerceIn(0, 600) ?: 0
                    val resolvedNegative = negative.toIntOrNull()?.coerceIn(0, 100) ?: 0
                    val sections = existing?.sections?.takeIf { it.isNotEmpty() }
                        ?: listOf(TestSection("$id-s1", sectionName.trim().ifBlank { "General" }))
                    onSave(
                        Test(
                            id = id,
                            examId = examId,
                            title = title.trim(),
                            description = description.trim(),
                            type = type,
                            durationMinutes = resolvedDuration,
                            negativeMarkingPercent = resolvedNegative,
                            sections = sections,
                            questionCount = existing?.questionCount ?: 0,
                            maxMarks = existing?.maxMarks ?: 0,
                            difficulty = existing?.difficulty ?: "MEDIUM",
                            isPublished = true,
                            isActive = existing?.isActive ?: true,
                            sortOrder = existing?.sortOrder ?: suggestedSortOrder
                        )
                    )
                },
                enabled = title.isNotBlank()
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

@Composable
private fun refSourceLabel(type: ReferenceSource): String = stringResource(
    when (type) {
        ReferenceSource.NCERT -> R.string.ref_source_ncert
        ReferenceSource.PREVIOUS_YEAR -> R.string.ref_source_previous_year
        ReferenceSource.BOOK -> R.string.ref_source_book
        ReferenceSource.WEB -> R.string.ref_source_web
        ReferenceSource.AUTHORED -> R.string.ref_source_authored
    }
)

@Composable
private fun QuestionFormDialog(
    test: Test,
    existing: Question?,
    onSave: (Question) -> Unit,
    onDismiss: () -> Unit
) {
    val id = remember { existing?.id ?: "q-${UUID.randomUUID().toString().take(8)}" }
    var text by remember { mutableStateOf(existing?.text.orEmpty()) }
    var explanation by remember { mutableStateOf(existing?.explanation.orEmpty()) }
    var topic by remember { mutableStateOf(existing?.topic.orEmpty()) }
    var refType by remember { mutableStateOf(existing?.reference?.sourceType ?: ReferenceSource.AUTHORED) }
    var refSource by remember { mutableStateOf(existing?.reference?.source.orEmpty()) }
    var refDetail by remember { mutableStateOf(existing?.reference?.detail.orEmpty()) }
    var refLocator by remember { mutableStateOf(existing?.reference?.locator.orEmpty()) }
    var refYear by remember {
        mutableStateOf((existing?.reference?.year ?: 0).takeIf { it > 0 }?.toString().orEmpty())
    }
    var refUrl by remember { mutableStateOf(existing?.reference?.url.orEmpty()) }
    var refDate by remember { mutableStateOf(existing?.reference?.date.orEmpty()) }
    var imageUrl by remember { mutableStateOf(existing?.imageUrl.orEmpty()) }
    var points by remember { mutableStateOf((existing?.points ?: 1).toString()) }
    var correctIndex by remember { mutableIntStateOf(existing?.correctIndex ?: 0) }
    val options = remember {
        mutableStateListOf<String>().apply {
            addAll(existing?.options ?: listOf("", "", "", ""))
        }
    }
    val sections = test.sections.ifEmpty {
        listOf(TestSection("${test.id}-s1", "General"))
    }
    var sectionIndex by remember {
        mutableIntStateOf(
            existing?.sectionId
                ?.let { id -> sections.indexOfFirst { it.id == id } }
                ?.takeIf { it >= 0 }
                ?: 0
        )
    }
    val section = sections[sectionIndex.coerceIn(sections.indices)]
    val canSave = text.isNotBlank() &&
        options.size >= 2 &&
        options.all { it.isNotBlank() } &&
        options.map { it.trim().lowercase() }.distinct().size == options.size &&
        correctIndex in options.indices &&
        // A citation that names no book or paper is the kind of empty reference that
        // looks authoritative in the player, so the form refuses to save one.
        (refType == ReferenceSource.AUTHORED || refSource.isNotBlank()) &&
        (imageUrl.trim().isEmpty() ||
            imageUrl.trim().startsWith("http://") || imageUrl.trim().startsWith("https://"))

    fun buildReference(): QuestionReference? {
        val untouched = refType == ReferenceSource.AUTHORED &&
            refSource.isBlank() && refDetail.isBlank() && refLocator.isBlank() &&
            refUrl.isBlank() && refDate.isBlank()
        if (untouched) return null
        return QuestionReference(
            sourceType = refType,
            source = refSource.trim(),
            detail = refDetail.trim(),
            locator = refLocator.trim(),
            year = refYear.toIntOrNull() ?: 0,
            url = refUrl.trim(),
            date = refDate.trim()
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.admin_add_question else R.string.admin_edit_question)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.admin_question_label)) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (sections.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sections.forEachIndexed { chipIndex, sectionItem ->
                            FilterChip(
                                selected = sectionIndex == chipIndex,
                                onClick = { sectionIndex = chipIndex },
                                label = { Text(sectionItem.name) }
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.admin_options_hint),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 10.dp)
                )
                options.forEachIndexed { index, option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = correctIndex == index,
                            onClick = { correctIndex = index }
                        )
                        OutlinedTextField(
                            value = option,
                            onValueChange = { options[index] = it },
                            label = { Text(stringResource(R.string.admin_option_number, index + 1)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (options.size > 2) {
                            IconButton(onClick = {
                                options.removeAt(index)
                                // Indexes above the removed option shift down; the
                                // removed one leaves no correct answer at all (canSave
                                // then forces the admin to re-pick one) instead of
                                // silently marking a different option correct.
                                correctIndex = when {
                                    correctIndex > index -> correctIndex - 1
                                    correctIndex == index -> -1
                                    else -> correctIndex
                                }
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.admin_remove_option))
                            }
                        }
                    }
                }
                if (options.size < 6) {
                    TextButton(
                        onClick = { options.add("") },
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.admin_add_option), modifier = Modifier.padding(start = 4.dp))
                    }
                }
                OutlinedTextField(
                    value = explanation,
                    onValueChange = { explanation = it },
                    label = { Text(stringResource(R.string.admin_explanation)) },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                OutlinedTextField(
                    value = imageUrl,
                    onValueChange = { imageUrl = it },
                    label = { Text(stringResource(R.string.question_image_url)) },
                    placeholder = { Text(stringResource(R.string.question_image_url_hint)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                if (imageUrl.trim().isNotEmpty() &&
                    !imageUrl.trim().startsWith("http://") && !imageUrl.trim().startsWith("https://")
                ) {
                    Text(
                        text = stringResource(R.string.question_image_url_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = topic,
                        onValueChange = { topic = it },
                        label = { Text(stringResource(R.string.admin_topic)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = points,
                        onValueChange = { points = it.filter { char -> char.isDigit() }.take(3) },
                        label = { Text(stringResource(R.string.admin_points)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.5f)
                    )
                }

                Text(
                    text = stringResource(R.string.admin_ref_source_type),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReferenceSource.entries.forEach { type ->
                        FilterChip(
                            selected = refType == type,
                            onClick = { refType = type },
                            label = { Text(refSourceLabel(type)) }
                        )
                    }
                }
                if (refType != ReferenceSource.AUTHORED) {
                    OutlinedTextField(
                        value = refSource,
                        onValueChange = { refSource = it },
                        label = { Text(stringResource(R.string.admin_ref_source)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                    OutlinedTextField(
                        value = refDetail,
                        onValueChange = { refDetail = it },
                        label = { Text(stringResource(R.string.admin_ref_detail)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = refLocator,
                            onValueChange = { refLocator = it },
                            label = { Text(stringResource(R.string.admin_ref_locator)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = refYear,
                            onValueChange = { refYear = it.filter(Char::isDigit).take(4) },
                            label = { Text(stringResource(R.string.admin_ref_year)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.5f)
                        )
                    }
                    OutlinedTextField(
                        value = refUrl,
                        onValueChange = { refUrl = it },
                        label = { Text(stringResource(R.string.admin_ref_url)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                    OutlinedTextField(
                        value = refDate,
                        onValueChange = { refDate = it.take(10) },
                        label = { Text(stringResource(R.string.admin_ref_date)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        Question(
                            id = id,
                            testId = test.id,
                            examId = test.examId,
                            sectionId = section.id,
                            sectionName = section.name,
                            text = text.trim(),
                            options = options.map { it.trim() },
                            correctIndex = correctIndex,
                            explanation = explanation.trim(),
                            points = points.toIntOrNull()?.coerceIn(1, 100) ?: 1,
                            topic = topic.trim(),
                            difficulty = existing?.difficulty ?: "MEDIUM",
                            orderIndex = existing?.orderIndex ?: -1,
                            reference = buildReference(),
                            imageUrl = imageUrl.trim(),
                            isActive = true
                        )
                    )
                },
                enabled = canSave
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}
