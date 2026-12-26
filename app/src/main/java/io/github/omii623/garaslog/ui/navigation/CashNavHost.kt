package io.github.omii623.garaslog.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.account.AccountDetailRoute
import io.github.omii623.garaslog.ui.account.AccountEditRoute
import io.github.omii623.garaslog.ui.account.AccountsRoute
import io.github.omii623.garaslog.ui.backup.BackupRoute
import io.github.omii623.garaslog.ui.bankloan.BankLoanDetailRoute
import io.github.omii623.garaslog.ui.bankloan.BankLoanEditRoute
import io.github.omii623.garaslog.ui.bankloan.BankLoanPrepaymentRoute
import io.github.omii623.garaslog.ui.bankloan.BankLoansRoute
import io.github.omii623.garaslog.ui.category.CategoriesRoute
import io.github.omii623.garaslog.ui.category.CategoryEditRoute
import io.github.omii623.garaslog.ui.currency.CurrenciesRoute
import io.github.omii623.garaslog.ui.exchange.ExchangeRoute
import io.github.omii623.garaslog.ui.home.HomeActions
import io.github.omii623.garaslog.ui.home.HomeRoute
import io.github.omii623.garaslog.ui.loan.LoanCalculatorRoute
import io.github.omii623.garaslog.ui.loan.LoanDetailRoute
import io.github.omii623.garaslog.ui.loan.LoanEditRoute
import io.github.omii623.garaslog.ui.loan.LoanHubScreen
import io.github.omii623.garaslog.ui.loan.LoanMovementRoute
import io.github.omii623.garaslog.ui.loan.LoansRoute
import io.github.omii623.garaslog.ui.lock.PinSetupMode
import io.github.omii623.garaslog.ui.lock.PinSetupRoute
import io.github.omii623.garaslog.ui.more.MoreScreen
import io.github.omii623.garaslog.ui.reconcile.ReconcileAllRoute
import io.github.omii623.garaslog.ui.reconcile.ReconcileRoute
import io.github.omii623.garaslog.ui.reconcile.ReconcileUndoViewModel
import io.github.omii623.garaslog.ui.recurring.RecurringRoute
import io.github.omii623.garaslog.ui.recurring.RuleEditRoute
import io.github.omii623.garaslog.ui.reports.ReportsRoute
import io.github.omii623.garaslog.ui.settings.SettingsRoute
import io.github.omii623.garaslog.ui.transaction.TransactionFormRoute
import io.github.omii623.garaslog.ui.transactions.TransactionsRoute

/**
 * Az app váza: alsó sáv a fő oldalakon + a navigációs gráf.
 *
 * @param openPendingRequest értesítésre koppintáskor nő – ilyenkor megnyílik az Ismétlődő tételek oldal.
 * @param openPinSetupRequest az elfelejtett PIN képernyőzáras visszaállítása után nő – ilyenkor megnyílik a PIN beállítása.
 * @param pinSetupToken az [openPinSetupRequest] számláló folyamatának azonosítója (`AppLockManager.processToken`): a
 *   számláló minden folyamatban 0-ról indul, a kezelt értéket csak ugyanabban a folyamatban szabad vele összevetni.
 * @param navController a zár rétege (`AppLockGate`) fölött jön létre: zároláskor a CashApp kikerül a kompozícióból,
 *   de a NavController ugyanaz marad. Ha itt bent jönne létre, minden zárolás után egy új példány iratkozna fel az
 *   Activity életciklusára (a régi ott maradna az Activity végéig).
 */
