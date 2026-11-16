package app.shutterspeedlabs.prayasnow.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.shutterspeedlabs.prayasnow.R
import app.shutterspeedlabs.prayasnow.ui.screens.AdminScreen
import app.shutterspeedlabs.prayasnow.ui.screens.BookmarksScreen
import app.shutterspeedlabs.prayasnow.ui.screens.ExamDetailScreen
import app.shutterspeedlabs.prayasnow.ui.screens.ExamsScreen
import app.shutterspeedlabs.prayasnow.ui.screens.HistoryScreen
import app.shutterspeedlabs.prayasnow.ui.screens.HomeScreen
import app.shutterspeedlabs.prayasnow.ui.screens.LeaderboardScreen
import app.shutterspeedlabs.prayasnow.ui.screens.MistakesScreen
import app.shutterspeedlabs.prayasnow.ui.screens.PlayerScreen
import app.shutterspeedlabs.prayasnow.ui.screens.PrivacyPolicyScreen
import app.shutterspeedlabs.prayasnow.ui.screens.RemindersScreen
import app.shutterspeedlabs.prayasnow.ui.screens.ReviewScreen
import app.shutterspeedlabs.prayasnow.ui.screens.SearchScreen
import app.shutterspeedlabs.prayasnow.ui.screens.SyllabusScreen
import app.shutterspeedlabs.prayasnow.ui.screens.ProfileScreen
import app.shutterspeedlabs.prayasnow.ui.screens.ResultScreen
import app.shutterspeedlabs.prayasnow.ui.screens.TestDetailScreen
import app.shutterspeedlabs.prayasnow.viewmodel.AuthViewModel

private data class BottomTab(
    val route: String,
    val label: Int,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomTab(Route.HOME, R.string.nav_home, Icons.Default.Home),
    BottomTab(Route.EXAMS, R.string.nav_exams, Icons.Default.School),
    BottomTab(Route.HISTORY, R.string.nav_history, Icons.Default.History),
    BottomTab(Route.PROFILE, R.string.nav_profile, Icons.Default.Person)
)

