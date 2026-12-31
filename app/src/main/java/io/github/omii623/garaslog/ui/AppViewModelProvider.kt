package io.github.omii623.garaslog.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.omii623.garaslog.CashApplication
import io.github.omii623.garaslog.di.AppContainer
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.account.AccountDetailViewModel
import io.github.omii623.garaslog.ui.account.AccountEditViewModel
import io.github.omii623.garaslog.ui.account.AccountsViewModel
import io.github.omii623.garaslog.ui.backup.BackupViewModel
import io.github.omii623.garaslog.ui.bankloan.BankLoanDetailViewModel
import io.github.omii623.garaslog.ui.bankloan.BankLoanEditViewModel
import io.github.omii623.garaslog.ui.bankloan.BankLoanPrefill
import io.github.omii623.garaslog.ui.bankloan.BankLoanPrepaymentViewModel
import io.github.omii623.garaslog.ui.bankloan.BankLoansViewModel
import io.github.omii623.garaslog.ui.category.CategoriesViewModel
import io.github.omii623.garaslog.ui.category.CategoryEditViewModel
import io.github.omii623.garaslog.ui.currency.CurrenciesViewModel
import io.github.omii623.garaslog.ui.exchange.ExchangeViewModel
import io.github.omii623.garaslog.ui.favorite.FavoriteEditViewModel
import io.github.omii623.garaslog.ui.favorite.FavoritesViewModel
import io.github.omii623.garaslog.ui.home.HomeViewModel
import io.github.omii623.garaslog.ui.loan.LoanCalculatorViewModel
import io.github.omii623.garaslog.ui.loan.LoanDetailViewModel
import io.github.omii623.garaslog.ui.loan.LoanEditViewModel
import io.github.omii623.garaslog.ui.loan.LoanMovementViewModel
import io.github.omii623.garaslog.ui.loan.LoansViewModel
import io.github.omii623.garaslog.ui.lock.LockViewModel
import io.github.omii623.garaslog.ui.lock.PinSetupMode
import io.github.omii623.garaslog.ui.lock.PinSetupViewModel
import io.github.omii623.garaslog.ui.lock.ReauthViewModel
import io.github.omii623.garaslog.ui.navigation.Routes
import io.github.omii623.garaslog.ui.quick.DataWidgetConfigViewModel
import io.github.omii623.garaslog.ui.quick.QuickEntryViewModel
import io.github.omii623.garaslog.ui.quick.QuickSettingsViewModel
import io.github.omii623.garaslog.ui.quick.QuickWidgetConfigViewModel
import io.github.omii623.garaslog.ui.reconcile.ReconcileAllViewModel
import io.github.omii623.garaslog.ui.reconcile.ReconcileUndoViewModel
import io.github.omii623.garaslog.ui.reconcile.ReconcileViewModel
import io.github.omii623.garaslog.ui.recurring.RecurringViewModel
import io.github.omii623.garaslog.ui.recurring.RuleEditViewModel
import io.github.omii623.garaslog.ui.reports.ReportsViewModel
import io.github.omii623.garaslog.ui.settings.SettingsViewModel
import io.github.omii623.garaslog.ui.transaction.TransactionFormViewModel
import io.github.omii623.garaslog.ui.transactions.TransactionsViewModel

