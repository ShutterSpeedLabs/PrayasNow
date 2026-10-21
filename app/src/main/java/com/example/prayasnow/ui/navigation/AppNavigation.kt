package com.example.prayasnow.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.prayasnow.ui.screens.AdminScreen
import com.example.prayasnow.ui.screens.HomeScreen
import com.example.prayasnow.ui.screens.LoginScreen
import com.example.prayasnow.ui.screens.QuizResultScreen
import com.example.prayasnow.ui.screens.QuizTakingScreen
import com.example.prayasnow.ui.screens.SubjectQuizListScreen
import com.example.prayasnow.ui.screens.UserProfileScreen
import com.example.prayasnow.viewmodel.AuthViewModel

object Route {
    const val LOGIN = "login"
    const val HOME = "home"
    const val PROFILE = "profile"
    const val ADMIN = "admin"

    const val ARG_SUBJECT = "subjectId"
    const val ARG_QUIZ = "quizId"

    const val SUBJECT_QUIZZES = "subjects/{$ARG_SUBJECT}/quizzes"
    const val QUIZ_TAKING = "quiz/{$ARG_QUIZ}/take"
    const val QUIZ_RESULT = "quiz/{$ARG_QUIZ}/result"

    fun subjectQuizzes(subjectId: String) = "subjects/$subjectId/quizzes"
    fun takeQuiz(quizId: String) = "quiz/$quizId/take"
    fun quizResult(quizId: String) = "quiz/$quizId/result"
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.authState.collectAsState()

    // FirebaseAuth restores its session asynchronously. Rendering the graph before that
    // resolves is what used to flash the login screen at every cold start.
    if (authState.isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val goHome: () -> Unit = {
        navController.navigate(Route.HOME) {
            popUpTo(Route.LOGIN) { inclusive = true }
        }
    }
    val goLogin: () -> Unit = {
        authViewModel.signOut()
        navController.navigate(Route.LOGIN) { popUpTo(0) { inclusive = true } }
    }

    NavHost(
        navController = navController,
        startDestination = if (authState.isLoggedIn) Route.HOME else Route.LOGIN
    ) {
        composable(Route.LOGIN) {
            LoginScreen(
                navController = navController,
                onNavigateToHome = goHome
            )
        }

        composable(Route.HOME) {
            HomeScreen(
                authViewModel = authViewModel,
                onNavigateToLogin = goLogin,
                onNavigateToSubject = { subjectId ->
                    navController.navigate(Route.subjectQuizzes(subjectId))
                },
                onNavigateToProfile = { navController.navigate(Route.PROFILE) }
            )
        }

        composable(Route.PROFILE) {
            UserProfileScreen(
                authViewModel = authViewModel,
                onNavigateToLogin = goLogin,
                onNavigateToQuiz = { navController.popBackStack(Route.HOME, inclusive = false) },
                onNavigateToAdmin = { navController.navigate(Route.ADMIN) }
            )
        }

        // The screen still re-checks admin rights; the profile button is only the
        // convenience entry point, not the gate.
        composable(Route.ADMIN) {
            AdminScreen(onNavigateBack = { navController.navigateUp() })
        }

        composable(
            route = Route.SUBJECT_QUIZZES,
            arguments = listOf(navArgument(Route.ARG_SUBJECT) { type = NavType.StringType })
        ) { entry ->
            SubjectQuizListScreen(
                subjectId = entry.arguments?.getString(Route.ARG_SUBJECT).orEmpty(),
                authViewModel = authViewModel,
                onNavigateBack = { navController.navigateUp() },
                onNavigateToQuiz = { quizId -> navController.navigate(Route.takeQuiz(quizId)) }
            )
        }

        composable(
            route = Route.QUIZ_TAKING,
            arguments = listOf(navArgument(Route.ARG_QUIZ) { type = NavType.StringType })
        ) { entry ->
            val quizId = entry.arguments?.getString(Route.ARG_QUIZ).orEmpty()
            QuizTakingScreen(
                quizId = quizId,
                onBack = { navController.navigateUp() },
                onCompleted = {
                    navController.navigate(Route.quizResult(quizId)) {
                        // A finished quiz is not something to return to.
                        popUpTo(Route.QUIZ_TAKING) { inclusive = true }
                    }
                }
            )
        }

        composable(
            route = Route.QUIZ_RESULT,
            arguments = listOf(navArgument(Route.ARG_QUIZ) { type = NavType.StringType })
        ) { entry ->
            val quizId = entry.arguments?.getString(Route.ARG_QUIZ).orEmpty()
            QuizResultScreen(
                quizId = quizId,
                onRetry = {
                    navController.navigate(Route.takeQuiz(quizId)) {
                        // Replace the old result instead of stacking a second one.
                        popUpTo(Route.QUIZ_RESULT) { inclusive = true }
                    }
                },
                onBackHome = {
                    navController.popBackStack(Route.HOME, inclusive = false)
                }
            )
        }
    }

    LaunchedEffect(authState.isLoggedIn) {
        if (!authState.isLoggedIn) navController.navigate(Route.LOGIN) { popUpTo(0) { inclusive = true } }
    }
}