@Composable
fun MainScreen(authViewModel: AuthViewModel) {
    val navController = rememberNavController()
    val authState by authViewModel.authState.collectAsState()
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route
    val showBottomBar = currentRoute in bottomTabs.map(BottomTab::route)

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { navController.navigateTab(tab.route) },
                            icon = {
                                Icon(tab.icon, contentDescription = null)
                            },
                            label = { Text(stringResource(tab.label)) }
                        )
                    }
                }
            }
        },
        contentWindowInsets = WindowInsets(0)
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Route.HOME,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding())
        ) {
            composable(Route.HOME) {
                HomeScreen(
                    displayName = authState.user?.displayName ?: authState.user?.username,
                    onOpenProfile = { navController.navigateTab(Route.PROFILE) },
                    onOpenExams = { navController.navigateTab(Route.EXAMS) },
                    onOpenExam = { navController.navigate(Route.exam(it)) { launchSingleTop = true } },
                    onOpenBookmarks = { navController.navigate(Route.BOOKMARKS) { launchSingleTop = true } },
                    onOpenTest = { navController.navigate(Route.test(it)) { launchSingleTop = true } },
                    onResume = { testId, mode ->
                        navController.navigate(Route.player(testId, mode)) { launchSingleTop = true }
                    },
                    onOpenAttempt = { navController.navigate(Route.result(it)) { launchSingleTop = true } },
                    onOpenMistakes = { navController.navigate(Route.MISTAKES) { launchSingleTop = true } },
                    onOpenSearch = { navController.navigate(Route.SEARCH) { launchSingleTop = true } }
                )
            }

            composable(Route.EXAMS) {
                ExamsScreen(
                    onOpenExam = { navController.navigate(Route.exam(it)) { launchSingleTop = true } }
                )
            }

            composable(Route.HISTORY) {
                HistoryScreen(
                    onOpenAttempt = { navController.navigate(Route.result(it)) { launchSingleTop = true } },
                    onExplore = { navController.navigateTab(Route.EXAMS) }
                )
            }

            composable(Route.PROFILE) {
                ProfileScreen(
                    authViewModel = authViewModel,
                    onOpenBookmarks = { navController.navigate(Route.BOOKMARKS) { launchSingleTop = true } },
                    onOpenMistakes = { navController.navigate(Route.MISTAKES) { launchSingleTop = true } },
                    onOpenAdmin = { navController.navigate(Route.ADMIN) { launchSingleTop = true } },
                    onOpenReminders = { navController.navigate(Route.REMINDERS) { launchSingleTop = true } },
                    onOpenPrivacy = { navController.navigate(Route.PRIVACY) { launchSingleTop = true } }
                )
            }

            composable(
                route = Route.EXAM_DETAIL,
                arguments = listOf(navArgument(Route.ARG_EXAM) { type = NavType.StringType })
            ) {
                ExamDetailScreen(
                    onBack = { navController.navigateUp() },
                    onOpenTest = { navController.navigate(Route.test(it)) { launchSingleTop = true } },
                    onOpenLeaderboard = {
                        navController.navigate(Route.leaderboard(it)) { launchSingleTop = true }
                    },
                    onOpenSyllabus = {
                        navController.navigate(Route.syllabus(it)) { launchSingleTop = true }
                    }
                )
            }

            composable(
                route = Route.LEADERBOARD,
                arguments = listOf(navArgument(Route.ARG_EXAM) { type = NavType.StringType })
            ) {
                LeaderboardScreen(onBack = { navController.navigateUp() })
            }

            composable(
                route = Route.TEST_DETAIL,
                arguments = listOf(navArgument(Route.ARG_TEST) { type = NavType.StringType })
            ) {
                TestDetailScreen(
                    onBack = { navController.navigateUp() },
                    onOpenResult = { navController.navigate(Route.result(it)) { launchSingleTop = true } },
                    onStart = { testId, mode, restart ->
                        navController.navigate(Route.player(testId, mode, restart)) { launchSingleTop = true }
                    }
                )
            }

            composable(
                route = Route.PLAYER,
                arguments = listOf(
                    navArgument(Route.ARG_TEST) { type = NavType.StringType },
                    navArgument(Route.ARG_MODE) { type = NavType.StringType },
                    navArgument(Route.ARG_RESTART) {
                        type = NavType.StringType
                        defaultValue = "false"
                    }
                )
            ) {
                PlayerScreen(
                    onExit = { navController.navigateUp() },
                    onFinished = { attemptId ->
                        navController.navigate(Route.result(attemptId)) {
                            // A submitted test is not something to return to.
                            popUpTo(Route.PLAYER) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(
                route = Route.RESULT,
                arguments = listOf(navArgument(Route.ARG_ATTEMPT) { type = NavType.StringType })
            ) {
                ResultScreen(
                    onBack = { navController.navigateUp() },
                    onRetake = { testId, mode ->
                        navController.navigate(Route.player(testId, mode, restart = true)) {
                            // Retaking replaces this result; keeping it on the stack
                            // would show the stale score again on BACK.
                            popUpTo(Route.RESULT) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    onHome = { navController.navigateTab(Route.HOME) }
                )
            }

            composable(Route.BOOKMARKS) {
                BookmarksScreen(
                    onBack = { navController.navigateUp() },
                    onExplore = { navController.navigateTab(Route.EXAMS) }
                )
            }

            composable(Route.MISTAKES) {
                MistakesScreen(
                    onBack = { navController.navigateUp() },
                    onOpenAttempt = { navController.navigate(Route.result(it)) { launchSingleTop = true } },
                    onPractiseTopic = { testId, topic ->
                        navController.navigate(Route.practiceTopic(testId, topic)) { launchSingleTop = true }
                    },
                    onPracticeAdaptive = { testId, difficulty ->
                        navController.navigate(Route.practiceAdaptive(testId, difficulty)) { launchSingleTop = true }
                    },
                    onOpenReview = { navController.navigate(Route.REVIEW) { launchSingleTop = true } }
                )
            }

            composable(
                route = Route.PRACTICE_TOPIC,
                arguments = listOf(
                    navArgument(Route.ARG_TEST) { type = NavType.StringType },
                    navArgument(Route.ARG_TOPIC) { type = NavType.StringType }
                )
            ) {
                // A topic drill is a normal practice run over a filtered question set, so it
                // reuses the player and the normal result screen.
                PlayerScreen(
                    onExit = { navController.navigateUp() },
                    onFinished = { attemptId ->
                        navController.navigate(Route.result(attemptId)) {
                            popUpTo(Route.PRACTICE_TOPIC) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(
                route = Route.PRACTICE_ADAPTIVE,
                arguments = listOf(
                    navArgument(Route.ARG_TEST) { type = NavType.StringType },
                    navArgument(Route.ARG_DIFFICULTY) { type = NavType.StringType }
                )
            ) {
                // Same as a topic drill but filtered by difficulty: the target band comes from
                // the student's own measured accuracy, so a mastered level is not repeated.
                PlayerScreen(
                    onExit = { navController.navigateUp() },
                    onFinished = { attemptId ->
                        navController.navigate(Route.result(attemptId)) {
                            popUpTo(Route.PRACTICE_ADAPTIVE) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Route.REVIEW) {
                ReviewScreen(onBack = { navController.navigateUp() })
            }

            composable(Route.REMINDERS) {
                RemindersScreen(onBack = { navController.navigateUp() })
            }

            composable(Route.SEARCH) {
                SearchScreen(
                    onBack = { navController.navigateUp() },
                    onOpenTest = { navController.navigate(Route.test(it)) { launchSingleTop = true } }
                )
            }

            composable(
                route = Route.SYLLABUS,
                arguments = listOf(navArgument(Route.ARG_EXAM) { type = NavType.StringType })
            ) {
                SyllabusScreen(
                    onBack = { navController.navigateUp() },
                    onOpenTest = { navController.navigate(Route.test(it)) { launchSingleTop = true } }
                )
            }

            composable(Route.ADMIN) {
                AdminScreen(onBack = { navController.navigateUp() })
            }

            composable(Route.PRIVACY) {
                PrivacyPolicyScreen(onBack = { navController.navigateUp() })
            }
        }
    }
}

private fun NavHostController.navigateTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
