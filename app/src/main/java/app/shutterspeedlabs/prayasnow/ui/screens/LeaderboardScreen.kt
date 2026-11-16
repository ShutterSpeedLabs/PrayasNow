package app.shutterspeedlabs.prayasnow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.data.LeaderboardEntry
import app.shutterspeedlabs.prayasnow.ui.components.AppTopBar
import app.shutterspeedlabs.prayasnow.ui.components.EmptyState
import app.shutterspeedlabs.prayasnow.ui.components.LoadingBox
import app.shutterspeedlabs.prayasnow.viewmodel.LeaderboardUiState
import app.shutterspeedlabs.prayasnow.viewmodel.LeaderboardViewModel

@Composable
fun LeaderboardScreen(
    onBack: () -> Unit,
    viewModel: LeaderboardViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            AppTopBar(
                title = state.examName.ifBlank { stringResource(R.string.leaderboard_title) },
                onBack = onBack
            )
        },
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0)
    ) { padding ->
        when {
            state.loading -> LoadingBox(modifier = Modifier.padding(padding))
            state.error != null -> EmptyState(
                icon = Icons.Default.Warning,
                title = stringResource(R.string.leaderboard_title),
                message = state.error.orEmpty(),
                modifier = Modifier.padding(padding)
            )
            else -> Column(modifier = Modifier.padding(padding)) {
                TabRow(selectedTabIndex = if (state.showWeekly) 1 else 0) {
                    Tab(
                        selected = !state.showWeekly,
                        onClick = { viewModel.selectWeekly(false) },
                        text = { Text(stringResource(R.string.leaderboard_tab_all_time)) }
                    )
                    Tab(
                        selected = state.showWeekly,
                        onClick = { viewModel.selectWeekly(true) },
                        text = { Text(stringResource(R.string.leaderboard_tab_weekly)) }
                    )
                }
                if (state.entries.isEmpty()) {
                    EmptyState(
                        icon = Icons.Default.EmojiEvents,
                        title = stringResource(R.string.leaderboard_title),
                        message = stringResource(R.string.leaderboard_empty)
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(
                            state.entries,
                            key = { _, entry -> entry.uid }
                        ) { index, entry ->
                            LeaderboardRow(
                                entry = entry,
                                rank = index + 1,
                                isMe = entry.uid == state.myUid
                            )
                        }
                        item {
                            Text(
                                text = stringResource(R.string.leaderboard_scoring_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRow(entry: LeaderboardEntry, rank: Int, isMe: Boolean) {
    val background = if (isMe) MaterialTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.surface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .background(background)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rank.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.alias + (if (isMe) " · ${stringResource(R.string.leaderboard_you)}" else ""),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isMe) FontWeight.SemiBold else FontWeight.Normal
            )
            Text(
                text = stringResource(
                    R.string.leaderboard_row_detail,
                    pluralStringResource(
                        R.plurals.leaderboard_row_attempts,
                        entry.attempts,
                        entry.attempts
                    ),
                    entry.accuracyPercent
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = stringResource(R.string.leaderboard_best_percent, entry.bestPercent),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
