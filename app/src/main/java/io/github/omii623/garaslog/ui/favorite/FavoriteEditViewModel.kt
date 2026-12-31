package io.github.omii623.garaslog.ui.favorite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.entity.SubcategoryEntity
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.FavoriteRepository
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.AmountParser
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import io.github.omii623.garaslog.ui.transaction.SubcategoryOption
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FavoriteEditUiState(
    val isLoading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val type: TransactionType = TransactionType.EXPENSE,
    val categories: List<CategoryOption> = emptyList(),
    val selectedCategoryId: Long? = null,
    val subcategories: List<SubcategoryOption> = emptyList(),
    val selectedSubcategoryId: Long? = null,
    val accounts: List<AccountOption> = emptyList(),
    /** `null`: a gyors rögzítés alapszámlája. */
    val account: AccountOption? = null,
    val amountText: String = "",
    /** A kedvenc számlájának (vagy az alapszámlának) a pénzneme; `null`, ha nincs aktív számla. */
    val currency: Currency? = null,
    val nameError: Boolean = false,
    val categoryError: Boolean = false,
    val amountError: Boolean = false,
    val isDone: Boolean = false,
    /** A mentés vagy a törlés hibára futott (a képernyő nyitva marad, hibaüzenettel). */
    val saveFailed: Boolean = false,
)

