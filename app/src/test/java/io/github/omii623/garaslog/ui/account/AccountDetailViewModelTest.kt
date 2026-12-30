package io.github.omii623.garaslog.ui.account

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.ui.account.AccountDetailViewModel.Companion.PAGE_SIZE
import io.github.omii623.garaslog.ui.navigation.Routes
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** A számla oldalának betöltése részletekben. */
@RunWith(AndroidJUnit4::class)
class AccountDetailViewModelTest : ReconcileTestBase() {
    private val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Context>())

    private fun savedState() = SavedStateHandle(mapOf(Routes.ARG_ID to cash))

    private fun viewModel(savedState: SavedStateHandle = savedState()) =
        AccountDetailViewModel(savedState, accounts, currencies, transactions, settings, repository).let { it.watched(it.uiState) }

    private suspend fun insertExpenses(count: Int) = repeat(count) { expense(10, today.minusDays(it / 3L)) }

    @Test fun `részletekben tölt, de az egyenleg az összes tételből számolódik`() = runBlocking {
        insertExpenses(PAGE_SIZE * 2 + 50)
        val vm = viewModel()
        val first = vm.uiState.await { !it.isLoading }
        assertEquals(PAGE_SIZE, first.transactions.size)
        assertEquals("81\u00A0800\u00A0Ft", first.account?.balance)
        vm.loadMore()
        vm.uiState.await { it.transactions.size == PAGE_SIZE * 2 }
        vm.loadMore()
        val all = vm.uiState.await { it.transactions.size == PAGE_SIZE * 2 + 50 }.transactions
        assertEquals(all.size, all.distinctBy { it.id }.size)
        assertEquals(first.transactions, all.take(PAGE_SIZE))
        // Már minden látszik: a további kérés nem változtat semmin.
        vm.loadMore()
        assertEquals(all, vm.uiState.value.transactions)
    }

    @Test fun `új tétel azonnal megjelenik a lista elején`() = runBlocking {
        insertExpenses(PAGE_SIZE + 20)
        val vm = viewModel()
        val before = vm.uiState.await { !it.isLoading }.transactions
        val id = expense(10)
        val after = vm.uiState.await { it.transactions.first().id != before.first().id }.transactions
        assertEquals(listOf(id) + before.dropLast(1).map { it.id }, after.map { it.id })
    }

    @Test fun `a folyamat újraindulása után ugyanannyi tétel töltődik be`() = runBlocking {
        insertExpenses(PAGE_SIZE * 2 + 50)
        val savedState = savedState()
        val vm = viewModel(savedState)
        vm.uiState.await { !it.isLoading }
        vm.loadMore()
        vm.uiState.await { it.transactions.size == PAGE_SIZE * 2 }
        assertEquals(PAGE_SIZE * 2, viewModel(savedState).uiState.await { !it.isLoading }.transactions.size)
    }
}
