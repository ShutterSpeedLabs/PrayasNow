package com.example.prayasnow.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.prayasnow.ui.screens.HomeScreen
import com.example.prayasnow.ui.screens.LoginScreen
import com.example.prayasnow.ui.screens.UserProfileScreen
import com.example.prayasnow.ui.screens.QuizScreen
import com.example.prayasnow.ui.screens.AdminScreen
import com.example.prayasnow.ui.screens.DebugScreen
import com.example.prayasnow.viewmodel.AuthViewModel
import com.example.prayasnow.viewmodel.QuizListViewModel
import com.example.prayasnow.viewmodel.HomeViewModel
import com.example.prayasnow.ui.screens.SubjectQuizListScreen
import com.example.prayasnow.ui.screens.QuizTakingScreen
import com.example.prayasnow.repository.QuizRepository
import com.example.prayasnow.repository.ProgressRepository

sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Home : Screen("home")
    object Profile : Screen("profile")
    object Quiz : Screen("quiz")
    object Admin : Screen("admin")
    object Debug : Screen("debug")
    object SubjectQuizList : Screen("subject_quiz_list/{subject}")
    object QuizTaking : Screen("quiz_taking/{subject}/{quizTitle}")
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.authState.collectAsState()
    
    NavHost(
        navController = navController,
        startDestination = if (authState.isLoggedIn) Screen.Home.route else Screen.Login.route
    ) {
        composable(Screen.Login.route) {
            LoginScreen(
                navController = navController,
                onNavigateToHome = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }
        
        composable(Screen.Home.route) {
            val homeViewModel: HomeViewModel = hiltViewModel()
            HomeScreen(
                authViewModel = authViewModel,
                homeViewModel = homeViewModel,
                onNavigateToLogin = {
                    authViewModel.signOut()
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateToQuiz = { subject ->
                    when (subject) {
                        "practice", "mock" -> navController.navigate(Screen.Quiz.route)
                        else -> navController.navigate("subject_quiz_list/$subject")
                    }
                },
                onNavigateToProfile = { navController.navigate(Screen.Profile.route) }
            )
        }
        
        composable(Screen.Profile.route) {
            UserProfileScreen(
                authViewModel = authViewModel,
                onNavigateToLogin = {
                    authViewModel.signOut()
                    navController.navigate(Screen.Login.route) {
                        popUpTo(0) { inclusive = true }
                    }
                },
                onNavigateToQuiz = { navController.navigate(Screen.Quiz.route) },
                onNavigateToAdmin = { navController.navigate(Screen.Admin.route) }
            )
        }
        
        composable(Screen.Quiz.route) {
            QuizScreen(
                authViewModel = authViewModel,
                onNavigateBack = { navController.navigateUp() },
                onNavigateToSubject = { subject ->
                    navController.navigate("subject_quiz_list/$subject")
                }
            )
        }
        
        composable(Screen.Admin.route) {
            AdminScreen(
                onNavigateBack = { navController.navigateUp() },
                onNavigateToDebug = { navController.navigate(Screen.Debug.route) }
            )
        }
        
        composable(Screen.Debug.route) {
            DebugScreen(
                onBack = { navController.navigateUp() }
            )
        }
        
        composable(
            route = Screen.SubjectQuizList.route,
            arguments = listOf(navArgument("subject") { type = NavType.StringType })
        ) { backStackEntry ->
            val subject = backStackEntry.arguments?.getString("subject") ?: ""
            SubjectQuizListScreen(
                subject = subject,
                authViewModel = authViewModel,
                onNavigateBack = { navController.navigateUp() },
                onNavigateToQuizTaking = { subject, quizTitle ->
                    navController.navigate("quiz_taking/$subject/$quizTitle")
                }
            )
        }
        
        composable(
            route = Screen.QuizTaking.route,
            arguments = listOf(
                navArgument("subject") { type = NavType.StringType },
                navArgument("quizTitle") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val subject = backStackEntry.arguments?.getString("subject") ?: ""
            val quizTitle = backStackEntry.arguments?.getString("quizTitle") ?: ""
            
            QuizTakingScreen(
                quizId = "$subject-$quizTitle",
                onQuizComplete = { navController.navigateUp() }
            )
        }
    }
}