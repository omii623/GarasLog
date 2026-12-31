package io.github.omii623.garaslog.ui.quick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.entity.SubcategoryEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.settings.WidgetButton
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.money.MoneyFormatter
import io.github.omii623.garaslog.domain.quick.QuickAmount
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import io.github.omii623.garaslog.ui.transaction.SubcategoryOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class QuickEntryUiState(
    val type: TransactionType,
    val isLoading: Boolean = true,
    /** Nincs egyetlen aktív számla sem: nincs hova rögzíteni. */
    val noAccount: Boolean = false,
    /** Előjel és pénznemjel is benne van, pl. „−2 490 Ft”. */
    val amountText: String = "",
    val hasAmount: Boolean = false,
    val account: AccountOption? = null,
    val accounts: List<AccountOption> = emptyList(),
    /** `null`: a mai nap (a mentés pillanatában dől el). */
    val date: LocalDate? = null,
    val categories: List<CategoryOption> = emptyList(),
    val selectedCategoryId: Long? = null,
    /** A kijelölt kategória alkategóriái; kategória nélkül üres. */
    val subcategories: List<SubcategoryOption> = emptyList(),
    val selectedSubcategoryId: Long? = null,
    val isSaving: Boolean = false,
    /** A mentés vagy a visszavonás hibára futott. */
    val failed: Boolean = false,
    /** A Mentés gombra koppintva hiányzott valami; a következő módosításig látszik. */
    val missing: QuickMissing? = null,
    val saved: SavedQuickEntry? = null,
) {
    val canSave: Boolean get() = hasAmount && selectedCategoryId != null && !isSaving
}

/** Mi hiányzott a mentéshez. */
enum class QuickMissing { AMOUNT, CATEGORY, BOTH }

/** Az éppen felvett tétel: a „Mentve” kártya tartalma. */
data class SavedQuickEntry(
    val id: Long,
    val type: TransactionType,
    val amountText: String,
    val categoryName: String,
    val accountName: String,
    /** `null`: a mai nap. */
    val date: LocalDate?,
    val subcategoryName: String? = null,
)

