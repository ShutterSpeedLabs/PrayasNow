package com.example.prayasnow

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import com.example.prayasnow.ui.navigation.AppNavigation
import com.example.prayasnow.ui.theme.PrayasNowTheme
import com.example.prayasnow.viewmodel.AuthViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d("MainActivity", "onCreate started")
        
        try {
            enableEdgeToEdge()
            Log.d("MainActivity", "Edge to edge enabled")
            
            // Set up the UI
            setContent {
                PrayasNowTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AppNavigation()
                    }
                }
            }
            
            // Start background sync for unsynced progress
            lifecycleScope.launch {
                try {
                    // Any background initialization can go here
                    Log.d("MainActivity", "Background initialization started")
                } catch (e: Exception) {
                    Log.e("MainActivity", "Error during background initialization", e)
                }
            }
            
            Log.d("MainActivity", "Activity setup completed successfully")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error during activity creation", e)
            // Handle the error appropriately (e.g., show an error dialog)
            throw e
        }
    }
}