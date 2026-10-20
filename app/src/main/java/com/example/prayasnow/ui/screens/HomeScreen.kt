package com.example.prayasnow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.prayasnow.viewmodel.AuthViewModel
import com.example.prayasnow.viewmodel.HomeViewModel
import androidx.compose.runtime.collectAsState
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.prayasnow.repository.QuizRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// Data classes for dashboard
data class SubjectCard(
    val id: String,
    val name: String,
    val icon: ImageVector,
    val color: Color,
    val totalQuizzes: Int,
    val completedQuizzes: Int,
    val description: String
)

data class RecentActivity(
    val title: String,
    val subtitle: String,
    val score: String,
    val timestamp: String,
    val icon: ImageVector
)

@Composable
fun HomeScreen(
    authViewModel: AuthViewModel,
    homeViewModel: HomeViewModel,
    onNavigateToLogin: () -> Unit,
    onNavigateToQuiz: (String) -> Unit = {},
    onNavigateToProfile: () -> Unit
) {
    val authState by authViewModel.authState.collectAsState()
    val homeState by homeViewModel.uiState.collectAsState()

    LaunchedEffect(authState.user?.uid) {
        if (authState.user?.uid != null) {
            homeViewModel.loadDashboardStats(authState.user!!.uid)
        } else if (!authState.isLoading) {
            onNavigateToLogin()
        }
    }

    if (homeState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (homeState.error != null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = "Error: ${homeState.error}")
        }
        return
    }

    val stats = homeState.dashboardStats ?: return
    
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Section
        item {
            HeaderSection(
                userName = authState.user?.displayName ?: "Student",
                userEmail = authState.user?.email ?: "",
                onNavigateToProfile = onNavigateToProfile,
                onLogout = onNavigateToLogin
            )
        }
        
        // Stats Cards Section
        item {
            StatsCardsSection(
                totalQuizzes = stats.totalQuizzes,
                completedQuizzes = stats.completedQuizzes,
                currentStreak = stats.currentStreak,
                totalScore = stats.totalScore
            )
        }
        
        // Quick Actions Section
        item {
            QuickActionsSection(onNavigateToQuiz = onNavigateToQuiz)
        }
        
        // Subjects Section
        item {
            SubjectsSection(onNavigateToQuiz = onNavigateToQuiz)
        }
        
        // Recent Activity Section
        item {
            RecentActivitySection()
        }
        
        // Bottom spacing
        item {
            Spacer(modifier = Modifier.height(100.dp))
        }
    }
}

@Composable
fun HeaderSection(
    userName: String,
    userEmail: String,
    onNavigateToProfile: () -> Unit,
    onLogout: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var menuExpanded by remember { mutableStateOf(false) }

            // Profile Avatar with Dropdown
            Box {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.secondary
                                )
                            )
                        )
                        .clickable { menuExpanded = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = "Profile",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Profile") },
                        onClick = {
                            onNavigateToProfile()
                            menuExpanded = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Logout") },
                        onClick = {
                            onLogout()
                            menuExpanded = false
                        }
                    )
                }
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            // User Info
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Welcome back!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                )
                Text(
                    text = userName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (userEmail.isNotEmpty()) {
                    Text(
                        text = userEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            
            // Notification Icon
            IconButton(
                onClick = { /* Handle notifications */ }
            ) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = "Notifications",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun StatsCardsSection(
    totalQuizzes: Int,
    completedQuizzes: Int,
    currentStreak: Int,
    totalScore: Int
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Your Progress",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            val statsData = listOf(
                Triple("Completed", "$completedQuizzes/$totalQuizzes", Icons.Default.CheckCircle),
                Triple("Streak", "$currentStreak days", Icons.Default.Whatshot),
                Triple("Total Score", totalScore.toString(), Icons.Default.Star),
                Triple("Accuracy", "${if (totalQuizzes > 0) (completedQuizzes * 100 / totalQuizzes) else 0}%", Icons.Default.TrendingUp)
            )
            
            items(statsData) { (title, value, icon) ->
                StatsCard(
                    title = title,
                    value = value,
                    icon = icon
                )
            }
        }
    }
}

