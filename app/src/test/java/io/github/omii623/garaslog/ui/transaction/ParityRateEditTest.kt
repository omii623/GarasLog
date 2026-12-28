package io.github.omii623.garaslog.ui.transaction

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.CurrencyEntity
import io.github.omii623.garaslog.data.local.entity.LoanEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.repository.LoanRepository
import io.github.omii623.garaslog.domain.model.LoanDirection
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.loan.LoanMovementViewModel
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Közel 1:1 árfolyam: szerkesztéskor a rögzített összeg nem változhat attól, hogy a mai árfolyam átlépte az 1-et (#36). */
@RunWith(AndroidJUnit4::class)
class ParityRateEditTest : ReconcileTestBase() {

    /** 1 EUR = [chf] CHF a mai árfolyam. */
    private suspend fun todayRate(chf: Double) {
        db.currencyDao().insertAll(listOf(CurrencyEntity("CHF", "Svájci frank", "CHF", 2)))
        db.exchangeRateDao().saveApiRates("EUR", mapOf("CHF" to chf), 1)
    }

    /** [amount] CHF kiadás az eurós számlán, [rate] árfolyammal rögzítve. */
    private suspend fun chfExpense(amount: Long, accountAmount: Long, rate: Double) = db.transactionDao().insert(
        TransactionEntity(
            type = TransactionType.EXPENSE, date = today, amountMinor = amount, currencyCode = "CHF", accountId = euro,
            accountAmountMinor = accountAmount, rateToAccount = rate, categoryId = food,
        ),
    )

    private suspend fun form(id: Long): TransactionFormViewModel {
        val vm = TransactionFormViewModel(TransactionType.EXPENSE, id, accounts, categories, currencies, transactions)
            .let { it.watched(it.uiState) }
        vm.uiState.await { it.draft != null }
        return vm
    }

    private suspend fun TransactionFormViewModel.saveAndGet(id: Long): TransactionEntity {
        save()
        uiState.await { it.isSaved }
        return checkNotNull(transactions.get(id))
    }

    @Test fun `csak a megjegyzés változik - a számla összege marad`() = runBlocking {
        todayRate(0.95) // ma 1 CHF > 1 EUR, rögzítéskor fordítva volt
        val id = chfExpense(10_000, 9_200, 0.92)
        val vm = form(id)
        vm.onNoteChange("javított megjegyzés")
        vm.uiState.await { it.draft?.note == "javított megjegyzés" }
        assertEquals(9_200L, vm.saveAndGet(id).accountAmountMinor)
    }

    @Test fun `az árfolyam kerekített megjelenítése sem mozdítja el a nagy összeget`() = runBlocking {
        todayRate(1.08)
        val id = chfExpense(100_000_000, 92_000_000, 0.92)
        val saved = form(id).saveAndGet(id)
        assertEquals(92_000_000L, saved.accountAmountMinor)
        assertEquals(0.92, checkNotNull(saved.rateToAccount), 0.0)
    }

    @Test fun `új összegnél is a rögzített árfolyam iránya számít`() = runBlocking {
        todayRate(0.95)
        val id = chfExpense(10_000, 9_200, 0.92)
        val vm = form(id)
        assertEquals("EUR" to "CHF", vm.uiState.value.rate?.let { it.leftCode to it.rightCode })
        vm.onAmountChange("200")
        vm.uiState.await { it.draft?.amountMinor == 20_000L }
        assertEquals(18_400L, vm.saveAndGet(id).accountAmountMinor)
    }

    @Test fun `kölcsön mozgásánál sem változik a számla összege`() = runBlocking {
        todayRate(0.95)
        val loans = LoanRepository(db)
        val loan = loans.save(LoanEntity(personName = "Anna", direction = LoanDirection.LENT, currencyCode = "CHF", startDate = today))
        loans.saveMovement(
            loan,
            LoanRepository.MovementDraft(
                increase = true, amountMinor = 10_000, accountId = euro, date = today, note = "", currencyCode = "CHF",
                accountAmountMinor = 9_200, rateToAccount = 0.92, loanAmountMinor = 10_000,
            ),
            null,
        )
        val id = rows(euro).single().id
        val vm = LoanMovementViewModel(loan, true, id, loans, accounts, currencies).let { it.watched(it.uiState) }
        vm.uiState.await { it.draft != null }
        vm.onNote("javítva")
        vm.uiState.await { it.draft?.note == "javítva" }
        vm.save()
        vm.uiState.await { it.isDone }
        assertEquals(9_200L, transactions.get(id)?.accountAmountMinor)
    }
}