/**
 * A gyors rögzítés kis ablaka. Új kiadást vagy bevételt vesz fel a számla pénznemében; egyenleget és korábbi tételt nem
 * olvas, ezért zárolt app mellett is használható (ha a felhasználó engedte, lásd [quickAccess]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickEntryViewModel(
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    currencyRepository: CurrencyRepository,
    private val transactionRepository: TransactionRepository,
    defaultAccountId: Flow<Long?>,
    widgetAccounts: Flow<Map<WidgetButton, Long>> = flowOf(emptyMap()),
    private val findFavorite: suspend (Long) -> FavoriteEntity? = { null },
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private data class Input(
        val type: TransactionType = TransactionType.EXPENSE,
        val amount: QuickAmount = QuickAmount(0),
        /** A kedvenc összege, amíg a felhasználó át nem írja; más pénznemű számlánál nem érvényes. */
        val favoriteAmount: FavoriteAmount? = null,
        /** Ennek a kedvencnek a betöltése még tart: addig üres űrlap se látsszon. */
        val loadingFavorite: Long? = null,
        /** Melyik widgetről nyílt; `null`: parancsikonról. */
        val widgetId: Int? = null,
        /** Az ablakban választott számla; `null`: a widget gombjáé, vagy ha ahhoz nincs, az alapszámla. */
        val accountId: Long? = null,
        val date: LocalDate? = null,
        val categoryId: Long? = null,
        val subcategoryId: Long? = null,
        val isSaving: Boolean = false,
        val failed: Boolean = false,
        val missing: QuickMissing? = null,
        val saved: SavedQuickEntry? = null,
    )

    private data class FavoriteAmount(val minor: Long, val currencyCode: String)

    private data class Data(
        val categoryType: CategoryType,
        val accounts: List<AccountEntity>,
        val currencies: Map<String, Currency>,
        val categories: List<CategoryEntity>,
        val subcategories: List<SubcategoryEntity>,
        val preferred: PreferredAccounts,
    ) {
        fun subcategoriesOf(categoryId: Long?) = subcategories.filter { it.categoryId == categoryId }.map { SubcategoryOption(it.id, it.name) }
    }

    private data class PreferredAccounts(val default: Long?, val widgets: Map<WidgetButton, Long>)

    private val input = MutableStateFlow(Input())

    private val data: Flow<Data> = input.map { it.type.categoryType() }.distinctUntilChanged().flatMapLatest { type ->
        combine(
            accountRepository.observeActive(),
            currencyRepository.observeCurrencies(),
            categoryRepository.observeCategories(type),
            categoryRepository.observeSubcategories(type),
            combine(defaultAccountId, widgetAccounts, ::PreferredAccounts),
        ) { accounts, currencies, categories, subcategories, preferred ->
            Data(type, accounts, currencies, categories, subcategories, preferred)
        }
    }

    /** Amit a képernyő mutat, és amiből a mentés dolgozik: így mindig az kerül a tételbe, ami látszik. */
    private data class Snapshot(val input: Input, val data: Data?)

    private val snapshot: StateFlow<Snapshot> = combine(input, data) { i, d -> Snapshot(i, d) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Snapshot(Input(), null))

    val uiState: StateFlow<QuickEntryUiState> = snapshot.map(::buildState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, QuickEntryUiState(TransactionType.EXPENSE))

    private var started = false

    /**
     * Új indítás a widgetről vagy a parancsikonról: tiszta lap a kért típussal.
     *
     * @param widgetId a widget, amelyről nyílt: a gombjához választott számlával indul
     * @param categoryId előre kiválasztott kategória (egy keret sora); ha időközben megszűnt, nincs kijelölve semmi
     * @param favoriteId egy kedvenc, amely kitölti az űrlapot; ami belőle már nem érvényes, üres marad
     * @param onlyIfNew az ablak létrejöttekor: forgatás után a beírtak maradnak, de ha a rendszer közben leállította az
     *   appot, ez egy új példány, és a típust újra meg kell kapnia
     */
    fun start(type: TransactionType, widgetId: Int? = null, categoryId: Long? = null, favoriteId: Long? = null, onlyIfNew: Boolean = false) {
        if (onlyIfNew && started) return
        require(type != TransactionType.EXCHANGE) { "A váltásnak külön képernyője van" }
        started = true
        // Futó mentésnél marad minden: az eredménye még a mostani laphoz tartozik.
        input.update { if (it.isSaving) it else Input(type = type, widgetId = widgetId, categoryId = categoryId, loadingFavorite = favoriteId) }
        if (favoriteId != null) viewModelScope.launch {
            val favorite = loadFavorite(favoriteId)
            // Ha közben újabb indítás jött, ez a kedvenc már nem kell.
            input.update { if (it.loadingFavorite == favoriteId) it.filledWith(favorite) else it }
        }
    }

    private suspend fun loadFavorite(id: Long): FavoriteEntity? = try {
        findFavorite(id)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
        // Adatbázishiba: a kitöltés kényelem, nélküle is lehet rögzíteni.
        null
    }

    /** Törölt kedvencnél üres űrlap marad. Az archivált kategóriát és számlát a megjelenítés és a mentés is kihagyja. */
    private fun Input.filledWith(favorite: FavoriteEntity?): Input {
        if (favorite == null || favorite.type == TransactionType.EXCHANGE) return copy(loadingFavorite = null)
        val minor = favorite.amountMinor
        val currency = favorite.currencyCode
        return Input(
            type = favorite.type,
            favoriteAmount = if (minor == null || currency == null) null else FavoriteAmount(minor, currency),
            accountId = favorite.accountId,
            categoryId = favorite.categoryId,
            subcategoryId = favorite.subcategoryId,
        )
    }

    fun onDigits(digits: String) = editAmount { it.digits(digits) }

    fun onComma() = editAmount(QuickAmount::comma)

    fun onBackspace() = editAmount(QuickAmount::backspace)

    fun onAccount(id: Long) = edit { it.copy(accountId = id) }

    fun onDate(date: LocalDate) = edit { it.copy(date = date.takeIf { d -> d != today() }) }

    /** Csak kijelöl: menteni mindig a Mentés gomb ment. */
    fun onCategory(id: Long) = edit { if (it.categoryId == id) it else it.copy(categoryId = id, subcategoryId = null) }

    fun onClearCategory() = edit { it.copy(categoryId = null, subcategoryId = null) }

    /** A Mentés gomb: ha nincs összeg vagy kategória, kiírja, mi hiányzik. */
    fun save() {
        val (_, data) = snapshot.value
        val current = input.value
        if (data == null || current.isLocked) return
        val draft = draft(current, data)
        if (draft == null) {
            input.update { it.copy(missing = missing(current, data), failed = false) }
            return
        }
        input.update { it.copy(isSaving = true, failed = false) }
        attempt {
            val id = transactionRepository.saveIncomeOrExpense(draft)
            input.update { it.copy(saved = savedUi(id, draft, current, data)) }
        }
    }

    /** Újra koppintva a kijelölt alkategóriára: kijelölés megszüntetése. */
    fun onSubcategory(id: Long) = edit { it.copy(subcategoryId = id.takeIf { new -> new != it.subcategoryId }) }

    /** A tétel törlődik, de minden kitöltve marad: egy elírás így egy mozdulattal javítható. */
    fun undo() {
        val current = input.value
        val saved = current.saved
        if (saved == null || current.isSaving) return
        input.update { it.copy(isSaving = true, failed = false) }
        attempt {
            transactionRepository.delete(saved.id)
            input.update { it.copy(saved = null) }
        }
    }

    private fun attempt(action: suspend () -> Unit) {
        viewModelScope.launch {
            val failed = try {
                action()
                false
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                // Adatbázishiba: ne omoljon össze, de ne is tűnjön sikeresnek. A beírt adatok megmaradnak.
                true
            }
            input.update { it.copy(isSaving = false, failed = failed) }
        }
    }

    /** Mentés közben és után az űrlap nem módosítható (a mentett kártya mögött sem). */
    private fun edit(change: (Input) -> Input) = input.update { if (it.isLocked) it else change(it).copy(failed = false, missing = null) }

    private val Input.isLocked: Boolean get() = isSaving || saved != null || loadingFavorite != null

    private fun editAmount(change: (QuickAmount) -> QuickAmount) {
        val data = snapshot.value.data ?: return
        edit { it.copy(amount = change(it.amountFor(data)), favoriteAmount = null) }
    }

    private fun Input.account(data: Data): AccountEntity? =
        listOf(accountId, widgetId?.let { data.preferred.widgets[WidgetButton(it, type)] }, data.preferred.default)
            .firstNotNullOfOrNull { wanted -> data.accounts.firstOrNull { it.id == wanted } }
            ?: data.accounts.firstOrNull()

    private fun Input.currency(data: Data): Currency? = account(data)?.let { data.currencies[it.currencyCode] }

    /**
     * Számlaváltás után a beírt összeg az új pénznem szerint kerekítve rögzül. A kedvenc összege viszont egy adott pénznemű
     * ár: más pénznemű számlánál üres, különben 890 Ft-ból 890 € lenne.
     */
    private fun Input.amountFor(data: Data): QuickAmount {
        val currency = currency(data)
        val decimals = currency?.decimals ?: 0
        return when {
            favoriteAmount == null -> if (amount.decimals == decimals) amount else amount.withDecimals(decimals)
            favoriteAmount.currencyCode == currency?.code -> QuickAmount.of(favoriteAmount.minor, decimals)
            else -> QuickAmount(decimals)
        }
    }

    private fun missing(input: Input, data: Data): QuickMissing? {
        val noAmount = input.amountFor(data).minor == null
        val noCategory = data.categories.none { it.id == input.categoryId }
        return when {
            noAmount && noCategory -> QuickMissing.BOTH
            noAmount -> QuickMissing.AMOUNT
            noCategory -> QuickMissing.CATEGORY
            else -> null
        }
    }

    private fun draft(input: Input, data: Data): TransactionEntity? {
        val account = input.account(data)
        val minor = input.amountFor(data).minor
        val category = data.categories.firstOrNull { it.id == input.categoryId }
        if (account == null || minor == null || category == null) return null
        return TransactionEntity(
            type = input.type,
            date = input.date ?: today(),
            amountMinor = minor,
            currencyCode = account.currencyCode,
            accountId = account.id,
            accountAmountMinor = minor,
            categoryId = category.id,
            subcategoryId = data.subcategoriesOf(category.id).firstOrNull { it.id == input.subcategoryId }?.id,
        )
    }

    private fun savedUi(id: Long, draft: TransactionEntity, input: Input, data: Data): SavedQuickEntry {
        val signed = if (draft.type == TransactionType.EXPENSE) -draft.amountMinor else draft.amountMinor
        return SavedQuickEntry(
            id = id,
            type = draft.type,
            amountText = MoneyFormatter.format(signed, data.currencies.getValue(draft.currencyCode), showPlusSign = true),
            categoryName = data.categories.first { it.id == draft.categoryId }.name,
            accountName = data.accounts.first { it.id == draft.accountId }.name,
            date = input.date,
            subcategoryName = data.subcategories.firstOrNull { it.id == draft.subcategoryId }?.name,
        )
    }

    private fun buildState(snapshot: Snapshot): QuickEntryUiState {
        val (input, data) = snapshot
        // Típusváltás után egy pillanatig még az előző típus kategóriái vannak itt: azokat nem mutatjuk.
        if (data == null || input.loadingFavorite != null || data.categoryType != input.type.categoryType()) return QuickEntryUiState(input.type)
        val account = input.account(data)
        val currency = input.currency(data)
        return if (account == null || currency == null) {
            QuickEntryUiState(input.type, isLoading = false, noAccount = true)
        } else {
            formState(input, data, account, currency)
        }
    }

    private fun formState(input: Input, data: Data, account: AccountEntity, currency: Currency): QuickEntryUiState {
        val amount = input.amountFor(data)
        val hasAmount = amount.minor != null
        val subcategories = data.subcategoriesOf(input.categoryId)
        val sign = when {
            !hasAmount -> ""
            input.type == TransactionType.EXPENSE -> "−"
            else -> "+"
        }
        return QuickEntryUiState(
            type = input.type,
            isLoading = false,
            amountText = "$sign${amount.display()}\u00A0${currency.symbol}",
            hasAmount = hasAmount,
            account = account.toOption(),
            accounts = data.accounts.map { it.toOption() },
            date = input.date,
            categories = data.categories.map { CategoryOption(it.id, it.name, it.color, it.icon) },
            selectedCategoryId = input.categoryId?.takeIf { id -> data.categories.any { it.id == id } },
            subcategories = subcategories,
            selectedSubcategoryId = input.subcategoryId?.takeIf { id -> subcategories.any { it.id == id } },
            isSaving = input.isSaving,
            failed = input.failed,
            missing = input.missing,
            saved = input.saved,
        )
    }

    private fun AccountEntity.toOption() = AccountOption(id, name, currencyCode)

    private fun TransactionType.categoryType() = if (this == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
}
