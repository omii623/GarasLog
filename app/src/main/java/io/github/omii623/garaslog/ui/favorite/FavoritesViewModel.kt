package io.github.omii623.garaslog.ui.favorite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.local.model.FavoriteItem
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.FavoriteRepository
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.ui.home.HomeViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FavoritesUiState(val isLoading: Boolean = true, val items: List<FavoriteUi> = emptyList())

data class FavoriteUi(
    val id: Long,
    val name: String,
    val type: TransactionType,
    val categoryIcon: String,
    val categoryColor: Long,
    /** Kategória, és ha van, alkategória és számla: „Élelmiszer · Kávézó · Készpénz”. */
    val details: String,
    val amountText: String?,
    /** Archivált kategóriával nem lehet rögzíteni, ezért a widgeten sem látszik. */
    val categoryArchived: Boolean = false,
)

class FavoritesViewModel(
    private val favorites: FavoriteRepository,
    currencies: CurrencyRepository,
    hideAmounts: Flow<Boolean>,
) : ViewModel() {

    val uiState: StateFlow<FavoritesUiState> = combine(favorites.observe(), currencies.observeCurrencies(), hideAmounts) { items, byCode, hidden ->
        FavoritesUiState(isLoading = false, items.map { it.toUi(byCode, hidden) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FavoritesUiState())

    fun move(id: Long, delta: Int) {
        val ids = uiState.value.items.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids.add(to, ids.removeAt(from))
        viewModelScope.launch { favorites.reorder(ids) }
    }

    private fun FavoriteItem.toUi(currencies: Map<String, Currency>, hidden: Boolean): FavoriteUi {
        val minor = favorite.amountMinor
        val currency = favorite.currencyCode?.let { currencies[it] }
        return FavoriteUi(
            id = favorite.id,
            name = favorite.name,
            type = favorite.type,
            categoryIcon = categoryIcon,
            categoryColor = categoryColor,
            details = listOfNotNull(categoryName, subcategoryName, accountName).joinToString(" · "),
            amountText = when {
                minor == null || currency == null -> null
                hidden -> HomeViewModel.MASK
                favorite.type == TransactionType.INCOME -> MoneyFormatter.format(minor, currency, showPlusSign = true)
                else -> MoneyFormatter.format(-minor, currency)
            },
            categoryArchived = categoryArchived,
        )
    }
}
