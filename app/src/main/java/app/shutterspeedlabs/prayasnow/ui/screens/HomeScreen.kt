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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.res.stringResource
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.TestMode
import app.shutterspeedlabs.prayasnow.data.TestType
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.ExamCard
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.ui.components.PullRefreshBox
import app.shutterspeedlabs.prayasnow.ui.components.SectionHeader
import app.shutterspeedlabs.prayasnow.ui.components.StatTile
import app.shutterspeedlabs.prayasnow.ui.components.TestCard
import app.shutterspeedlabs.prayasnow.ui.formatShortDate
import app.shutterspeedlabs.prayasnow.ui.label
import app.shutterspeedlabs.prayasnow.viewmodel.HomeUiState
import app.shutterspeedlabs.prayasnow.viewmodel.HomeViewModel

@Composable
fun HomeScreen(
    displayName: String?,
    onOpenProfile: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenExam: (String) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenTest: (String) -> Unit,
    onResume: (String, TestMode) -> Unit,
    onOpenAttempt: (String) -> Unit,
    onOpenMistakes: () -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.app_name),
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = stringResource(R.string.cd_search)
                        )
                    }
                    IconButton(onClick = onOpenProfile) {
                        Icon(Icons.Default.Person, contentDescription = stringResource(R.string.cd_profile))
                    }
                }
            )
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0)
    ) { padding ->
        if (state.loading) {
            LoadingBox(modifier = Modifier.padding(padding))
        } else {
            PullRefreshBox(
                onRefresh = { viewModel.refreshCatalogue() },
                modifier = Modifier.padding(padding)
            ) {
                HomeContent(
                    state = state,
                    displayName = displayName,
                    padding = PaddingValues(0.dp),
                    onOpenExams = onOpenExams,
                    onOpenExam = onOpenExam,
                    onOpenBookmarks = onOpenBookmarks,
                    onOpenTest = onOpenTest,
                    onResume = onResume,
                    onOpenAttempt = onOpenAttempt,
                    onOpenMistakes = onOpenMistakes,
                    onOpenSearch = onOpenSearch
                )
            }
        }
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    displayName: String?,
    padding: PaddingValues,
    onOpenExams: () -> Unit,
    onOpenExam: (String) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenTest: (String) -> Unit,
    onResume: (String, TestMode) -> Unit,
    onOpenAttempt: (String) -> Unit,
    onOpenMistakes: () -> Unit,
    onOpenSearch: () -> Unit
) {
    val name = displayName?.trim()?.substringBefore(' ').orEmpty()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item {
            Text(
                text = if (name.isBlank()) {
                    stringResource(R.string.home_greeting)
                } else {
                    stringResource(R.string.home_greeting_named, name)
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
            Text(
                text = stringResource(R.string.home_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 16.dp)
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    value = "${state.stats.streakDays}",
                    label = stringResource(R.string.home_stat_streak),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = "${state.stats.accuracyPercent}%",
                    label = stringResource(R.string.home_stat_accuracy),
                    modifier = Modifier.weight(1f)
                )
                StatTile(
                    value = "${state.stats.totalAttempts}",
                    label = stringResource(R.string.home_stat_tests),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        state.continueTest?.let { resume ->
            item {
                ContinueCard(
                    title = resume.testTitle,
                    answered = resume.answered,
                    total = resume.total,
                    onResume = { onResume(resume.testId, resume.mode) }
                )
            }
        }

        state.dailyTest?.let { daily ->
            item {
                DailyQuizCard(
                    title = daily.title,
                    subtitle = stringResource(
                        if (daily.timed) R.string.home_daily_meta
                        else R.string.home_daily_meta_untimed,
                        daily.questionCount,
                        daily.durationMinutes
                    ),
                    onClick = { onOpenTest(daily.id) }
                )
            }
        }

        item {
            SavedQuestionsCard(
                count = state.stats.bookmarked,
                onClick = onOpenBookmarks
            )
        }

        // Only once there is something to revise: a "0 mistakes" card is a nag.
        if (state.mistakeCount > 0) {
            item {
                MistakesCard(
                    count = state.mistakeCount,
                    onClick = onOpenMistakes
                )
            }
        }

        if (state.exams.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.home_exams_title),
                    actionLabel = stringResource(R.string.home_see_all),
                    onAction = onOpenExams
                )
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.exams, key = { it.id }) { exam ->
                        ExamCard(
                            exam = exam,
                            testCount = state.testCountByExam[exam.id] ?: 0,
                            onClick = { onOpenExam(exam.id) },
                            modifier = Modifier.width(250.dp)
                        )
                    }
                }
            }
        }

        if (state.recommended.isNotEmpty()) {
            item { SectionHeader(title = stringResource(R.string.home_recommended)) }
            items(state.recommended, key = { it.id }) { test ->
                TestCard(
                    test = test,
                    onClick = { onOpenTest(test.id) },
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }

        item {
            SectionHeader(
                title = stringResource(R.string.home_recent),
                actionLabel = null
            )
        }
        if (state.recentAttempts.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.home_no_recent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            items(state.recentAttempts, key = { it.attemptId }) { attempt ->
                RecentAttemptRow(
                    title = attempt.testTitle,
                    meta = "${formatShortDate(attempt.submittedAtMs)} • ${attempt.mode.label()}",
                    score = "${attempt.percent}%",
                    onClick = { onOpenAttempt(attempt.attemptId) }
                )
            }
        }
    }
}

@Composable
private fun ContinueCard(
    title: String,
    answered: Int,
    total: Int,
    onResume: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.home_continue_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (total > 0) answered.toFloat() / total else 0f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = MaterialTheme.colorScheme.tertiary,
                trackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.15f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.home_continue_meta, answered, total),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = onResume) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.home_resume))
                }
            }
        }
    }
}

@Composable
private fun DailyQuizCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            ) {
                Icon(
                    imageVector = Icons.Default.Quiz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_daily_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

/** Entry point to the mistake notebook, shown only once there is something to revise. */
@Composable
private fun MistakesCard(count: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.mistakes_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.home_mistakes_meta, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SavedQuestionsCard(count: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.BookmarkBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_saved_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.home_saved_meta, count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecentAttemptRow(
    title: String,
    meta: String,
    score: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.AssignmentTurnedIn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = score,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
