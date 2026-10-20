package com.example.prayasnow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.prayasnow.viewmodel.QuizListViewModel
import kotlinx.coroutines.launch
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.tasks.await
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.Logout
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import com.example.prayasnow.viewmodel.SharedQuizViewModel

@Composable
fun StatCard(
    title: String,
    value: String,
    icon: ImageVector,
    color: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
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
fun UserProfileScreen(
    authViewModel: AuthViewModel,
    onNavigateToLogin: () -> Unit,
    onNavigateToQuiz: () -> Unit,
    onNavigateToAdmin: () -> Unit = {}
) {
    // Use proper ViewModels instead of repositories
    val quizListViewModel: QuizListViewModel = hiltViewModel()
    val sharedQuizViewModel: SharedQuizViewModel = hiltViewModel()
    val authState by authViewModel.authState.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var quizAttempts by remember { mutableStateOf(0) }
    var testAttempts by remember { mutableStateOf(0) }
    var bucketItems by remember { mutableStateOf(0) }
    var totalQuizzes by remember { mutableStateOf(0) }

    // Load user stats using Firebase Firestore directly (temporary fix)
    LaunchedEffect(authState.user?.uid) {
        try {
            authState.user?.uid?.let { userId ->
                coroutineScope.launch {
                    try {
                        // Get actual quiz statistics from Firestore directly
                        val firestore = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        val documents = firestore
                            .collection("users")
                            .document(userId)
                            .collection("quiz_progress")
                            .get()
                            .await()
                        
                        // Count completed quizzes
                        val completedCount = documents.count { document ->
                            document.getBoolean("completed") == true
                        }
                        
                        quizAttempts = completedCount
                        testAttempts = completedCount // Same as quiz attempts for now
                        totalQuizzes = 40 // Total available questions across all subjects
                        bucketItems = 0 // Keep as 0 for now
                        
                        println("📊 User stats loaded: Unique Attempts=$quizAttempts, Completed=$testAttempts, Total=$totalQuizzes")
                    } catch (e: Exception) {
                        println("❌ Error loading quiz statistics: ${e.message}")
                        // Fallback to default values
                        quizAttempts = 0
                        testAttempts = 0
                        totalQuizzes = 40
                        bucketItems = 0
                    }
                }
            }
        } catch (e: Exception) {
            println("Error loading user stats: ${e.message}")
        }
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
                        
                        // Camera/Edit Icon
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(32.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = CircleShape
                                )
                                .clickable {
                                    // TODO: Implement photo picker/camera functionality
                                    println("Avatar edit clicked - implement photo picker")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.CameraAlt,
                                contentDescription = "Change Avatar",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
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
                                // TODO: Implement name edit functionality
                                println("Edit name clicked")
                            },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit Name",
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
                    
                    // User ID (for debugging/support)
                    Text(
                        text = "ID: ${authState.user?.uid?.take(8) ?: "Unknown"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Stats section
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    StatCard(
                        title = "Quizzes Attempted",
                        value = quizAttempts.toString(),
                        icon = Icons.Default.Quiz,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                item {
                    StatCard(
                        title = "Quizzes Completed",
                        value = testAttempts.toString(),
                        icon = Icons.Default.Assignment,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                item {
                    StatCard(
                        title = "Items in Bucket",
                        value = bucketItems.toString(),
                        icon = Icons.Default.ShoppingCart,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                item {
                    StatCard(
                        title = "Total Quizzes",
                        value = totalQuizzes.toString(),
                        icon = Icons.Default.LibraryBooks,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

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

            // Admin button (for authenticated users)
            Button(
                onClick = onNavigateToAdmin,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Icon(
                    Icons.Default.AdminPanelSettings,
                    contentDescription = "Admin Panel",
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text("Admin Panel")
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Debug Button (only visible to admins for now)
            if (authState.user?.email == "admin@example.com") {
                Button(
                    onClick = {
                        onNavigateToAdmin() // We'll use the admin navigation for now to reach debug screen
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary
                    )
                ) {
                    Icon(
                        Icons.Default.BugReport,
                        contentDescription = "Debug",
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text("Debug Tools")
                }
                
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
