package io.github.omii623.garaslog.ui.transaction

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.BankLoanEntity
import io.github.omii623.garaslog.data.repository.BankLoanRepository
import io.github.omii623.garaslog.domain.model.PrepaymentMode
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Banki hitel tétele a tranzakciólistából megnyitva: a hitel hátraléka együtt mozog vele (#35). */
@RunWith(AndroidJUnit4::class)
class BankLoanTransactionEditTest : ReconcileTestBase() {
    private val loans by lazy { BankLoanRepository(db) }

    private suspend fun loan() = loans.save(
        BankLoanEntity(
            name = "Személyi kölcsön", currencyCode = "HUF", principalMinor = 1_000_000, thmPercent = 0.0, termMonths = 10,
            firstDueDate = today.plusMonths(1), accountId = bank,
        ),
    )

    private suspend fun prepay(loanId: Long, amount: Long, penalty: Long = 0): Long {
        val event = loans.addPrepayment(loanId, today, amount, penalty, PrepaymentMode.SHORTER_TERM, "Előtörlesztés")
        return checkNotNull(db.bankLoanDao().getEvent(event)?.transactionId)
    }

    private suspend fun outstanding(id: Long) = checkNotNull(loans.getOverview(id)).outstandingMinor

    private suspend fun ruleAmount(id: Long) = db.recurringDao().getRule(checkNotNull(loans.get(id)?.recurringRuleId))?.amountMinor

    private suspend fun form(id: Long): TransactionFormViewModel {
        val vm = TransactionFormViewModel(TransactionType.EXPENSE, id, accounts, categories, currencies, transactions, loans)
            .let { it.watched(it.uiState) }
        vm.uiState.await { !it.isLoading && it.draft != null }
        return vm
    }

    @Test fun `az előtörlesztés törlése a tartozást is visszaállítja`() = runBlocking {
        val loan = loan()
        val tx = prepay(loan, 300_000)
        assertEquals(700_000L, outstanding(loan))
        form(tx).also { it.delete() }.uiState.await { it.isSaved }
        assertEquals(612_480L, balance(bank))
        assertEquals(1_000_000L, outstanding(loan))
        assertTrue(db.bankLoanDao().getEvents(loan).isEmpty())
    }

    @Test fun `az előtörlesztés összegének átírása a tartozást is módosítja`() = runBlocking {
        val loan = loan()
        val tx = prepay(loan, 300_000, penalty = 5_000)
        val vm = form(tx)
        vm.onAmountChange("205 000")
        vm.uiState.await { it.draft?.amountMinor == 205_000L }
        vm.save()
        vm.uiState.await { it.isSaved }
        assertEquals(800_000L, outstanding(loan))
        assertEquals(5_000L, db.bankLoanDao().getEvents(loan).single().penaltyMinor)
    }

    @Test fun `a részlet törlése után a havi szabály a tervhez igazodik`() = runBlocking {
        val loan = loans.save(
            BankLoanEntity(
                name = "Két részlet", currencyCode = "HUF", principalMinor = 100_000, thmPercent = 0.0, termMonths = 2,
                firstDueDate = today.plusMonths(1), accountId = bank, monthlyPaymentOverrideMinor = 70_000,
            ),
        )
        val tx = loans.payNextInstallment(loan, today, 70_000)
        assertEquals(30_000L, ruleAmount(loan))
        form(tx).also { it.delete() }.uiState.await { it.isSaved }
        assertEquals(100_000L, outstanding(loan))
        assertEquals(70_000L, ruleAmount(loan))
    }
}
