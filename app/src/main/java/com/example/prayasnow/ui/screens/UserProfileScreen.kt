package com.example.prayasnow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.safeDrawingPadding
import com.example.prayasnow.viewmodel.AuthViewModel
import com.example.prayasnow.viewmodel.ProfileViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.ui.draw.clip

@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = color,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProfileStatRow(
    left: Triple<String, String, androidx.compose.ui.graphics.vector.ImageVector>,
    right: Triple<String, String, androidx.compose.ui.graphics.vector.ImageVector>
) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StatCard(
            title = left.first,
            value = left.second,
            icon = left.third,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        StatCard(
            title = right.first,
            value = right.second,
            icon = right.third,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun UserProfileScreen(
    authViewModel: AuthViewModel,
    onNavigateToQuiz: () -> Unit,
    onNavigateToAdmin: () -> Unit = {}
) {
    val authState by authViewModel.authState.collectAsState()
    val profileViewModel: ProfileViewModel = hiltViewModel()
    val profileState by profileViewModel.uiState.collectAsState()

    var showNameEditor by rememberSaveable { mutableStateOf(false) }
    var nameDraft by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(authState.user?.uid) { profileViewModel.load() }

    if (showNameEditor) {
        AlertDialog(
            onDismissRequest = { showNameEditor = false },
            title = { Text("Edit name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    isError = nameDraft.isBlank()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = nameDraft.isNotBlank() && !authState.isLoading,
                    onClick = {
                        authViewModel.updateUserProfile(nameDraft.trim())
                        showNameEditor = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNameEditor = false }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .navigationBarsPadding()
                .safeDrawingPadding()
        ) {
            // User info section
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Enhanced Avatar with Image Support
                    Box(
                        modifier = Modifier.size(100.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Main Avatar
                        Box(
                            modifier = Modifier
                                .size(100.dp)
                                .border(
                                    width = 3.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    ),
                                    shape = CircleShape
                                )
                                .background(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                        )
                                    ),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            // Try to load user's profile photo from Firebase Auth
                            val photoUrl = authState.user?.photoUrl?.toString()
                            
                            if (!photoUrl.isNullOrEmpty()) {
                                AsyncImage(
                                    model = photoUrl,
                                    contentDescription = "Profile Picture",
                                    modifier = Modifier
                                        .size(94.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                // Fallback to initials with enhanced styling
                                Text(
                                    text = authState.user?.displayName?.take(2)?.uppercase() 
                                        ?: authState.user?.email?.take(2)?.uppercase() 
                                        ?: "U",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // User name with edit option
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = authState.user?.displayName ?: "User",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(
                            onClick = {
                                nameDraft = authState.user?.displayName.orEmpty()
                                authViewModel.clearMessages()
                                showNameEditor = true
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit name",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // User email
                    Text(
                        text = authState.user?.email ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    authState.error?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Stats section. Rendered as plain Rows: this screen already scrolls,
            // and a LazyVerticalGrid inside a scrolling Column fights over height.
            Text(
                text = "Your progress",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            ProfileStatRow(
                left = Triple("Quizzes attempted", profileState.stats.attemptedQuizzes.toString(), Icons.Default.Quiz),
                right = Triple("Completed", profileState.stats.completedQuizzes.toString(), Icons.Default.Assignment)
            )
            Spacer(modifier = Modifier.height(16.dp))
            ProfileStatRow(
                left = Triple("Available", profileState.stats.availableQuizzes.toString(), Icons.Default.LibraryBooks),
                right = Triple("Average score", "${profileState.stats.averagePercent}%", Icons.Default.TrendingUp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Take Quiz button
            Button(
                onClick = { onNavigateToQuiz() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    Icons.Default.Quiz,
                    contentDescription = "Quizzes",
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text("Take NCERT Quizzes")
            }

            Spacer(modifier = Modifier.weight(1f))

            // Admin entry point is offered only when the cached profile says this uid
            // owns an admins/{uid} document.
            if (authState.isAdmin) {
                Button(
                    onClick = onNavigateToAdmin,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text("Admin Panel")
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
