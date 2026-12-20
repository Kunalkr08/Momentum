package com.momentum.app

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.momentum.app.feature.alarms.AlarmEditorScreen
import com.momentum.app.feature.alarms.AlarmsScreen
import com.momentum.app.feature.calendar.CalendarScreen
import com.momentum.app.feature.activity.ActivityDashboardScreen
import com.momentum.app.feature.account.AccountScreen
import com.momentum.app.feature.dashboard.TodayScreen
import com.momentum.app.feature.goals.GoalEditorScreen
import com.momentum.app.feature.goals.GoalsScreen
import com.momentum.app.feature.habitdetails.HabitDetailsScreen
import com.momentum.app.feature.habits.HabitEditorScreen
import com.momentum.app.feature.habits.HabitsScreen
import com.momentum.app.feature.insights.ProgressScreen
import com.momentum.app.feature.journal.JournalScreen
import com.momentum.app.feature.news.ArticleScreen
import com.momentum.app.feature.news.ArticleViewModel
import com.momentum.app.feature.news.MatchScreen
import com.momentum.app.feature.news.MatchViewModel
import com.momentum.app.feature.news.NewsScreen
import com.momentum.app.feature.onboarding.OnboardingScreen
import com.momentum.app.feature.profile.ProfileScreen
import com.momentum.app.feature.profile.PreferencesViewModel
import com.momentum.app.feature.review.WeeklyReviewScreen
import com.momentum.app.feature.finance.FinanceAnalyticsScreen
import com.momentum.app.feature.finance.FinanceBudgetEditorScreen
import com.momentum.app.feature.finance.FinanceBudgetsScreen
import com.momentum.app.feature.finance.FinanceCategoriesScreen
import com.momentum.app.feature.finance.FinanceCategoryEditorScreen
import com.momentum.app.feature.finance.FinanceTransactionEditorScreen
import com.momentum.app.feature.finance.MoneyScreen
import com.momentum.app.feature.finance.PaymentDetailScreen
import com.momentum.app.feature.finance.StatementImportScreen
import com.momentum.app.feature.vault.VaultDetailScreen
import com.momentum.app.feature.vault.VaultEditorScreen
import com.momentum.app.feature.vault.VaultScreen
import com.momentum.app.feature.vault.VaultSyncSetupScreen

private object MomentumRoutes {
    const val Onboarding = "onboarding"
    const val Today = "today"
    const val Habits = "habits"
    const val Progress = "progress"
    const val Goals = "goals"
    const val ProfileGoals = "profile/goals"
    const val NewGoal = "goal/new"
    const val Profile = "profile"
    const val Account = "account"
    const val Calendar = "calendar"
    const val WeeklyReview = "weekly-review"
    const val Journal = "journal"
    const val Activity = "activity"
    const val News = "news?topic={topic}"
    const val Article = "article/{id}"
    const val Match = "match/{id}"
    const val NewHabit = "habit/new"
    const val HabitDetails = "habit/{habitId}"
    const val EditHabit = "habit/edit/{habitId}"
    const val Finance = "finance"
    const val FinanceImport = "finance/import"
    const val FinanceNewTransaction = "finance/transaction/new"
    const val FinanceTransaction = "finance/transaction/{transactionId}"
    const val FinanceEditTransaction = "finance/transaction/edit/{transactionId}"
    const val FinanceCategories = "finance/categories"
    const val FinanceNewCategory = "finance/category/new"
    const val FinanceEditCategory = "finance/category/edit/{categoryId}"
    const val FinanceBudgets = "finance/budgets"
    const val FinanceEditBudget = "finance/budget/{categoryId}/{monthKey}"
    const val FinanceAnalytics = "finance/analytics"
    const val Vault = "vault"
    const val VaultNew = "vault/new"
    const val VaultSync = "vault/sync"
    const val VaultEntry = "vault/entry/{entryId}"
    const val Alarms = "alarms"
    const val NewAlarm = "alarms/new"
    const val EditAlarm = "alarms/edit/{alarmId}"
}