@Composable
fun StatsCard(
    title: String,
    value: String,
    icon: ImageVector
) {
    Card(
        modifier = Modifier
            .width(120.dp)
            .height(100.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun QuickActionsSection(
    onNavigateToQuiz: (String) -> Unit
) {
    Column(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Quick Actions",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickActionCard(
                title = "Practice Test",
                subtitle = "Mixed questions",
                icon = Icons.Default.Quiz,
                color = Color(0xFF4CAF50),
                modifier = Modifier.weight(1f)
            ) {
                onNavigateToQuiz("practice")
            }
            
            QuickActionCard(
                title = "Mock Test",
                subtitle = "Full length test",
                icon = Icons.Default.Assignment,
                color = Color(0xFF2196F3),
                modifier = Modifier.weight(1f)
            ) {
                onNavigateToQuiz("mock")
            }
        }
    }
}

@Composable
fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .height(80.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.1f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = title,
                tint = color,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SubjectsSection(
    onNavigateToQuiz: (String) -> Unit
) {
    val subjects = listOf(
        SubjectCard(
            id = "science",
            name = "Science",
            icon = Icons.Default.Science,
            color = Color(0xFF4CAF50),
            totalQuizzes = 20,
            completedQuizzes = 8,
            description = "Physics, Chemistry, Biology"
        ),
        SubjectCard(
            id = "history",
            name = "History",
            icon = Icons.Default.HistoryEdu,
            color = Color(0xFF9C27B0),
            totalQuizzes = 10,
            completedQuizzes = 3,
            description = "World History, Ancient Civilizations"
        ),
        SubjectCard(
            id = "geography",
            name = "Geography",
            icon = Icons.Default.Public,
            color = Color(0xFF2196F3),
            totalQuizzes = 15,
            completedQuizzes = 5,
            description = "World Geography, Capitals"
        ),
        SubjectCard(
            id = "mathematics",
            name = "Mathematics",
            icon = Icons.Default.Calculate,
            color = Color(0xFFFF9800),
            totalQuizzes = 25,
            completedQuizzes = 12,
            description = "Algebra, Geometry, Statistics"
        )
    )
    
    Column(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Subjects",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.height(300.dp)
        ) {
            items(subjects) { subject ->
                SubjectCardItem(
                    subject = subject,
                    onClick = { onNavigateToQuiz(subject.id) }
                )
            }
        }
    }
}

@Composable
fun SubjectCardItem(
    subject: SubjectCard,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = subject.color.copy(alpha = 0.1f)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                subject.icon,
                contentDescription = subject.name,
                tint = subject.color,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subject.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subject.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { if (subject.totalQuizzes > 0) subject.completedQuizzes.toFloat() / subject.totalQuizzes else 0f },
                modifier = Modifier.fillMaxWidth(),
                color = subject.color
            )
            Text(
                text = "${subject.completedQuizzes}/${subject.totalQuizzes}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun RecentActivitySection() {
    val recentActivities = listOf(
        RecentActivity(
            title = "Science Quiz Completed",
            subtitle = "Basic Physics",
            score = "8/10",
            timestamp = "2 hours ago",
            icon = Icons.Default.CheckCircle
        ),
        RecentActivity(
            title = "History Test Started",
            subtitle = "World War II",
            score = "In Progress",
            timestamp = "1 day ago",
            icon = Icons.Default.PlayArrow
        ),
        RecentActivity(
            title = "Mathematics Quiz",
            subtitle = "Basic Algebra",
            score = "9/10",
            timestamp = "2 days ago",
            icon = Icons.Default.CheckCircle
        )
    )
    
    Column(
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Recent Activity",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column {
                recentActivities.forEachIndexed { index, activity ->
                    RecentActivityItem(
                        activity = activity,
                        showDivider = index < recentActivities.size - 1
                    )
                }
            }
        }
    }
}

@Composable
fun RecentActivityItem(
    activity: RecentActivity,
    showDivider: Boolean
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                activity.icon,
                contentDescription = activity.title,
                tint = if (activity.score.contains("Progress")) 
                    MaterialTheme.colorScheme.primary 
                else 
                    Color(0xFF4CAF50),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = activity.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = activity.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = activity.timestamp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
            Text(
                text = activity.score,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (activity.score.contains("Progress")) 
                    MaterialTheme.colorScheme.primary 
                else 
                    Color(0xFF4CAF50)
            )
        }
        
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        }
    }
} 