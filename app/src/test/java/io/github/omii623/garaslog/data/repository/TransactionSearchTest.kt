package io.github.omii623.garaslog.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.domain.model.TransactionFilter
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/** A keresőbe írt `%`, `_` és `\` is szó szerint értendő (#46). */
@RunWith(AndroidJUnit4::class)
class TransactionSearchTest : ReconcileTestBase() {
    private suspend fun add(note: String) = db.transactionDao().insert(
        TransactionEntity(
            type = TransactionType.EXPENSE, date = today, amountMinor = 100, currencyCode = "HUF", accountId = cash, accountAmountMinor = 100,
            categoryId = food, note = note,
        ),
    )

    private suspend fun search(text: String) =
        transactions.observeFiltered(TransactionFilter(month = YearMonth.from(today), query = text)).first().map { it.note }

    @Test fun `helyettesítő karakterek szó szerint`() = runBlocking {
        listOf("20% kedvezmény", "kenyér", "alma_körte", "c:\\mappa").forEach { add(it) }
        assertEquals(listOf("20% kedvezmény"), search("%"))
        assertEquals(listOf("alma_körte"), search("_"))
        assertEquals(listOf("c:\\mappa"), search("\\"))
        assertEquals(listOf("kenyér"), search("KENYÉ"))
        assertEquals(4, search("").size)
    }
}
