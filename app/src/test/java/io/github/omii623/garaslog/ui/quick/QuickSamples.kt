package io.github.omii623.garaslog.ui.quick

import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import io.github.omii623.garaslog.ui.transaction.SubcategoryOption

/** Rögzített állapotok a gyors rögzítés felületi és képernyőkép-tesztjeihez. */
object QuickSamples {
    private val accounts = listOf(AccountOption(1, "Készpénz", "HUF"), AccountOption(2, "Bankszámla", "HUF"))
    private val categories = listOf(
        CategoryOption(1, "Lakhatás", 0xFF5C6BC0, "home"),
        CategoryOption(2, "Számlák", 0xFFFFA726, "bills"),
        CategoryOption(3, "Élelmiszer", 0xFFEF5350, "food"),
        CategoryOption(4, "Közlekedés", 0xFF26A69A, "transport"),
        CategoryOption(5, "Szórakozás", 0xFFAB47BC, "fun"),
        CategoryOption(6, "Vásárlás", 0xFFFF7043, "shopping"),
        CategoryOption(7, "Hetedik", 0xFF9E9E9E, "other"),
    )
    val empty = QuickEntryUiState(
        type = TransactionType.EXPENSE, isLoading = false, amountText = "0 Ft", account = accounts[0], accounts = accounts, categories = categories,
    )
    val amount = empty.copy(amountText = "−2 490 Ft", hasAmount = true)
    val categoryFirst = empty.copy(amountText = "−890 Ft", hasAmount = true, selectedCategoryId = 3)
    val saved = amount.copy(
        saved = SavedQuickEntry(
            id = 42, type = TransactionType.EXPENSE, amountText = "−2 490 Ft", categoryName = "Élelmiszer", accountName = "Készpénz", date = null,
            subcategories = listOf("Bevásárlás", "Étterem", "Rendelés", "Reggeli").mapIndexed { i, name -> SubcategoryOption(11L + i, name) },
        ),
    )
}
