package io.github.omii623.garaslog.ui.home

import io.github.omii623.garaslog.ui.components.TransactionRowUi
import java.time.YearMonth

/** A főoldal teljes, már megformázott állapota – a Composable csak megjeleníti. */
data class HomeUiState(
    val isLoading: Boolean = true,
    val month: YearMonth = YearMonth.now(),
    val baseCurrencyCode: String = "",
    val totalBalance: String = "",
    /** Igaz, ha az összegek csillagozva vannak. */
    val amountsHidden: Boolean = false,
    /** Pl. ["820 000 Ft", "650 €"] – a hős kártya alsó sora. */
    val balancesByCurrency: List<String> = emptyList(),
    /** Pénznemek, amelyekhez nincs árfolyam, ezért kimaradtak az összesből. */
    val missingRates: Set<String> = emptySet(),
    val monthIncome: String = "",
    val monthExpense: String = "",
    val monthNet: String = "",
    val monthNetNegative: Boolean = false,
    val pendingCount: Int = 0,
    /** Van aktív számla, amit egyeztetni lehet. */
    val canReconcile: Boolean = false,
    /** Hány napja volt az utolsó egyeztetés (null: még soha). */
    val daysSinceCheck: Int? = null,
    val recent: List<TransactionRowUi> = emptyList(),
)
