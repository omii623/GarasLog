package io.github.omii623.garaslog.ui.navigation

import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Az azonosítóval megnyitott tétel képernyőjét a tárolt tétel dönti el, nem a hívó. */
class OpenTransactionTest {
    private fun transaction(type: TransactionType) = TransactionEntity(
        id = 7, type = type, date = LocalDate.of(2026, 12, 29), amountMinor = 100, currencyCode = "HUF", accountId = 1, accountAmountMinor = 100,
        categoryId = 3,
    )

    @Test fun `bevétel és kiadás a saját típusával nyílik`() {
        assertEquals(Routes.transactionEdit(TransactionType.INCOME, 7), Routes.openTransaction(transaction(TransactionType.INCOME)))
        assertEquals(Routes.transactionEdit(TransactionType.EXPENSE, 7), Routes.openTransaction(transaction(TransactionType.EXPENSE)))
    }

    @Test fun `váltás a váltás képernyőjén nyílik`() =
        assertEquals(Routes.exchangeEdit(7), Routes.openTransaction(transaction(TransactionType.EXCHANGE)))

    @Test fun `kölcsön mozgásánál a kölcsön oldala nyílik`() =
        assertEquals(Routes.loanDetail(5), Routes.openTransaction(transaction(TransactionType.EXPENSE).copy(loanId = 5, categoryId = null)))

    @Test fun `egyeztetés korrekciójánál a rendezése nyílik`() =
        assertEquals(
            Routes.reconcileAdjustment(7),
            Routes.openTransaction(transaction(TransactionType.EXPENSE).copy(balanceCheckId = 2, categoryId = null)),
        )
}
