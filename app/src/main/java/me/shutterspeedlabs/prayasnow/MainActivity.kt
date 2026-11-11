package me.shutterspeedlabs.prayasnow

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import me.shutterspeedlabs.prayasnow.repository.LanguageRepository
import me.shutterspeedlabs.prayasnow.ui.LocalAppLanguage
import me.shutterspeedlabs.prayasnow.ui.navigation.AppNavigation
import me.shutterspeedlabs.prayasnow.ui.theme.PrayasNowTheme
import me.shutterspeedlabs.prayasnow.viewmodel.AuthViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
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

            // Hilt requires a real Activity context; obtain the ViewModel and
            // ActivityResultLauncher BEFORE overriding any CompositionLocals.
            val authViewModel: AuthViewModel = hiltViewModel()
            val googleSignInLauncher = rememberLauncherForActivityResult(
                contract = StartActivityForResult()
            ) { result ->
                result.data?.let { data ->
                    try {
                        val task = GoogleSignIn.getSignedInAccountFromIntent(data)
                        val account = task.getResult(ApiException::class.java)
                        account?.idToken?.let { token ->
                            authViewModel.signInWithGoogle(token)
                        }
                    } catch (e: ApiException) {
                        // Google sign-in failed; error surfaced via authState.error in LoginScreen
                    }
                }
            }

            // Only override LocalConfiguration (layout direction), not LocalContext.
            // Overriding LocalContext with a ConfigurationContext breaks HiltViewModel
            // because it expects a real Activity context.
            val localizedConfiguration = remember(language) {
                Configuration(resources.configuration).also {
                    it.setLocale(Locale(language.tag))
                }
            }
            CompositionLocalProvider(
                LocalConfiguration provides localizedConfiguration,
                LocalAppLanguage provides language
            ) {
                PrayasNowTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        AppNavigation(
                            authViewModel = authViewModel,
                            googleSignInLauncher = googleSignInLauncher,
                        )
                    }
                }
            }
        }
    }
}