@Composable
fun CashApp(
    openPendingRequest: Int = 0,
    openPinSetupRequest: Int = 0,
    pinSetupToken: String = "",
    navController: NavHostController = rememberNavController(),
) {
    // A már kezelt kérés száma: a zár feloldása után a CashApp újra kompozícionálódik (a mentett állapotából), ilyenkor
    // csak az új (zárolás alatt érkezett) értesítés-koppintás navigáljon. Az Activity számlálója is mentett állapot.
    var handledPendingRequest by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(openPendingRequest) {
        if (openPendingRequest != handledPendingRequest) {
            if (openPendingRequest > 0) navController.navigate(Routes.RECURRING) { launchSingleTop = true }
            handledPendingRequest = openPendingRequest
        }
    }
    // Az elfelejtett PIN után: a régi PIN már törölve (a zár ki van kapcsolva), itt lehet újat megadni. A kezelt érték a
    // folyamat azonosítójával együtt mentett: process death után az új folyamat számlálója nem egyezhet a régivel.
    var handledPinSetupRequest by rememberSaveable { mutableIntStateOf(0) }
    var handledPinSetupToken by rememberSaveable { mutableStateOf(pinSetupToken) }
    LaunchedEffect(openPinSetupRequest, pinSetupToken) {
        if (isNewRequest(pinSetupToken, openPinSetupRequest, handledPinSetupToken, handledPinSetupRequest)) {
            if (openPinSetupRequest > 0) navController.navigate(Routes.pinSetup(PinSetupMode.CREATE)) { launchSingleTop = true }
            handledPinSetupRequest = openPinSetupRequest
            handledPinSetupToken = pinSetupToken
        }
    }
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = TopLevelDestination.entries.any { it.route == currentRoute }

    // Az egyeztetés utáni üzenet azon az oldalon jelenik meg, ahova a mentés után visszajutunk.
    val reconcileUndo: ReconcileUndoViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val snackbar = remember { SnackbarHostState() }
    ReconcileMessage(reconcileUndo, snackbar)
    val onReconciled: (List<Long>) -> Unit = {
        reconcileUndo.onSaved(it)
        navController.popBackStack()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        // A testTag-ek resource-id-ként is látszanak → a Maestro flow-k `id:`-vel, nyelvtől függetlenül érik el őket.
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        bottomBar = {
            // Animált megjelenés: különben a sáv egy képkocka alatt ugrik be/ki, és vele ugrik a tartalom magassága.
            // A rendszer alsó sávjának helye az animáción kívül marad (a Scaffold a slot mért magasságával
            // számol): így a sáv nem zsugorodik a gesztussáv alá, és az animáció végén sincs visszaugrás.
            val insetColor by animateColorAsState(
                targetValue = if (showBottomBar) NavigationBarDefaults.containerColor else Color.Transparent,
                label = "bottomInsetColor",
            )
            Column {
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = expandVertically(expandFrom = Alignment.Top),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top),
                ) {
                    BottomNavigationBar(currentRoute, navController)
                }
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .background(insetColor)
                        .windowInsetsBottomHeight(WindowInsets.navigationBars),
                )
            }
        },
    ) { padding ->
        NavHost(
            navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
            enterTransition = NavTransitions.enter,
            exitTransition = NavTransitions.exit,
            popEnterTransition = NavTransitions.popEnter,
            popExitTransition = NavTransitions.popExit,
            predictivePopEnterTransition = NavTransitions.predictivePopEnter,
            predictivePopExitTransition = NavTransitions.predictivePopExit,
        ) {
            composable(Routes.HOME) {
                HomeRoute(
                    HomeActions(
                        onIncome = { navController.navigate(Routes.transactionForm(TransactionType.INCOME)) },
                        onExpense = { navController.navigate(Routes.transactionForm(TransactionType.EXPENSE)) },
                        onExchange = { navController.navigate(Routes.EXCHANGE_NEW) },
                        onTransaction = { navController.navigate(Routes.openRow(it)) },
                        onPending = { navController.navigate(Routes.RECURRING) },
                        onReconcile = { navController.navigate(Routes.RECONCILE_ALL) { launchSingleTop = true } },
                    )
                )
            }
            composable(Routes.TRANSACTIONS) {
                TransactionsRoute(onEdit = { navController.navigate(Routes.openRow(it)) })
            }
            composable(Routes.REPORTS) { ReportsRoute() }
            composable(Routes.MORE) {
                MoreScreen(
                    onAccounts = { navController.navigate(Routes.ACCOUNTS) },
                    onCategories = { navController.navigate(Routes.CATEGORIES) },
                    onRecurring = { navController.navigate(Routes.RECURRING) },
                    onLoans = { navController.navigate(Routes.LOANS_HUB) },
                    onCurrencies = { navController.navigate(Routes.CURRENCIES) },
                    onSettings = { navController.navigate(Routes.SETTINGS) },
                )
            }
            composable(Routes.CURRENCIES) {
                CurrenciesRoute(onBack = { navController.popBackStack() })
            }
            composable(Routes.SETTINGS) {
                SettingsRoute(
                    onBack = { navController.popBackStack() },
                    onAccounts = { navController.navigate(Routes.ACCOUNTS) },
                    onCategories = { navController.navigate(Routes.CATEGORIES) },
                    onCurrencies = { navController.navigate(Routes.CURRENCIES) },
                    onBackup = { navController.navigate(Routes.BACKUP) },
                    onPinSetup = { mode -> navController.navigate(Routes.pinSetup(mode)) },
                )
            }
            composable(
                Routes.PIN_SETUP,
                arguments = listOf(navArgument(Routes.ARG_MODE) { type = NavType.StringType; defaultValue = PinSetupMode.CREATE.name }),
            ) {
                PinSetupRoute(onDone = { navController.popBackStack() })
            }
            composable(Routes.BACKUP) {
                BackupRoute(
                    onBack = { navController.popBackStack() },
                    onPinSetup = { navController.navigate(Routes.pinSetup(PinSetupMode.CREATE)) },
                )
            }

            composable(Routes.ACCOUNTS) {
                AccountsRoute(
                    onBack = { navController.popBackStack() },
                    onOpen = { navController.navigate(Routes.accountDetail(it)) },
                    onNew = { navController.navigate(Routes.ACCOUNT_NEW) },
                    onReconcileAll = { navController.navigate(Routes.RECONCILE_ALL) { launchSingleTop = true } },
                )
            }
            composable(
                Routes.RECONCILE,
                arguments = listOf(
                    navArgument(Routes.ARG_ACCOUNT) { type = NavType.LongType; defaultValue = -1L },
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                ),
            ) {
                ReconcileRoute(
                    onBack = { navController.popBackStack() },
                    onSaved = onReconciled,
                    onPending = { navController.navigate(Routes.RECURRING) },
                )
            }
            composable(Routes.RECONCILE_ALL) {
                ReconcileAllRoute(onBack = { navController.popBackStack() }, onSaved = onReconciled)
            }
            composable(Routes.ACCOUNT_DETAIL, arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_ID) ?: -1L
                AccountDetailRoute(
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.accountEdit(id)) },
                    onReconcile = { navController.navigate(Routes.reconcile(id)) { launchSingleTop = true } },
                    onTransaction = { navController.navigate(Routes.openRow(it)) },
                )
            }
            composable(
                Routes.ACCOUNT_EDIT,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) {
                AccountEditRoute(onDone = { navController.popBackStack() })
            }

            composable(Routes.CATEGORIES) {
                CategoriesRoute(
                    onBack = { navController.popBackStack() },
                    onEdit = { navController.navigate(Routes.categoryEdit(it)) },
                    onNew = { navController.navigate(Routes.categoryNew(it)) },
                )
            }
            composable(
                Routes.CATEGORY_EDIT,
                arguments = listOf(
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                    navArgument(Routes.ARG_TYPE) { type = NavType.StringType; defaultValue = "EXPENSE" },
                ),
            ) {
                CategoryEditRoute(onDone = { navController.popBackStack() })
            }

            val back: () -> Unit = { navController.popBackStack() }
            composable(
                Routes.TRANSACTION_FORM,
                arguments = listOf(
                    navArgument(Routes.ARG_TYPE) { type = NavType.StringType },
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                ),
            ) {
                TransactionFormRoute(onDone = back)
            }
            composable(
                Routes.EXCHANGE,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { ExchangeRoute(onDone = back) }
            composable(Routes.RECURRING) {
                RecurringRoute(
                    onBack = back,
                    onEditRule = { navController.navigate(Routes.ruleEdit(it)) },
                    onNewRule = { navController.navigate(Routes.RULE_NEW) },
                    onOpenBankLoan = { navController.navigate(Routes.bankLoanDetail(it)) },
                )
            }
            composable(
                Routes.RULE_EDIT,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { RuleEditRoute(onDone = back) }

            composable(Routes.LOANS_HUB) {
                LoanHubScreen(
                    onBack = back,
                    onPrivateLoans = { navController.navigate(Routes.LOANS) },
                    onBankLoans = { navController.navigate(Routes.BANK_LOANS) },
                    onCalculator = { navController.navigate(Routes.LOAN_CALCULATOR) },
                )
            }
            composable(Routes.LOAN_CALCULATOR) {
                LoanCalculatorRoute(
                    onBack = back,
                    onSaveAsLoan = { principalText, thm, months ->
                        navController.navigate(Routes.bankLoanFromCalculator(principalText, thm, months))
                    },
                )
            }
            composable(Routes.BANK_LOANS) {
                BankLoansRoute(
                    onBack = back,
                    onOpen = { navController.navigate(Routes.bankLoanDetail(it)) },
                    onNew = { navController.navigate(Routes.BANK_LOAN_NEW) },
                )
            }
            composable(Routes.BANK_LOAN_DETAIL, arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_ID) ?: -1L
                BankLoanDetailRoute(
                    onBack = back,
                    onEdit = { navController.navigate(Routes.bankLoanEdit(id)) },
                    onPrepay = { navController.navigate(Routes.bankLoanPrepay(id)) },
                )
            }
            composable(
                Routes.BANK_LOAN_EDIT,
                arguments = listOf(
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                    navArgument(Routes.ARG_PRINCIPAL) { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument(Routes.ARG_THM) { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument(Routes.ARG_MONTHS) { type = NavType.IntType; defaultValue = -1 },
                ),
            ) { entry ->
                val isNew = (entry.arguments?.getLong(Routes.ARG_ID) ?: -1L) < 0
                BankLoanEditRoute(onDone = { savedId ->
                    // Új hitel mentése után a részletek oldal nyílik (a szerkesztő helyén); egyébként vissza.
                    if (savedId == null || !isNew) navController.popBackStack()
                    else navController.navigate(Routes.bankLoanDetail(savedId)) { popUpTo(Routes.BANK_LOAN_EDIT) { inclusive = true } }
                })
            }
            composable(
                Routes.BANK_LOAN_PREPAY,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType }),
            ) { BankLoanPrepaymentRoute(onDone = back) }
            composable(Routes.LOANS) {
                LoansRoute(
                    onBack = back,
                    onOpen = { navController.navigate(Routes.loanDetail(it)) },
                    onNew = { navController.navigate(Routes.LOAN_NEW) },
                )
            }
            composable(Routes.LOAN_DETAIL, arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_ID) ?: -1L
                LoanDetailRoute(
                    onBack = back,
                    onEdit = { navController.navigate(Routes.loanEdit(id)) },
                    onNewMovement = { increase -> navController.navigate(Routes.loanMovementNew(id, increase)) },
                    onMovement = { txId -> navController.navigate(Routes.loanMovementEdit(id, txId)) },
                )
            }
            composable(
                Routes.LOAN_MOVEMENT,
                arguments = listOf(
                    navArgument(Routes.ARG_LOAN) { type = NavType.LongType },
                    navArgument(Routes.ARG_INCREASE) { type = NavType.BoolType; defaultValue = true },
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { LoanMovementRoute(onDone = back) }
            composable(
                Routes.LOAN_EDIT,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) {
                LoanEditRoute(onDone = { newId ->
                    if (newId == null) navController.popBackStack()
                    else navController.navigate(Routes.loanDetail(newId)) { popUpTo(Routes.LOAN_EDIT) { inclusive = true } }
                })
            }
        }
    }
}

