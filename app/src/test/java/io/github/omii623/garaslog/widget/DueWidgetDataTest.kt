package io.github.omii623.garaslog.widget

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.RecurringRuleEntity
import io.github.omii623.garaslog.data.local.model.PendingItem
import io.github.omii623.garaslog.domain.model.BankLoanKind
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.recurring.DueItem
import io.github.omii623.garaslog.domain.recurring.DueOverview
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Az Esedékes tételek widget adata a tárolt szabályokból és függő tételekből. */
@RunWith(AndroidJUnit4::class)
class DueWidgetDataTest : ReconcileTestBase() {
    private val large = WidgetFrame(1, WidgetSize(320, 260), showAmounts = true)

    private suspend fun rule(name: String, start: LocalDate, type: TransactionType = TransactionType.EXPENSE) = recurring.saveRule(
        RecurringRuleEntity(
            name = name, type = type, amountMinor = 150_000, currencyCode = "HUF", accountId = bank,
            categoryId = if (type == TransactionType.INCOME) salary else food, frequency = RecurrenceFrequency.MONTHLY, startDate = start, nextDueDate = start,
        ),
        today,
    )

    private suspend fun renderer() =
        DueWidgetContent.renderer(recurring.observePending().first(), recurring.observeRules().first(), currencies.observeCurrencies().first(), today)

    private fun line(name: String, icon: String, label: String, amount: String, isIncome: Boolean = false) = DueLine(name, icon, 0, label, amount, isIncome)

    @Test fun `a várók, az elhalasztott és a szabályok következő alkalma`() = runBlocking {
        rule("Lakbér", today)
        rule("Fizetés", today.plusDays(5), TransactionType.INCOME)
        val rent = line("Lakbér", "food", "Élelmiszer", "−150\u00A0000\u00A0Ft")
        val pay = line("Fizetés", "work", "Fizetés", "+150\u00A0000\u00A0Ft", isIncome = true)
        val later = listOf(DueItem(today.plusDays(5), pay), DueItem(today.plusMonths(1), rent))
        assertEquals(DueRenderer(DueOverview(1, 1, listOf(DueItem(today, rent)) + later), today), renderer())

        recurring.postpone(recurring.observePending().first().single().id, today.plusDays(2))
        assertEquals(DueRenderer(DueOverview(0, 2, listOf(DueItem(today.plusDays(2), rent)) + later), today), renderer())
    }

    @Test fun `a banki hitel részlete a hitel jelével látszik`() {
        val item = PendingItem(
            id = 1, ruleId = 1, dueDate = today, postponedTo = null, ruleName = "Lakáshitel", type = TransactionType.EXPENSE, amountMinor = 100,
            currencyCode = "HUF", accountId = 1, accountName = "Bank", categoryName = null, categoryColor = null, categoryIcon = null, subcategoryName = null,
            bankLoanId = 1, bankLoanName = "Lakáshitel", bankLoanKind = BankLoanKind.MORTGAGE, bankLoanColor = 5L,
        )
        fun line(pending: PendingItem) = DueLine("Lakáshitel", pending.bankLoanIcon ?: "home", 5L, "Lakáshitel", "100 HUF", false)
        listOf(item, item.copy(bankLoanIcon = "bank")).forEach {
            // Ismeretlen pénznemnél a kód látszik, mint az Ismétlődő tételek oldalon.
            val expected = DueRenderer(DueOverview(1, 0, listOf(DueItem(today, line(it)))), today)
            assertEquals(expected, DueWidgetContent.renderer(listOf(it), emptyList(), emptyMap(), today))
        }
    }

    @Test fun `valódi adatból is kirajzolható`() = runBlocking {
        rule("Lakbér", today)
        val context = ApplicationProvider.getApplicationContext<Application>()
        val texts = renderer().views(context, large).allTexts(context)
        assertTrue("$texts", texts.containsAll(listOf("Lakbér", "−150\u00A0000\u00A0Ft")))
    }
}