private data class MainDestination(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

@Composable
fun MomentumApp(
    viewModel: PreferencesViewModel = hiltViewModel(),
    showAlarmsRequests: Int = 0,
) {
    val navController = rememberNavController()
    val preferencesState by viewModel.state.collectAsState()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val mainDestinations = listOf(
        MainDestination(MomentumRoutes.Today, "Today", Icons.Outlined.Home),
        MainDestination(MomentumRoutes.Habits, "Habits", Icons.Outlined.CheckCircle),
        MainDestination(MomentumRoutes.Progress, "Progress", Icons.Outlined.BarChart),
        MainDestination(MomentumRoutes.Finance, "Money", Icons.Outlined.AccountBalanceWallet),
    )
    val showBottomBar = currentDestination?.route in mainDestinations.map { it.route }
    val isMainTab = currentDestination?.route in mainDestinations.map { it.route }

    fun navigateToMain(route: String) {
        if (currentDestination?.route == route) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BackHandler(enabled = isMainTab && currentDestination?.route != MomentumRoutes.Today) {
        navigateToMain(MomentumRoutes.Today)
    }
    LaunchedEffect(
        preferencesState.isLoading,
        preferencesState.preferences.onboardingComplete,
        currentDestination?.route,
    ) {
        if (!preferencesState.isLoading && !preferencesState.preferences.onboardingComplete &&
            currentDestination?.route != MomentumRoutes.Onboarding
        ) {
            navController.navigate(MomentumRoutes.Onboarding) {
                popUpTo(MomentumRoutes.Today) { inclusive = true }
                launchSingleTop = true
            }
        } else if (!preferencesState.isLoading && preferencesState.preferences.onboardingComplete &&
            currentDestination?.route == MomentumRoutes.Onboarding
        ) {
            navController.navigate(MomentumRoutes.Today) {
                popUpTo(MomentumRoutes.Onboarding) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(showAlarmsRequests, preferencesState.isLoading, preferencesState.preferences.onboardingComplete) {
        if (showAlarmsRequests > 0 && !preferencesState.isLoading && preferencesState.preferences.onboardingComplete) {
            navController.navigate(MomentumRoutes.Alarms) { launchSingleTop = true }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 0.dp,
                ) {
                    mainDestinations.forEach { destination ->
                        key(destination.route) {
                            val selected =
                                currentDestination?.hierarchy?.any { it.route == destination.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navigateToMain(destination.route)
                                },
                                icon = { Icon(destination.icon, contentDescription = destination.label) },
                                label = { Text(destination.label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { contentPadding ->
        NavHost(
            navController = navController,
            startDestination = MomentumRoutes.Today,
            modifier = Modifier
                .padding(contentPadding)
                .background(MaterialTheme.colorScheme.background),
        ) {
            composable(MomentumRoutes.Onboarding) {
                OnboardingScreen(viewModel)
            }
            composable(MomentumRoutes.Today) {
                TodayScreen(
                    onOpenHabit = { id -> navController.navigate("habit/$id") },
                    onAddHabit = { navController.navigate(MomentumRoutes.NewHabit) },
                    onOpenHabits = { navigateToMain(MomentumRoutes.Habits) },
                    onOpenProfile = { navController.navigate(MomentumRoutes.Profile) },
                    onOpenFinance = { navigateToMain(MomentumRoutes.Finance) },
                    onOpenNews = { topic -> navController.navigate(if (topic == null) "news" else "news?topic=$topic") },
                    onOpenArticle = { id -> navController.navigate("article/${Uri.encode(id)}") },
                    onOpenMatch = { id -> navController.navigate("match/${Uri.encode(id)}") },
                )
            }
            composable(
                route = MomentumRoutes.News,
                arguments = listOf(
                    navArgument("topic") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) {
                NewsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenArticle = { id -> navController.navigate("article/${Uri.encode(id)}") },
                    onOpenMatch = { id -> navController.navigate("match/${Uri.encode(id)}") },
                )
            }
            composable(
                route = MomentumRoutes.Match,
                arguments = listOf(navArgument(MatchViewModel.ID_ARG) { type = NavType.StringType }),
            ) {
                MatchScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = MomentumRoutes.Article,
                arguments = listOf(navArgument(ArticleViewModel.ID_ARG) { type = NavType.StringType }),
            ) {
                ArticleScreen(onBack = { navController.popBackStack() })
            }
            composable(MomentumRoutes.Activity) {
                ActivityDashboardScreen(onBack = { navController.popBackStack() })
            }
            composable(MomentumRoutes.Habits) {
                HabitsScreen(
                    onOpenHabit = { id -> navController.navigate("habit/$id") },
                    onAddHabit = { navController.navigate(MomentumRoutes.NewHabit) },
                )
            }
            composable(MomentumRoutes.Progress) {
                ProgressScreen(
                    onOpenGoals = { navController.navigate(MomentumRoutes.Goals) },
                    onCreateGoal = { navController.navigate(MomentumRoutes.NewGoal) },
                    onOpenCalendar = { navController.navigate(MomentumRoutes.Calendar) },
                    onOpenReview = { navController.navigate(MomentumRoutes.WeeklyReview) },
                    onOpenJournal = { navController.navigate(MomentumRoutes.Journal) },
                    onOpenActivity = { navController.navigate(MomentumRoutes.Activity) },
                )
            }
            composable(MomentumRoutes.Goals) {
                GoalsScreen(
                    onCreateGoal = { navController.navigate(MomentumRoutes.NewGoal) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(MomentumRoutes.ProfileGoals) {
                GoalsScreen(
                    onCreateGoal = { navController.navigate(MomentumRoutes.NewGoal) },
                    onBack = { navController.popBackStack() },
                )
            }
            composable(MomentumRoutes.NewGoal) {
                GoalEditorScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable(MomentumRoutes.Profile) {
                ProfileScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAccount = { navController.navigate(MomentumRoutes.Account) },
                    onOpenPasswords = { navController.navigate(MomentumRoutes.Vault) },
                    onOpenAlarms = { navController.navigate(MomentumRoutes.Alarms) },
                    viewModel = viewModel,
                )
            }
            composable(MomentumRoutes.Vault) {
                VaultScreen(
                    onBack = { navController.popBackStack() },
                    onOpenEntry = { id -> navController.navigate("vault/entry/$id") },
                    onAdd = { navController.navigate(MomentumRoutes.VaultNew) },
                    onSetUpSync = { navController.navigate(MomentumRoutes.VaultSync) },
                )
            }
            composable(MomentumRoutes.VaultSync) {
                VaultSyncSetupScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAccount = { navController.navigate(MomentumRoutes.Account) },
                )
            }
            composable(MomentumRoutes.VaultNew) {
                VaultEditorScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = MomentumRoutes.VaultEntry,
                arguments = listOf(navArgument("entryId") { type = NavType.StringType }),
            ) {
                VaultDetailScreen(onBack = { navController.popBackStack() })
            }
            composable(MomentumRoutes.Alarms) {
                AlarmsScreen(
                    onBack = { navController.popBackStack() },
                    onCreate = { navController.navigate(MomentumRoutes.NewAlarm) },
                    onEdit = { id -> navController.navigate("alarms/edit/$id") },
                )
            }
            composable(MomentumRoutes.NewAlarm) {
                AlarmEditorScreen(onClose = { navController.popBackStack() })
            }
            composable(
                route = MomentumRoutes.EditAlarm,
                arguments = listOf(navArgument("alarmId") { type = NavType.StringType }),
            ) {
                AlarmEditorScreen(onClose = { navController.popBackStack() })
            }
            composable(MomentumRoutes.Account) {
                AccountScreen(onBack = { navController.popBackStack() })
            }
            composable(MomentumRoutes.Calendar) {
                CalendarScreen(onBack = { navController.popBackStack() })
            }
            composable(MomentumRoutes.WeeklyReview) {
                WeeklyReviewScreen(onBack = { navController.popBackStack() })
            }
            composable(MomentumRoutes.Journal) {
                JournalScreen(onBack = { navController.popBackStack() })
            }
            composable(MomentumRoutes.NewHabit) {
                HabitEditorScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = MomentumRoutes.HabitDetails,
                arguments = listOf(navArgument("habitId") { type = NavType.StringType }),
            ) {
                HabitDetailsScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate("habit/edit/$id") },
                )
            }
            composable(MomentumRoutes.Finance) { entry ->
                val showDay by entry.savedStateHandle.getStateFlow<Long?>(SHOW_MONEY_DAY, null).collectAsState()
                MoneyScreen(
                    showDay = showDay?.let(java.time.LocalDate::ofEpochDay),
                    onDayShown = { entry.savedStateHandle[SHOW_MONEY_DAY] = null },
                    onOpenPayment = { id -> navController.navigate("finance/transaction/$id") },
                    onImportStatement = { navController.navigate(MomentumRoutes.FinanceImport) { launchSingleTop = true } },
                    onAddPayment = { navController.navigate(MomentumRoutes.FinanceNewTransaction) },
                    onOpenBudgets = { navController.navigate(MomentumRoutes.FinanceBudgets) },
                    onOpenCategories = { navController.navigate(MomentumRoutes.FinanceCategories) },
                    onOpenTrends = { navController.navigate(MomentumRoutes.FinanceAnalytics) },
                )
            }
            composable(MomentumRoutes.FinanceImport) {
                StatementImportScreen(
                    onClose = { navController.popBackStack() },
                    onImported = { lastDay ->
                        // Show the month the statement ends in, with its last day selected.
                        navController.previousBackStackEntry?.savedStateHandle?.set(SHOW_MONEY_DAY, lastDay?.toEpochDay())
                        navController.popBackStack()
                    },
                )
            }
            composable(MomentumRoutes.FinanceNewTransaction) {
                FinanceTransactionEditorScreen(
                    transactionId = null,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable(
                route = MomentumRoutes.FinanceTransaction,
                arguments = listOf(navArgument("transactionId") { type = NavType.StringType }),
            ) {
                PaymentDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate("finance/transaction/edit/$id") },
                )
            }
            composable(
                route = MomentumRoutes.FinanceEditTransaction,
                arguments = listOf(navArgument("transactionId") { type = NavType.StringType }),
            ) { entry ->
                FinanceTransactionEditorScreen(
                    transactionId = entry.arguments?.getString("transactionId"),
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable(MomentumRoutes.FinanceCategories) {
                FinanceCategoriesScreen(
                    onBack = { navController.popBackStack() },
                    onAddCategory = { navController.navigate(MomentumRoutes.FinanceNewCategory) },
                    onEditCategory = { id -> navController.navigate("finance/category/edit/$id") },
                )
            }
            composable(MomentumRoutes.FinanceNewCategory) {
                FinanceCategoryEditorScreen(
                    categoryId = null,
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable(
                route = MomentumRoutes.FinanceEditCategory,
                arguments = listOf(navArgument("categoryId") { type = NavType.StringType }),
            ) { entry ->
                FinanceCategoryEditorScreen(
                    categoryId = entry.arguments?.getString("categoryId"),
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable(MomentumRoutes.FinanceBudgets) {
                FinanceBudgetsScreen(
                    onBack = { navController.popBackStack() },
                    onEditBudget = { id, monthKey -> navController.navigate("finance/budget/$id/$monthKey") },
                )
            }
            composable(
                route = MomentumRoutes.FinanceEditBudget,
                arguments = listOf(
                    navArgument("categoryId") { type = NavType.StringType },
                    navArgument("monthKey") { type = NavType.StringType },
                ),
            ) { entry ->
                FinanceBudgetEditorScreen(
                    categoryId = entry.arguments?.getString("categoryId").orEmpty(),
                    monthKey = entry.arguments?.getString("monthKey"),
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }
            composable(MomentumRoutes.FinanceAnalytics) {
                FinanceAnalyticsScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = MomentumRoutes.EditHabit,
                arguments = listOf(navArgument("habitId") { type = NavType.StringType }),
            ) {
                HabitEditorScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

/** Set by the import screen so Money opens on the last day of the imported statement. */
private const val SHOW_MONEY_DAY = "money_show_day"