/** Minden ViewModel itt kapja meg a függőségeit. Új képernyő → új `initializer`. */
object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            with(container()) {
                HomeViewModel(
                    settingsRepository, currencyRepository, accountRepository,
                    transactionRepository, recurringRepository, reconcileRepository,
                )
            }
        }
        initializer {
            val type = TransactionType.valueOf(checkNotNull(createSavedStateHandle().get<String>(Routes.ARG_TYPE)))
            val editId = createSavedStateHandle().get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            with(container()) {
                TransactionFormViewModel(
                    type, editId, accountRepository, categoryRepository, currencyRepository, transactionRepository,
                    bankLoanRepository, sessionDefaults,
                )
            }
        }
        initializer {
            with(container()) {
                QuickEntryViewModel(
                    accountRepository, categoryRepository, currencyRepository, transactionRepository, settingsRepository.quickEntryAccountId,
                    settingsRepository.widgetAccounts.all, favoriteRepository::get,
                )
            }
        }
        initializer {
            with(container()) { FavoritesViewModel(favoriteRepository, currencyRepository, settingsRepository.hideAmounts) }
        }
        initializer {
            val id = createSavedStateHandle().get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            with(container()) {
                FavoriteEditViewModel(
                    id, favoriteRepository, accountRepository, categoryRepository, currencyRepository, settingsRepository.quickEntryAccountId,
                )
            }
        }
        initializer {
            with(container()) { QuickSettingsViewModel(settingsRepository, securityRepository, accountRepository) }
        }
        initializer {
            with(container()) { QuickWidgetConfigViewModel(settingsRepository.widgetAccounts, accountRepository) }
        }
        initializer {
            with(container()) {
                DataWidgetConfigViewModel(settingsRepository.widgetOptions, securityRepository.lockStateId, settingsRepository.hideAmountsDefault) {
                    it.content.choices(this)
                }
            }
        }
        initializer {
            with(container()) { CategoriesViewModel(categoryRepository, currencyRepository, budgetRepository) }
        }
        initializer {
            val args = createSavedStateHandle()
            val id = args.get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            val type = CategoryType.valueOf(args.get<String>(Routes.ARG_TYPE) ?: CategoryType.EXPENSE.name)
            with(container()) {
                CategoryEditViewModel(id, type, categoryRepository, currencyRepository, settingsRepository)
            }
        }
        initializer {
            val editId = createSavedStateHandle().get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            with(container()) {
                ExchangeViewModel(
                    editId, accountRepository, currencyRepository, exchangeRateRepository, transactionRepository,
                )
            }
        }
        initializer {
            with(container()) { AccountsViewModel(accountRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            with(container()) {
                AccountDetailViewModel(
                    createSavedStateHandle(), accountRepository, currencyRepository, transactionRepository, settingsRepository, reconcileRepository,
                )
            }
        }
        initializer {
            val args = createSavedStateHandle()
            with(container()) {
                ReconcileViewModel(
                    accountId = args.get<Long>(Routes.ARG_ACCOUNT)?.takeIf { it >= 0 },
                    adjustmentId = args.get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 },
                    accountRepository, categoryRepository, currencyRepository, recurringRepository, transactionRepository,
                    reconcileRepository, settingsRepository.hideAmounts,
                )
            }
        }
        initializer {
            with(container()) {
                ReconcileAllViewModel(
                    categoryRepository, currencyRepository, reconcileRepository, settingsRepository.hideAmounts,
                )
            }
        }
        initializer {
            with(container()) { ReconcileUndoViewModel(reconcileRepository) }
        }
        initializer {
            val id = createSavedStateHandle().get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            with(container()) { AccountEditViewModel(id, accountRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            with(container()) { CurrenciesViewModel(settingsRepository, currencyRepository, exchangeRateRepository) }
        }
        initializer {
            with(container()) { BackupViewModel(backupManager, appLockManager) }
        }
        initializer {
            with(container()) {
                SettingsViewModel(
                    settingsRepository, currencyRepository, dataResetter, securityRepository, biometricAvailability,
                    biometricAuthenticator,
                )
            }
        }
        initializer {
            with(container()) {
                TransactionsViewModel(
                    transactionRepository, accountRepository, categoryRepository, currencyRepository, settingsRepository,
                )
            }
        }
        initializer {
            with(container()) { RecurringViewModel(recurringRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            val id = createSavedStateHandle().get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            with(container()) {
                RuleEditViewModel(id, recurringRepository, accountRepository, categoryRepository, currencyRepository)
            }
        }
        initializer {
            with(container()) { LoanCalculatorViewModel(settingsRepository, currencyRepository) }
        }
        initializer {
            with(container()) { LoansViewModel(loanRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            val id = createSavedStateHandle().get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            with(container()) { LoanEditViewModel(id, loanRepository, accountRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            val id = checkNotNull(createSavedStateHandle().get<Long>(Routes.ARG_ID))
            with(container()) {
                LoanDetailViewModel(id, loanRepository, currencyRepository, settingsRepository)
            }
        }
        initializer {
            val args = createSavedStateHandle()
            val loanId = checkNotNull(args.get<Long>(Routes.ARG_LOAN))
            val increase = args.get<Boolean>(Routes.ARG_INCREASE) ?: true
            val editId = args.get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            with(container()) {
                LoanMovementViewModel(loanId, increase, editId, loanRepository, accountRepository, currencyRepository)
            }
        }
        initializer {
            with(container()) { BankLoansViewModel(bankLoanRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            val args = createSavedStateHandle()
            val id = args.get<Long>(Routes.ARG_ID)?.takeIf { it >= 0 }
            val prefill = BankLoanPrefill(
                principalText = args.get<String>(Routes.ARG_PRINCIPAL)?.takeIf { it.isNotBlank() },
                thmPercent = args.get<String>(Routes.ARG_THM)?.toDoubleOrNull(),
                months = args.get<Int>(Routes.ARG_MONTHS)?.takeIf { it > 0 },
            ).takeIf { it.principalText != null || it.thmPercent != null || it.months != null }
            with(container()) {
                BankLoanEditViewModel(id, prefill, bankLoanRepository, accountRepository, currencyRepository)
            }
        }
        initializer {
            val id = checkNotNull(createSavedStateHandle().get<Long>(Routes.ARG_ID))
            with(container()) { BankLoanDetailViewModel(id, bankLoanRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            val id = checkNotNull(createSavedStateHandle().get<Long>(Routes.ARG_ID))
            with(container()) { BankLoanPrepaymentViewModel(id, bankLoanRepository, currencyRepository) }
        }
        initializer {
            with(container()) { ReportsViewModel(reportRepository, categoryRepository, currencyRepository, settingsRepository) }
        }
        initializer {
            with(container()) {
                LockViewModel(
                    security = securityRepository,
                    lockManager = appLockManager,
                    biometrics = biometricAuthenticator,
                    biometricAvailability = biometricAvailability,
                    deviceCredential = biometricAuthenticator,
                    resetAllData = { dataResetter.resetAll() },
                )
            }
        }
        initializer {
            val mode = createSavedStateHandle().get<String>(Routes.ARG_MODE)
                ?.let { name -> PinSetupMode.entries.firstOrNull { it.name == name } } ?: PinSetupMode.CREATE
            with(container()) { PinSetupViewModel(mode, securityRepository, biometricAuthenticator, biometricAvailability) }
        }
        initializer {
            with(container()) { ReauthViewModel(securityRepository, biometricAuthenticator, biometricAvailability) }
        }
    }

    private fun CreationExtras.container(): AppContainer =
        (this[APPLICATION_KEY] as CashApplication).container
}
