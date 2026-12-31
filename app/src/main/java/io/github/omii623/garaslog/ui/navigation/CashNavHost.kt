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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.AppViewModelProvider
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.about.AboutRoute
import io.github.omii623.garaslog.ui.about.LicenseTextRoute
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
import io.github.omii623.garaslog.ui.favorite.FavoriteEditRoute
import io.github.omii623.garaslog.ui.favorite.FavoritesRoute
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
import io.github.omii623.garaslog.ui.quick.QuickSettingsRoute
import io.github.omii623.garaslog.ui.reconcile.ReconcileAllRoute
import io.github.omii623.garaslog.ui.reconcile.ReconcileMessage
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
 * @param openTransaction megnyitandó tétel (a gyors rögzítés „Részletek” gombja); a képernyőjét a [findTransaction]-nel
 *   beolvasott, tárolt tétel dönti el. Utána [onTransactionOpened] hívódik (akkor is, ha a tétel már nincs meg).
 * @param openPage egy widgetről kért oldal; a megnyitása után [onPageOpened] hívódik.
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
    openTransaction: Long? = null,
    findTransaction: suspend (Long) -> TransactionEntity? = { null },
    onTransactionOpened: () -> Unit = {},
    openPage: PageRequest? = null,
    onPageOpened: () -> Unit = {},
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
    LaunchedEffect(openTransaction) {
        if (openTransaction != null) {
            findTransaction(openTransaction)?.let { navController.navigate(Routes.openTransaction(it)) }
            onTransactionOpened()
        }
    }
    LaunchedEffect(openPage) {
        if (openPage != null) {
            navController.open(openPage)
            onPageOpened()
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
    // Név szerint zár be: ha mentés közben már visszaléptek, nem visz még egy oldallal hátrébb.
    var reconcileOrigin by rememberSaveable { mutableStateOf<String?>(null) }
    val onReconciled: (String, List<Long>) -> Unit = { route, checkIds ->
        reconcileUndo.onSaved(checkIds)
        navController.popBackStack(route, inclusive = true)
        reconcileOrigin = navController.currentDestination?.route
    }
    // Egy másik képernyőre lépve az üzenet eltűnik: az alján lévő mentés gombot takarná el.
    LaunchedEffect(currentRoute) {
        if (!showBottomBar && currentRoute != reconcileOrigin) snackbar.currentSnackbarData?.dismiss()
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
            composable(Routes.HOME) { entry ->
                HomeRoute(
                    HomeActions(
                        onIncome = { navController.navigateFrom(entry, Routes.transactionForm(TransactionType.INCOME)) },
                        onExpense = { navController.navigateFrom(entry, Routes.transactionForm(TransactionType.EXPENSE)) },
                        onExchange = { navController.navigateFrom(entry, Routes.EXCHANGE_NEW) },
                        onTransaction = { navController.navigateFrom(entry, Routes.openRow(it)) },
                        onPending = { navController.navigateFrom(entry, Routes.RECURRING) },
                        onReconcile = { navController.navigateFrom(entry, Routes.RECONCILE_ALL) { launchSingleTop = true } },
                    )
                )
            }
            composable(Routes.TRANSACTIONS) { entry ->
                TransactionsRoute(onEdit = { navController.navigateFrom(entry, Routes.openRow(it)) })
            }
            composable(Routes.REPORTS) { ReportsRoute() }
            composable(Routes.MORE) { entry ->
                MoreScreen(
                    onAccounts = { navController.navigateFrom(entry, Routes.ACCOUNTS) },
                    onCategories = { navController.navigateFrom(entry, Routes.CATEGORIES) },
                    onRecurring = { navController.navigateFrom(entry, Routes.RECURRING) },
                    onLoans = { navController.navigateFrom(entry, Routes.LOANS_HUB) },
                    onCurrencies = { navController.navigateFrom(entry, Routes.CURRENCIES) },
                    onSettings = { navController.navigateFrom(entry, Routes.SETTINGS) },
                )
            }
            composable(Routes.CURRENCIES) { entry ->
                CurrenciesRoute(onBack = { navController.popFrom(entry) })
            }
            composable(Routes.SETTINGS) { entry ->
                SettingsRoute(
                    onBack = { navController.popFrom(entry) },
                    onAccounts = { navController.navigateFrom(entry, Routes.ACCOUNTS) },
                    onCategories = { navController.navigateFrom(entry, Routes.CATEGORIES) },
                    onCurrencies = { navController.navigateFrom(entry, Routes.CURRENCIES) },
                    onBackup = { navController.navigateFrom(entry, Routes.BACKUP) },
                    onQuickEntry = { navController.navigateFrom(entry, Routes.QUICK_ENTRY) },
                    onAbout = { navController.navigateFrom(entry, Routes.ABOUT) },
                    onPinSetup = { mode -> navController.navigateFrom(entry, Routes.pinSetup(mode)) },
                )
            }
            composable(
                Routes.PIN_SETUP,
                arguments = listOf(navArgument(Routes.ARG_MODE) { type = NavType.StringType; defaultValue = PinSetupMode.CREATE.name }),
            ) { entry ->
                PinSetupRoute(onDone = { navController.popFrom(entry) })
            }
            composable(Routes.QUICK_ENTRY) { entry ->
                QuickSettingsRoute(
                    onBack = { navController.popFrom(entry) },
                    onFavorites = { navController.navigateFrom(entry, Routes.FAVORITES) },
                )
            }
            composable(Routes.FAVORITES) { entry ->
                FavoritesRoute(
                    onBack = { navController.popFrom(entry) },
                    onEdit = { navController.navigateFrom(entry, Routes.favoriteEdit(it)) },
                    onNew = { navController.navigateFrom(entry, Routes.FAVORITE_NEW) },
                )
            }
            composable(
                Routes.FAVORITE_EDIT,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { entry -> FavoriteEditRoute(onDone = { navController.popFrom(entry) }) }
            composable(Routes.ABOUT) { entry ->
                AboutRoute(
                    onBack = { navController.popFrom(entry) },
                    onLicense = { navController.navigateFrom(entry, Routes.LICENSE_TEXT) },
                )
            }
            composable(Routes.LICENSE_TEXT) { entry -> LicenseTextRoute(onBack = { navController.popFrom(entry) }) }
            composable(Routes.BACKUP) { entry ->
                BackupRoute(
                    onBack = { navController.popFrom(entry) },
                    onPinSetup = { navController.navigateFrom(entry, Routes.pinSetup(PinSetupMode.CREATE)) },
                )
            }

            composable(Routes.ACCOUNTS) { entry ->
                AccountsRoute(
                    onBack = { navController.popFrom(entry) },
                    onOpen = { navController.navigateFrom(entry, Routes.accountDetail(it)) },
                    onNew = { navController.navigateFrom(entry, Routes.ACCOUNT_NEW) },
                    onReconcileAll = { navController.navigateFrom(entry, Routes.RECONCILE_ALL) { launchSingleTop = true } },
                )
            }
            composable(
                Routes.RECONCILE,
                arguments = listOf(
                    navArgument(Routes.ARG_ACCOUNT) { type = NavType.LongType; defaultValue = -1L },
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { entry ->
                ReconcileRoute(
                    onBack = { navController.popFrom(entry) },
                    onSaved = { checkIds -> onReconciled(Routes.RECONCILE, checkIds) },
                    onPending = { navController.navigateFrom(entry, Routes.RECURRING) },
                )
            }
            composable(Routes.RECONCILE_ALL) { entry ->
                ReconcileAllRoute(
                    onBack = { navController.popFrom(entry) },
                    onSaved = { checkIds -> onReconciled(Routes.RECONCILE_ALL, checkIds) },
                )
            }
            composable(Routes.ACCOUNT_DETAIL, arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_ID) ?: -1L
                AccountDetailRoute(
                    onBack = { navController.popFrom(entry) },
                    onEdit = { navController.navigateFrom(entry, Routes.accountEdit(id)) },
                    onReconcile = { navController.navigateFrom(entry, Routes.reconcile(id)) { launchSingleTop = true } },
                    onTransaction = { navController.navigateFrom(entry, Routes.openRow(it)) },
                )
            }
            composable(
                Routes.ACCOUNT_EDIT,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { entry ->
                AccountEditRoute(onDone = { navController.popFrom(entry) })
            }

            composable(Routes.CATEGORIES) { entry ->
                CategoriesRoute(
                    onBack = { navController.popFrom(entry) },
                    onEdit = { navController.navigateFrom(entry, Routes.categoryEdit(it)) },
                    onNew = { navController.navigateFrom(entry, Routes.categoryNew(it)) },
                )
            }
            composable(
                Routes.CATEGORY_EDIT,
                arguments = listOf(
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                    navArgument(Routes.ARG_TYPE) { type = NavType.StringType; defaultValue = "EXPENSE" },
                ),
            ) { entry ->
                CategoryEditRoute(onDone = { navController.popFrom(entry) })
            }

            composable(
                Routes.TRANSACTION_FORM,
                arguments = listOf(
                    navArgument(Routes.ARG_TYPE) { type = NavType.StringType },
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { entry ->
                TransactionFormRoute(onDone = { navController.popFrom(entry) })
            }
            composable(
                Routes.EXCHANGE,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { entry -> ExchangeRoute(onDone = { navController.popFrom(entry) }) }
            composable(Routes.RECURRING) { entry ->
                RecurringRoute(
                    onBack = { navController.popFrom(entry) },
                    onEditRule = { navController.navigateFrom(entry, Routes.ruleEdit(it)) },
                    onNewRule = { navController.navigateFrom(entry, Routes.RULE_NEW) },
                    onOpenBankLoan = { navController.navigateFrom(entry, Routes.bankLoanDetail(it)) },
                )
            }
            composable(
                Routes.RULE_EDIT,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { entry -> RuleEditRoute(onDone = { navController.popFrom(entry) }) }

            composable(Routes.LOANS_HUB) { entry ->
                LoanHubScreen(
                    onBack = { navController.popFrom(entry) },
                    onPrivateLoans = { navController.navigateFrom(entry, Routes.LOANS) },
                    onBankLoans = { navController.navigateFrom(entry, Routes.BANK_LOANS) },
                    onCalculator = { navController.navigateFrom(entry, Routes.LOAN_CALCULATOR) },
                )
            }
            composable(Routes.LOAN_CALCULATOR) { entry ->
                LoanCalculatorRoute(
                    onBack = { navController.popFrom(entry) },
                    onSaveAsLoan = { principalText, thm, months ->
                        navController.navigateFrom(entry, Routes.bankLoanFromCalculator(principalText, thm, months))
                    },
                )
            }
            composable(Routes.BANK_LOANS) { entry ->
                BankLoansRoute(
                    onBack = { navController.popFrom(entry) },
                    onOpen = { navController.navigateFrom(entry, Routes.bankLoanDetail(it)) },
                    onNew = { navController.navigateFrom(entry, Routes.BANK_LOAN_NEW) },
                )
            }
            composable(Routes.BANK_LOAN_DETAIL, arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_ID) ?: -1L
                BankLoanDetailRoute(
                    onBack = { navController.popFrom(entry) },
                    onEdit = { navController.navigateFrom(entry, Routes.bankLoanEdit(id)) },
                    onPrepay = { navController.navigateFrom(entry, Routes.bankLoanPrepay(id)) },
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
                    if (savedId == null || !isNew) navController.popFrom(entry)
                    else navController.navigateFrom(entry, Routes.bankLoanDetail(savedId)) { popUpTo(Routes.BANK_LOAN_EDIT) { inclusive = true } }
                })
            }
            composable(
                Routes.BANK_LOAN_PREPAY,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType }),
            ) { entry -> BankLoanPrepaymentRoute(onDone = { navController.popFrom(entry) }) }
            composable(Routes.LOANS) { entry ->
                LoansRoute(
                    onBack = { navController.popFrom(entry) },
                    onOpen = { navController.navigateFrom(entry, Routes.loanDetail(it)) },
                    onNew = { navController.navigateFrom(entry, Routes.LOAN_NEW) },
                )
            }
            composable(Routes.LOAN_DETAIL, arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType })) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_ID) ?: -1L
                LoanDetailRoute(
                    onBack = { navController.popFrom(entry) },
                    onEdit = { navController.navigateFrom(entry, Routes.loanEdit(id)) },
                    onNewMovement = { increase -> navController.navigateFrom(entry, Routes.loanMovementNew(id, increase)) },
                    onMovement = { txId -> navController.navigateFrom(entry, Routes.loanMovementEdit(id, txId)) },
                )
            }
            composable(
                Routes.LOAN_MOVEMENT,
                arguments = listOf(
                    navArgument(Routes.ARG_LOAN) { type = NavType.LongType },
                    navArgument(Routes.ARG_INCREASE) { type = NavType.BoolType; defaultValue = true },
                    navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L },
                ),
            ) { entry -> LoanMovementRoute(onDone = { navController.popFrom(entry) }) }
            composable(
                Routes.LOAN_EDIT,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.LongType; defaultValue = -1L }),
            ) { entry ->
                LoanEditRoute(onDone = { newId ->
                    if (newId == null) navController.popFrom(entry)
                    else navController.navigateFrom(entry, Routes.loanDetail(newId)) { popUpTo(Routes.LOAN_EDIT) { inclusive = true } }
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

/** Ha már az a számla van nyitva, marad; egy másik számla oldala viszont új oldal, a launchSingleTop a régi adataival hagyná ott. */
private fun NavHostController.open(request: PageRequest) {
    val accountId = request.accountId
    if (accountId == null) {
        navigate(request.page.route) { launchSingleTop = true }
    } else {
        val current = currentBackStackEntry
        val isOpen = current?.destination?.route == Routes.ACCOUNT_DETAIL && current.arguments?.getLong(Routes.ARG_ID) == accountId
        if (!isOpen) navigate(Routes.accountDetail(accountId))
    }
}