/** Egy kedvenc felvétele vagy szerkesztése ([editId] = null → új). */
@OptIn(ExperimentalCoroutinesApi::class)
class FavoriteEditViewModel(
    private val editId: Long?,
    private val favorites: FavoriteRepository,
    accounts: AccountRepository,
    categories: CategoryRepository,
    currencies: CurrencyRepository,
    defaultAccountId: Flow<Long?>,
) : ViewModel() {

    private data class Input(
        val loaded: Boolean,
        val name: String = "",
        val type: TransactionType = TransactionType.EXPENSE,
        val categoryId: Long? = null,
        val subcategoryId: Long? = null,
        val accountId: Long? = null,
        val amountText: String = "",
        /** A tárolt összeg, amíg a felhasználó át nem írja: csak a saját pénznemében jelenhet meg. */
        val stored: StoredAmount? = null,
        val showErrors: Boolean = false,
        val isSaving: Boolean = false,
        val isDone: Boolean = false,
        val saveFailed: Boolean = false,
    )

    /** @param accountId a kedvenc számlája a betöltéskor */
    private data class StoredAmount(val minor: Long, val currencyCode: String, val accountId: Long?)

    private data class Data(
        val accounts: List<AccountEntity>,
        val currencies: Map<String, Currency>,
        val defaultAccountId: Long?,
        val categoryType: CategoryType,
        val categories: List<CategoryEntity>,
        val subcategories: List<SubcategoryEntity>,
    )

    private val input = MutableStateFlow(Input(loaded = editId == null))

    private val data: Flow<Data> = input.map { it.type.categoryType() }.distinctUntilChanged().flatMapLatest { type ->
        combine(
            accounts.observeActive(), currencies.observeCurrencies(), defaultAccountId,
            categories.observeCategories(type), categories.observeSubcategories(type),
        ) { active, byCode, default, cats, subs -> Data(active, byCode, default, type, cats, subs) }
    }

    val uiState: StateFlow<FavoriteEditUiState> = combine(input, data, ::buildState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FavoriteEditUiState(isNew = editId == null))

    init {
        if (editId != null) viewModelScope.launch {
            val favorite = favorites.get(editId)
            input.update { if (favorite == null) it.copy(isDone = true) else favorite.toInput() }
        }
    }

    private fun FavoriteEntity.toInput(): Input {
        val minor = amountMinor
        val code = currencyCode
        return Input(
            loaded = true, name = name, type = type, categoryId = categoryId, subcategoryId = subcategoryId, accountId = accountId,
            stored = if (minor == null || code == null) null else StoredAmount(minor, code, accountId),
        )
    }

    fun onName(text: String) = input.update { it.copy(name = text) }

    fun onType(type: TransactionType) = input.update { if (it.type == type) it else it.copy(type = type, categoryId = null, subcategoryId = null) }

    fun onCategory(id: Long) = input.update { if (it.categoryId == id) it else it.copy(categoryId = id, subcategoryId = null) }

    fun onSubcategory(id: Long) = input.update { it.copy(subcategoryId = id.takeIf { new -> new != it.subcategoryId }) }

    fun onAccount(id: Long?) = input.update { it.copy(accountId = id) }

    fun onAmount(text: String) = input.update { it.copy(amountText = text, stored = null) }

    fun save() {
        val state = uiState.value
        val current = input.value
        val category = state.selectedCategoryId
        val amount = state.parsedAmount()
        if (state.isLoading) return
        if (state.name.isBlank() || category == null || !state.hasValidAmount()) {
            input.update { it.copy(showErrors = true) }
            return
        }
        // Másik alapszámla vagy archivált számla miatt a tárolt összeg épp nem látszhat: amíg nem nyúltak hozzá, megmarad.
        val hidden = current.stored?.takeIf { amount == null && it.accountId == current.accountId }
        val favorite = FavoriteEntity(
            id = editId ?: 0,
            name = state.name.trim(),
            type = state.type,
            categoryId = category,
            subcategoryId = state.selectedSubcategoryId,
            // Az archivált számla nem látszik, de visszaállítható: csak a felhasználó cserélheti le.
            accountId = current.accountId,
            amountMinor = amount ?: hidden?.minor,
            currencyCode = if (amount != null) state.currency?.code else hidden?.currencyCode,
        )
        finishWith { favorites.save(favorite) }
    }

    fun delete() {
        if (editId != null) finishWith { favorites.delete(editId) }
    }

    fun dismissSaveError() = input.update { it.copy(saveFailed = false) }

    /** A kilépő képernyő gombjai még koppinthatók: a második koppintás ne vegyen fel még egyet. */
    private fun finishWith(action: suspend () -> Unit) {
        if (input.value.isSaving || input.value.isDone) return
        input.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val ok = runCatching { action() }.isSuccess
            input.update { it.copy(isSaving = false, isDone = ok, saveFailed = !ok) }
        }
    }

    private fun buildState(input: Input, data: Data): FavoriteEditUiState {
        // Típusváltás után egy pillanatig még az előző típus kategóriái vannak itt: azokat nem mutatjuk.
        val categories = if (data.categoryType == input.type.categoryType()) data.categories else emptyList()
        val account = data.accounts.firstOrNull { it.id == input.accountId }
        // Ugyanaz a sorrend, mint a gyors rögzítésnél: alapszámla, annak híján az első aktív.
        val used = account ?: data.accounts.firstOrNull { it.id == data.defaultAccountId } ?: data.accounts.firstOrNull()
        val currency = used?.let { data.currencies[it.currencyCode] }
        val category = categories.firstOrNull { it.id == input.categoryId }
        val subcategories = data.subcategories.filter { it.categoryId == category?.id }
        val state = FavoriteEditUiState(
            isLoading = !input.loaded,
            isNew = editId == null,
            name = input.name,
            type = input.type,
            categories = categories.map { CategoryOption(it.id, it.name, it.color, it.icon) },
            selectedCategoryId = category?.id,
            subcategories = subcategories.map { SubcategoryOption(it.id, it.name) },
            selectedSubcategoryId = input.subcategoryId?.takeIf { id -> subcategories.any { it.id == id } },
            accounts = data.accounts.map { it.toOption() },
            account = account?.toOption(),
            amountText = input.shownAmount(currency),
            currency = currency,
            nameError = input.showErrors && input.name.isBlank(),
            categoryError = input.showErrors && category == null,
            isDone = input.isDone,
            saveFailed = input.saveFailed,
        )
        return state.copy(amountError = input.showErrors && !state.hasValidAmount())
    }

    private fun Input.shownAmount(currency: Currency?): String = when {
        stored == null -> amountText
        currency != null && stored.currencyCode == currency.code -> AmountParser.toEditText(stored.minor, currency.decimals)
        else -> ""
    }

    private fun FavoriteEditUiState.parsedAmount(): Long? = currency?.let { AmountParser.parseAmount(amountText, it.decimals) }

    /** Összeg nélkül is teljes a kedvenc, de a beírt összegnek érvényesnek kell lennie. */
    private fun FavoriteEditUiState.hasValidAmount(): Boolean = amountText.isBlank() || parsedAmount() != null

    private fun AccountEntity.toOption() = AccountOption(id, name, currencyCode)

    private fun TransactionType.categoryType() = if (this == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
}
