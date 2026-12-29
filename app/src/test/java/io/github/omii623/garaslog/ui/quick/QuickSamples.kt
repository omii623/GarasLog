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
        CategoryOption(7, "Egészségügy", 0xFFEC407A, "health"),
        CategoryOption(8, "Oktatás", 0xFF42A5F5, "school"),
        CategoryOption(9, "Biztosítás", 0xFF8D6E63, "insurance"),
        CategoryOption(10, "Utazás", 0xFF66BB6A, "flight"),
    )
    val empty = QuickEntryUiState(
        type = TransactionType.EXPENSE, isLoading = false, amountText = "0 Ft", account = accounts[0], accounts = accounts, categories = categories,
    )
    val amount = empty.copy(amountText = "−2 490 Ft", hasAmount = true)
    val rounded = empty.copy(amountText = "−1 234,5 Ft", hasAmount = true, roundedText = "1 235 Ft")
    val categoryFirst = empty.copy(amountText = "−890 Ft", hasAmount = true, selectedCategoryId = 3)
    val saved = amount.copy(
        saved = SavedQuickEntry(
            id = 42, type = TransactionType.EXPENSE, amountText = "−2 490 Ft", categoryName = "Élelmiszer", accountName = "Készpénz", date = null,
            subcategories = listOf("Bevásárlás", "Étterem", "Rendelés", "Reggeli").mapIndexed { i, name -> SubcategoryOption(11L + i, name) },
        ),
    )
    val income = empty.copy(
        type = TransactionType.INCOME,
        categories = listOf(
            CategoryOption(21, "Fizetés", 0xFF2E7D32, "work"),
            CategoryOption(22, "Mellékjövedelem", 0xFF388E3C, "side"),
            CategoryOption(23, "Egyéb bevétel", 0xFF66BB6A, "other"),
        ),
    )
}
