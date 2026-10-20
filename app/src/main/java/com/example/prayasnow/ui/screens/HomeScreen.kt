package com.example.prayasnow.ui.screens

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.prayasnow.data.FirebaseSubject
import com.example.prayasnow.data.QuizAttempt
import com.example.prayasnow.viewmodel.AuthViewModel
import com.example.prayasnow.viewmodel.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    authViewModel: AuthViewModel,
    onNavigateToLogin: () -> Unit,
    onNavigateToSubject: (String) -> Unit,
    onNavigateToProfile: () -> Unit,
    homeViewModel: HomeViewModel = hiltViewModel()
) {
    val authState by authViewModel.authState.collectAsState()
    val homeState by homeViewModel.uiState.collectAsState()
    val uid = authState.user?.uid

    LaunchedEffect(uid) { homeViewModel.load(uid) }

    Scaffold(
        modifier = Modifier.safeDrawingPadding(),
        topBar = {
            TopAppBar(
                title = { Text("PrayasNow") },
                actions = {
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Default.School, contentDescription = "Profile")
                    }
                    IconButton(onClick = onNavigateToLogin) {
                        Icon(Icons.Default.Logout, contentDescription = "Sign out")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                homeState.isLoading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator() }

                !homeState.error.isNullOrBlank() && homeState.subjects.isEmpty() -> FullError(
                    message = homeState.error.orEmpty(),
                    onRetry = { homeViewModel.load(uid) }
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    item { Greeting(name = authState.user?.displayName ?: authState.user?.email) }
                    item { StatsRow(statsOf(homeState.stats)) }

                    if (homeState.subjects.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Subjects")
                        }
                        items(homeState.subjects, key = { it.id }) { subject ->
                            SubjectRow(
                                subject = subject,
                                onClick = { onNavigateToSubject(subject.id) }
                            )
                        }
                    } else {
                        item {
                            EmptyNotice("No subjects have been published yet. An admin needs to add them from the Admin panel.")
                        }
                    }

                    item { SectionHeader(title = "Recent activity") }
                    if (homeState.recentActivity.isEmpty()) {
                        item {
                            EmptyNotice("You haven't finished a quiz yet. Pick a subject above to start.")
                        }
                    } else {
                        items(homeState.recentActivity, key = { it.attemptId }) { attempt ->
                            RecentActivityRow(attempt)
                        }
                    }
                }
            }
        }
    }
}

private data class StatsData(
    val completed: Int,
    val available: Int,
    val averagePercent: Int,
    val streakDays: Int
)

@Composable
private fun Greeting(name: String?) {
    Column {
        Text(
            text = if (name.isNullOrBlank()) "Welcome back" else "Welcome back, $name",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Practise NCERT quizzes one question at a time.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StatsRow(stats: StatsData) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StatCard(Icons.Default.History, "Completed", stats.completed.toString(), Modifier.weight(1f))
        StatCard(Icons.Default.Quiz, "Available", stats.available.toString(), Modifier.weight(1f))
        StatCard(Icons.Default.TrendingUp, "Average", "${stats.averagePercent}%", Modifier.weight(1f))
    }
}

@Composable
private fun StatCard(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SectionHeader(title: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubjectRow(subject: FirebaseSubject, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(subject.accentColor(), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(subject.iconVector(), contentDescription = null, tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(subject.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subject.description.ifBlank { "Quizzes" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RecentActivityRow(attempt: QuizAttempt) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(attempt.quizTitle.ifBlank { "Quiz" }, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "${attempt.score}/${attempt.maxScore} • ${attempt.percent}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun FullError(message: String, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Try again")
            }
        }
    }
}

@Composable
private fun EmptyNotice(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Text(message, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

private fun FirebaseSubject.accentColor(): Color =
    runCatching { Color(android.graphics.Color.parseColor(color)) }.getOrDefault(Color(0xFF4CAF50))

private fun FirebaseSubject.iconVector(): ImageVector = when (iconName.lowercase()) {
    "science", "experiment" -> Icons.Default.Science
    "quiz", "library", "book" -> Icons.Default.Quiz
    "test", "assessment" -> Icons.Default.Assessment
    else -> Icons.Default.School
}

private fun statsOf(stats: com.example.prayasnow.data.UserQuizStats) = StatsData(
    completed = stats.completedQuizzes,
    available = stats.availableQuizzes,
    averagePercent = stats.averagePercent,
    streakDays = stats.streakDays
)
