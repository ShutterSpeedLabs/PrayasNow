package me.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import me.shutterspeedlabs.prayasnow.R
import me.shutterspeedlabs.prayasnow.data.Attempt
import me.shutterspeedlabs.prayasnow.data.AttemptQuestion
import me.shutterspeedlabs.prayasnow.data.AnswerOutcome
import me.shutterspeedlabs.prayasnow.data.DifficultyResult
import me.shutterspeedlabs.prayasnow.data.QuestionTiming
import me.shutterspeedlabs.prayasnow.data.SectionResult
import me.shutterspeedlabs.prayasnow.data.TestMode
import me.shutterspeedlabs.prayasnow.data.TestScore
import me.shutterspeedlabs.prayasnow.data.TopicResult
import me.shutterspeedlabs.prayasnow.data.difficultyBreakdown
import me.shutterspeedlabs.prayasnow.data.hasQuestionTiming
import me.shutterspeedlabs.prayasnow.data.percentDelta
import me.shutterspeedlabs.prayasnow.data.questionTimings
import me.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import me.shutterspeedlabs.prayasnow.ui.components.EmptyState
import me.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import me.shutterspeedlabs.prayasnow.ui.components.QuestionImage
import me.shutterspeedlabs.prayasnow.ui.components.QuestionLatex
import me.shutterspeedlabs.prayasnow.ui.components.QuestionReferenceLine
import me.shutterspeedlabs.prayasnow.ui.components.ScoreRing
import me.shutterspeedlabs.prayasnow.ui.formatDate
import me.shutterspeedlabs.prayasnow.ui.formatMarks
import me.shutterspeedlabs.prayasnow.ui.formatSeconds
import me.shutterspeedlabs.prayasnow.viewmodel.ResultUiState
import me.shutterspeedlabs.prayasnow.viewmodel.ResultViewModel

