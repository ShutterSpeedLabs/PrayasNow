package com.example.prayasnow

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.example.prayasnow.repository.LanguageRepository
import com.example.prayasnow.ui.LocalAppLanguage
import com.example.prayasnow.ui.navigation.AppNavigation
import com.example.prayasnow.ui.theme.PrayasNowTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var languageRepository: LanguageRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val language by languageRepository.language.collectAsState()
            // A configuration context swaps the resource bucket (values-hi) without an
            // activity restart, so the language switch is instant and keeps the back stack.
            val localizedContext = remember(language) {
                val config = Configuration(resources.configuration)
                config.setLocale(Locale(language.tag))
                createConfigurationContext(config)
            }
            val localizedConfiguration = remember(language) {
                Configuration(localizedContext.resources.configuration)
            }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalAppLanguage provides language
            ) {
                PrayasNowTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AppNavigation()
                    }
                }
            }
        }
    }
}