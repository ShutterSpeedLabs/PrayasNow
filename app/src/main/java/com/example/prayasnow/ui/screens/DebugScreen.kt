package com.example.prayasnow.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.prayasnow.viewmodel.AuthViewModel
import com.example.prayasnow.viewmodel.SharedQuizViewModel
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugScreen(
    onBack: () -> Unit,
    sharedViewModel: SharedQuizViewModel = hiltViewModel(),
    authViewModel: AuthViewModel = hiltViewModel()
) {
    var debugMessage by remember { mutableStateOf("Ready to test...") }
    var isSyncing by remember { mutableStateOf(false) }
    val authState by authViewModel.authState.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Debug Tools") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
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
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Admin User Creation Section
            Text(
                "Admin Tools",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            
            var adminEmail by remember { mutableStateOf("admin@prayasnow.com") }
            var adminPassword by remember { mutableStateOf("admin123") }
            var adminName by remember { mutableStateOf("Admin User") }
            
            OutlinedTextField(
                value = adminEmail,
                onValueChange = { adminEmail = it },
                label = { Text("Admin Email") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = adminPassword,
                onValueChange = { adminPassword = it },
                label = { Text("Admin Password") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = adminName,
                onValueChange = { adminName = it },
                label = { Text("Admin Name") },
                modifier = Modifier.fillMaxWidth()
            )
            
            // Listen for auth state changes to show feedback
            LaunchedEffect(authState) {
                if (isSyncing) {
                    val user = authState.user
                    if (authState.error != null) {
                        debugMessage = "Error: ${authState.error}"
                        isSyncing = false
                    } else if (user != null && user.email == adminEmail) {
                        debugMessage = "Admin user created successfully!"
                        isSyncing = false
                    }
                }
            }

            Button(
                onClick = {
                    if (adminEmail.isNotBlank() && adminPassword.length >= 6 && adminName.isNotBlank()) {
                        isSyncing = true
                        debugMessage = "Creating admin user..."
                        authViewModel.createAdminUser(adminEmail, adminPassword, adminName)
                    } else {
                        debugMessage = "Please fill all fields (password must be at least 6 characters)"
                    }
                },
                enabled = !isSyncing,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Create Admin User")
            }
            
            Divider(modifier = Modifier.padding(vertical = 16.dp))
            
            // Sync Tools
            Text(
                "Synchronization Tools",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            
            Button(
                onClick = {
                    isSyncing = true
                    debugMessage = "Starting sync..."
                    sharedViewModel.syncUserProgressToFirebase()
                    isSyncing = false
                    debugMessage = "Sync completed. Check logs for details."
                },
                enabled = !isSyncing,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Sync Quiz Progress")
            }

            // Debug Output
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = debugMessage,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}
