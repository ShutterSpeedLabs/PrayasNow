package app.shutterspeedlabs.prayasnow.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.shutterspeedlabs.prayasnow.data.TestMode
import app.shutterspeedlabs.prayasnow.ui.screens.LoginScreen
import app.shutterspeedlabs.prayasnow.viewmodel.AuthViewModel

object Route {
    const val LOGIN = "login"
    const val MAIN = "main"

    const val HOME = "home"
    const val EXAMS = "exams"
    const val HISTORY = "history"
    const val PROFILE = "profile"

    const val ARG_EXAM = "examId"
    const val ARG_TEST = "testId"
    const val ARG_MODE = "mode"
    const val ARG_ATTEMPT = "attemptId"
    const val ARG_RESTART = "restart"

    const val EXAM_DETAIL = "exam/{$ARG_EXAM}"
    const val TEST_DETAIL = "test/{$ARG_TEST}"
    const val PLAYER = "player/{$ARG_TEST}/{$ARG_MODE}?$ARG_RESTART={$ARG_RESTART}"
    const val RESULT = "result/{$ARG_ATTEMPT}"
    const val BOOKMARKS = "bookmarks"
    const val ADMIN = "admin"
    const val PRIVACY = "privacy"
    const val LEADERBOARD = "leaderboard/{$ARG_EXAM}"

    /** Wrong-answer notebook, derived from the student's own attempts. */
    const val MISTAKES = "mistakes"

    /** Spaced-repetition queue over saved questions and past mistakes. */
    const val REVIEW = "review"

    /** Notification and reminder preferences. */
    const val REMINDERS = "reminders"

    /** Offline full-text search over the question mirror. */
    const val SEARCH = "search"

    /** Syllabus coverage for one exam, derived from the attempt history. */
    const val SYLLABUS = "syllabus/{$ARG_EXAM}"

    fun syllabus(examId: String) = "syllabus/${Uri.encode(examId)}"

    const val ARG_TOPIC = "topic"
    const val PRACTICE_TOPIC = "practice_topic/{$ARG_TEST}/{$ARG_TOPIC}"

    fun practiceTopic(testId: String, topic: String) =
        "practice_topic/${Uri.encode(testId)}/${Uri.encode(topic)}"

    const val ARG_DIFFICULTY = "difficulty"
    const val PRACTICE_ADAPTIVE = "practice_adaptive/{$ARG_TEST}/{$ARG_DIFFICULTY}"

    fun practiceAdaptive(testId: String, difficulty: String) =
        "practice_adaptive/${Uri.encode(testId)}/${Uri.encode(difficulty)}"

    fun exam(examId: String) = "exam/${Uri.encode(examId)}"

    fun leaderboard(examId: String) = "leaderboard/${Uri.encode(examId)}"

    fun test(testId: String) = "test/${Uri.encode(testId)}"

    fun player(testId: String, mode: TestMode, restart: Boolean = false) =
        "player/${Uri.encode(testId)}/${mode.name.lowercase()}?$ARG_RESTART=$restart"

    fun result(attemptId: String) = "result/${Uri.encode(attemptId)}"
}

@Composable
fun AppNavigation(authViewModel: AuthViewModel, googleSignInLauncher: ActivityResultLauncher<Intent>) {
    val navController = rememberNavController()
    val authState by authViewModel.authState.collectAsState()

    // Firebase restores its session asynchronously; rendering the graph before that
    // resolves is what used to flash the login screen at every cold start.
    if (authState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val authUid = if (authState.isLoggedIn) authState.user?.uid else null
    var wasLoggedIn by remember(authUid) { mutableStateOf(authState.isLoggedIn) }

    // Keyed on the uid, not just the login flag: signing out and signing straight back
    // in as another user may never present an observable isLoggedIn=false frame, and
    // without this restart the nested screens keep the previous user's back stack and
    // the uids their view models captured at construction.
    key(authUid) {
        NavHost(
            navController = navController,
            startDestination = if (authState.isLoggedIn) Route.MAIN else Route.LOGIN
        ) {
            composable(Route.LOGIN) {
                LoginScreen(
                    authViewModel = authViewModel,
                    googleSignInLauncher = googleSignInLauncher,
                    onNavigateToHome = {
                        navController.navigate(Route.MAIN) {
                            popUpTo(Route.LOGIN) { inclusive = true }
                        }
                    }
                )
            }

            composable(Route.MAIN) {
                MainScreen(authViewModel = authViewModel)
            }
        }
    }

    // Sign-out and account deletion both clear the session; the whole nested graph is
    // dropped so the back stack cannot return to a signed-out user's screens.
    LaunchedEffect(authState.isLoggedIn) {
        if (authState.isLoggedIn) {
            wasLoggedIn = true
        } else if (wasLoggedIn) {
            wasLoggedIn = false
            navController.navigate(Route.LOGIN) {
                popUpTo(0) { inclusive = true }
            }
        }
    }
}
