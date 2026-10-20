package com.example.prayasnow.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.prayasnow.ui.screens.DebugScreen
import com.example.prayasnow.ui.screens.QuizListScreen
import com.example.prayasnow.ui.screens.QuizResultScreen
import com.example.prayasnow.ui.screens.QuizTakingScreen

sealed class QuizScreens(val route: String) {
    object QuizList : QuizScreens("quiz_list")
    object QuizTaking : QuizScreens("quiz_taking/{quizId}") {
        fun createRoute(quizId: String) = "quiz_taking/$quizId"
    }
    object QuizResult : QuizScreens("quiz_result/{quizId}") {
        fun createRoute(quizId: String) = "quiz_result/$quizId"
    }
    object Debug : QuizScreens("debug")
}

@Composable
fun QuizNavGraph(
    navController: NavHostController,
    onBackPressed: () -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = QuizScreens.QuizList.route
    ) {
        // Quiz List Screen
        composable(QuizScreens.QuizList.route) {
            QuizListScreen(
                onQuizClick = { quizId ->
                    navController.navigate(QuizScreens.QuizTaking.createRoute(quizId))
                },
                onBackPressed = onBackPressed
            )
        }
        
        // Quiz Taking Screen
        composable(
            route = QuizScreens.QuizTaking.route,
            arguments = listOf(
                navArgument("quizId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val quizId = backStackEntry.arguments?.getString("quizId") ?: return@composable
            
            QuizTakingScreen(
                quizId = quizId,
                onQuizComplete = { navController.navigate(QuizScreens.QuizResult.createRoute(quizId)) }
            )
        }
        
        // Quiz Result Screen
        composable(
            route = QuizScreens.QuizResult.route,
            arguments = listOf(
                navArgument("quizId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val quizId = backStackEntry.arguments?.getString("quizId") ?: return@composable
            
            QuizResultScreen(
                quizId = quizId,
                onRetry = {
                    navController.popBackStack()
                    navController.navigate(QuizScreens.QuizTaking.createRoute(quizId))
                },
                onBackToQuizzes = {
                    navController.popBackStack(QuizScreens.QuizList.route, inclusive = false)
                }
            )
        }
        
        // Debug Screen
        composable(QuizScreens.Debug.route) {
            DebugScreen(
                onBack = onBackPressed
            )
        }
    }
}