@Composable
fun ResultScreen(
    onBack: () -> Unit,
    onRetake: (testId: String, mode: TestMode) -> Unit,
    onHome: () -> Unit,
    viewModel: ResultViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        topBar = {
            AppTopBar(
                title = stringResource(R.string.result_title),
                onBack = onBack,
                actions = {
                    IconButton(onClick = onHome) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.loading -> LoadingBox(modifier = Modifier.padding(padding))
            state.attempt == null -> EmptyState(
                icon = Icons.Default.Info,
                title = stringResource(R.string.result_none),
                message = state.error ?: "",
                modifier = Modifier.padding(padding),
                actionLabel = stringResource(R.string.result_back_home),
                action = onHome
            )
            else -> ResultContent(
                state = state,
                padding = padding,
                onRetake = onRetake,
                onHome = onHome,
                onToggleBookmark = viewModel::toggleBookmark
            )
        }
    }
}

@Composable
private fun ResultContent(
    state: ResultUiState,
    padding: PaddingValues,
    onRetake: (testId: String, mode: TestMode) -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: (AttemptQuestion) -> Unit
) {
    val attempt = state.attempt ?: return
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
    ) {
        // Pinned above the scroll: inside the LazyColumn the TabRow scrolled away with
        // the header, so long solution lists left no visible tab bar or active tab.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            ResultHeader(attempt, state.testScore)
            TabRow(
                selectedTabIndex = tab,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text(stringResource(R.string.result_tab_summary)) }
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text(stringResource(R.string.result_tab_analysis)) }
                )
                Tab(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    text = { Text(stringResource(R.string.result_tab_solutions)) }
                )
            }
        }
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            when (tab) {
                0 -> summaryItems(attempt, onRetake, onHome)
                1 -> analysisItems(attempt, state.previousAttempt)
                else -> {
                    itemsIndexed(attempt.questions, key = { _, question -> question.id }) { index, question ->
                        SolutionCard(
                            index = index,
                            question = question,
                            attempt = attempt,
                            bookmarked = question.id in state.bookmarkedIds,
                            onToggleBookmark = { onToggleBookmark(question) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultHeader(attempt: Attempt, testScore: TestScore?) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text(
            text = attempt.testTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${attempt.examName} • ${formatDate(attempt.submittedAtMs)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ScoreRing(percent = attempt.percent)
            Column(modifier = Modifier.padding(start = 20.dp)) {
                Text(
                    text = stringResource(R.string.result_score_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(
                        R.string.result_score,
                        formatMarks(attempt.scoreHundredths),
                        formatMarks(attempt.maxScoreHundredths)
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (attempt.mode == TestMode.PRACTICE) {
                        stringResource(R.string.result_mode_practice)
                    } else {
                        stringResource(R.string.result_mode_exam)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.result_time, formatSeconds(attempt.timeSpentSeconds)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
                // Rank only appears when the Cloud Function has written an entry. A freshly
                // submitted attempt usually has none yet, and "not ranked" is a truthful
                // state rather than a failure to hide.
                testScore?.let { score ->
                    Text(
                        text = stringResource(
                            R.string.result_rank,
                            score.estimatedRank,
                            score.percentile.toInt(),
                            score.entrants
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        Row(
            modifier = Modifier.padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ResultStat(
                value = "${attempt.correctCount}",
                label = stringResource(R.string.result_correct),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            ResultStat(
                value = "${attempt.incorrectCount}",
                label = stringResource(R.string.result_incorrect),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            ResultStat(
                value = "${attempt.unattemptedCount}",
                label = stringResource(R.string.result_unattempted),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            ResultStat(
                value = "${attempt.accuracyPercent}%",
                label = stringResource(R.string.result_accuracy),
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ResultStat(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.summaryItems(
    attempt: Attempt,
    onRetake: (testId: String, mode: TestMode) -> Unit,
    onHome: () -> Unit
) {
    item {
        Text(
            text = stringResource(R.string.result_section_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
        )
    }
    if (attempt.sectionResults.isEmpty()) {
        item {
            Text(
                text = stringResource(R.string.result_no_sections),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        itemsIndexed(attempt.sectionResults, key = { _, section -> section.sectionId }) { _, section ->
            SectionAnalysisRow(section)
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
    item {
        Row(
            modifier = Modifier.padding(top = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { onRetake(attempt.testId, attempt.mode) },
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.result_retake))
            }
            OutlinedButton(onClick = onHome, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.result_back_home))
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.analysisItems(
    attempt: Attempt,
    previousAttempt: Attempt?
) {
    item {
        Text(
            text = stringResource(R.string.result_analysis_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)
        )
        Text(
            text = stringResource(R.string.result_analysis_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }

    // Time per question: the chart students screenshot, and the one thing Oliveboard and
    // PracticeMock both lead with. Skipped entirely for an attempt with no recorded time,
    // because an empty grid would read as "you spent no time" rather than "not measured".
    if (hasQuestionTiming(attempt)) {
        item { TimeChartSection(attempt) }
    }

    item {
        Text(
            text = stringResource(R.string.result_difficulty_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
        )
    }
    val difficulties = difficultyBreakdown(attempt)
    if (difficulties.isEmpty()) {
        item {
            Text(
                text = stringResource(R.string.result_no_topics),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        itemsIndexed(difficulties, key = { _, band -> band.difficulty }) { _, band ->
            DifficultyRow(band)
            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (previousAttempt != null) {
        item {
            Text(
                text = stringResource(R.string.result_vs_previous_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
            )
        }
        item { VsPreviousCard(attempt, previousAttempt) }
    }

    val ordered = attempt.topicResults.sortedWith(
        compareBy<TopicResult> { it.accuracyPercent }.thenBy { it.topic }
    )
    item {
        Text(
            text = stringResource(R.string.result_topic_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)
        )
    }
    if (ordered.isEmpty()) {
        item {
            Text(
                text = stringResource(R.string.result_no_topics),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        itemsIndexed(ordered, key = { _, topic -> topic.topic }) { _, topic ->
            TopicAnalysisRow(topic)
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

/**
 * One bar per question: height is time spent, colour is the outcome. The dashed line is the
 * run's average, so "which questions ate my clock" is visible without reading a table.
 */
@Composable
private fun TimeChartSection(attempt: Attempt) {
    val timings = questionTimings(attempt)
    val chartColor = MaterialTheme.colorScheme.primary
    val wrongColor = MaterialTheme.colorScheme.error
    val blankColor = MaterialTheme.colorScheme.outlineVariant
    val avgAverageColor = MaterialTheme.colorScheme.onSurfaceVariant

    val maxMs = timings.maxOf { it.timeSpentMs }.coerceAtLeast(1L)
    val averageMs = timings.filter { it.timeSpentMs > 0L }
        .map { it.timeSpentMs }.average().toLong().coerceAtLeast(0L)
    val averageFraction = (averageMs.toFloat() / maxMs).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    ) {
        Text(
            text = stringResource(R.string.result_time_chart_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = stringResource(R.string.result_time_chart_hint, formatSeconds((averageMs / 1000).toInt())),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 10.dp)
        )

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
        ) {
            val gap = 2.dp.toPx()
            val barWidth = ((size.width - gap * (timings.size - 1).coerceAtLeast(0)) / timings.size)
                .coerceAtLeast(1f)
            timings.forEachIndexed { index, timing ->
                val fraction = (timing.timeSpentMs.toFloat() / maxMs).coerceIn(0f, 1f)
                // A question with no recorded time still gets a stub, so the x-axis matches
                // the question numbers instead of collapsing.
                val barHeight = (size.height * fraction).coerceAtLeast(2.dp.toPx())
                val top = size.height - barHeight
                val left = index * (barWidth + gap)
                drawRect(
                    color = when (timing.outcome) {
                        AnswerOutcome.CORRECT -> chartColor
                        AnswerOutcome.INCORRECT -> wrongColor
                        AnswerOutcome.UNATTEMPTED -> blankColor
                    },
                    topLeft = androidx.compose.ui.geometry.Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(barWidth, barHeight)
                )
            }
            if (averageFraction > 0f) {
                val y = size.height * (1f - averageFraction)
                drawLine(
                    color = avgAverageColor,
                    start = androidx.compose.ui.geometry.Offset(0f, y),
                    end = androidx.compose.ui.geometry.Offset(size.width, y),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                        floatArrayOf(8f, 6f)
                    )
                )
            }
        }

        Row(modifier = Modifier.padding(top = 8.dp)) {
            ChartLegend(chartColor, stringResource(R.string.result_time_correct))
            ChartLegend(wrongColor, stringResource(R.string.result_time_incorrect))
            ChartLegend(blankColor, stringResource(R.string.result_time_blank))
        }
    }
}

@Composable
private fun ChartLegend(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(end = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

@Composable
private fun DifficultyRow(band: DifficultyResult) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = band.difficulty.uppercase(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.result_topic_accuracy, band.accuracyPercent),
                style = MaterialTheme.typography.labelMedium,
                color = if (band.accuracyPercent >= 60) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
        LinearProgressIndicator(
            progress = { band.accuracyPercent / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp)
                .height(5.dp),
            color = if (band.accuracyPercent >= 60) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Text(
            text = stringResource(
                R.string.result_topic_counts,
                band.correct,
                band.incorrect,
                band.unattempted
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun VsPreviousCard(attempt: Attempt, previous: Attempt) {
    val delta = percentDelta(attempt, previous)
    val improving = delta > 0
    val flat = delta == 0
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (flat) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            else if (improving) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (flat) Icons.Default.Remove
                else if (improving) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                contentDescription = null,
                tint = if (flat) MaterialTheme.colorScheme.onSurfaceVariant
                else if (improving) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onErrorContainer
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    text = stringResource(
                        if (flat) R.string.result_vs_previous_same
                        else if (improving) R.string.result_vs_previous_up
                        else R.string.result_vs_previous_down,
                        Math.abs(delta)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (flat) MaterialTheme.colorScheme.onSurface
                    else if (improving) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = stringResource(
                        R.string.result_vs_previous_meta,
                        previous.percent,
                        attempt.percent
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionAnalysisRow(section: SectionResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = section.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(
                        R.string.result_section_score,
                        formatMarks(section.scoreHundredths),
                        formatMarks(section.maxScoreHundredths)
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            LinearProgressIndicator(
                progress = { section.accuracyPercent / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            )
            Text(
                text = stringResource(
                    R.string.result_section_counts,
                    section.correct,
                    section.incorrect,
                    section.unattempted
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
            if (section.timeSpentMs > 0L) {
                Text(
                    text = stringResource(
                        R.string.result_section_time,
                        formatSeconds((section.timeSpentMs / 1000).toInt())
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TopicAnalysisRow(topic: TopicResult) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = topic.topic,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.result_topic_accuracy, topic.accuracyPercent),
                style = MaterialTheme.typography.labelMedium,
                color = if (topic.accuracyPercent >= 60) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }
        LinearProgressIndicator(
            progress = { topic.accuracyPercent / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 5.dp)
                .height(5.dp),
            color = if (topic.accuracyPercent >= 60) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            },
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
        Text(
            text = stringResource(
                R.string.result_topic_counts,
                topic.correct,
                topic.incorrect,
                topic.unattempted
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun SolutionCard(
    index: Int,
    question: AttemptQuestion,
    attempt: Attempt,
    bookmarked: Boolean,
    onToggleBookmark: () -> Unit
) {
    val response = attempt.responseFor(question.id)
    val selected = response?.selectedIndex ?: -1
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.result_question, index + 1, question.text),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(
                            if (bookmarked) R.string.result_bookmark_remove
                            else R.string.result_bookmark_add
                        ),
                        tint = if (bookmarked) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (question.formulaDisplay.isNotBlank() || question.latexFormula.isNotBlank()) {
                QuestionLatex(
                    latexFormula = question.latexFormula,
                    displayFormula = question.formulaDisplay,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
            // A question may carry a formula and an illustration together; render both.
            // QuestionImage early-returns on an empty URL.
            QuestionImage(
                imageUrl = question.imageUrl,
                modifier = Modifier.padding(top = 10.dp)
            )
            if (question.sectionName.isNotBlank()) {
                Text(
                    text = stringResource(R.string.player_chapter_label, question.sectionName),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            question.options.forEachIndexed { optionIndex, option ->
                val isCorrect = optionIndex == question.correctIndex
                val isSelected = optionIndex == selected
                val container = when {
                    isCorrect -> MaterialTheme.colorScheme.primaryContainer
                    isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                    else -> Color.Transparent
                }
                val contentColor = when {
                    isCorrect -> MaterialTheme.colorScheme.onPrimaryContainer
                    isSelected -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = container,
                    border = if (container == Color.Transparent) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    } else {
                        null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ('A' + optionIndex).toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = contentColor
                        )
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp)
                        )
                        when {
                            isCorrect -> Icon(
                                Icons.Default.Check,
                                contentDescription = stringResource(R.string.q_correct),
                                tint = contentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            isSelected -> Icon(
                                Icons.Default.Close,
                                contentDescription = stringResource(R.string.result_your_pick),
                                tint = contentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Text(
                text = if (selected >= 0) {
                    stringResource(
                        R.string.result_your_answer,
                        question.options.getOrElse(selected) { "" }
                    )
                } else {
                    stringResource(R.string.result_not_answered)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (selected == question.correctIndex) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(top = 10.dp)
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            Text(
                text = stringResource(R.string.result_explanation_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = question.explanation.ifBlank {
                    stringResource(R.string.result_no_explanation)
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
            QuestionReferenceLine(
                reference = question.reference,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}