/** Fő oldalak közti váltás: nem halmozza a back stacket, megőrzi az oldalak állapotát. */
private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * Új-e egy folyamatonként számolt kérés a már kezelthez képest: más folyamat (azonosító) vagy más számláló. A zárolás
 * és feloldás miatti újrakompozíció (ugyanaz a folyamat és számláló) nem számít újnak.
 */
internal fun isNewRequest(token: String, count: Int, handledToken: String, handledCount: Int): Boolean =
    token != handledToken || count != handledCount

@Composable
private fun BottomNavigationBar(currentRoute: String?, navController: NavHostController) {
    // Alul nincs beállítás: a rendszersáv helyét a hívó tartja fenn, az animált részen kívül.
    NavigationBar(windowInsets = NavigationBarDefaults.windowInsets.only(WindowInsetsSides.Horizontal)) {
        TopLevelDestination.entries.forEach { dest ->
            NavigationBarItem(
                selected = currentRoute == dest.route,
                onClick = { navController.navigateTopLevel(dest.route) },
                icon = { Icon(dest.icon, contentDescription = null) },
                label = { Text(stringResource(dest.label)) },
                modifier = Modifier.testTag(TestTags.nav(dest.route)),
            )
        }
    }
}

/** „Rendben, a számla egyezik · Visszavonás”. */
@Composable
private fun ReconcileMessage(viewModel: ReconcileUndoViewModel, snackbar: SnackbarHostState) {
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    val ids = finished ?: return
    val text = if (ids.size == 1) stringResource(R.string.chk_done) else pluralStringResource(R.plurals.chk_all_done, ids.size, ids.size)
    val undo = stringResource(R.string.chk_undo)
    LaunchedEffect(ids) {
        val result = snackbar.showSnackbar(text, undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undo(ids)
        viewModel.onMessageGone(ids)
    }
}
