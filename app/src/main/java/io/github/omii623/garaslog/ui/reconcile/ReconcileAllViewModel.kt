package io.github.omii623.garaslog.ui.reconcile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.model.AccountWithBalance
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.reconcile.ReconcileCalculator
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.absoluteValue

data class ReconcileAllUiState(
    val isLoading: Boolean = true,
    val step: ReconcileStep = ReconcileStep.ENTER,
    val date: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val canReveal: Boolean = false,
    val amountsHidden: Boolean = false,
    val rows: List<ReconcileAllRowUi> = emptyList(),
    /** A hiányok közös kategóriája; null: korrekció. */
    val common: CategoryOption? = null,
    val picker: CategoryPickerUi? = null,
    /** Van hiány / többlet a kitöltött számlák között. */
    val hasShortfall: Boolean = false,
    val hasSurplus: Boolean = false,
    /** Van menthető számla, és egyik mező sem hibás. Kitölteni nem kötelező: az üres mező változatlan egyenleget jelent. */
    val canContinue: Boolean = false,
    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val balanceChanged: Boolean = false,
) {
    val filled: List<ReconcileAllRowUi> get() = rows.filter { it.direction != null }
    val differing: Int get() = rows.count { it.direction != null && it.direction != DiffDirection.MATCH }
}

data class ReconcileAllRowUi(
    val accountId: Long,
    val name: String,
    val icon: String,
    val color: Long,
    val currencySymbol: String,
    val amountText: String,
    val amountError: Boolean,
    val expectedText: String,
    val actualText: String,
    val differenceText: String,
    /** Null: üres (változatlan) vagy hibás mező. */
    val direction: DiffDirection?,
    /** Hova kerül az eltérés; null: korrekció. */
    val target: CategoryOption?,
    /** Van a választott napnál későbbi egyeztetés, és az akkori egyenleg is elmozdul. */
    val laterCheck: LocalDate? = null,
)

/** Kategóriaválasztó lap: egy számlához ([accountId]) vagy az összes hiányhoz (null). */
data class CategoryPickerUi(val accountId: Long?, val isIncome: Boolean, val categories: List<CategoryOption>, val selectedId: Long?)

/** Több számla egyeztetése egyszerre (pl. nyaralás után): amelyik mező üres marad, annak az egyenlege változatlan, vagyis egyezik. */
@Suppress("TooManyFunctions") // minden beviteli mezőnek saját bejárata van
class ReconcileAllViewModel(
    categoryRepository: CategoryRepository,
    currencyRepository: CurrencyRepository,
    private val reconcileRepository: ReconcileRepository,
    hideAmounts: Flow<Boolean>,
    private val today: LocalDate = LocalDate.now(),
) : ViewModel() {

    private data class Input(
        val step: ReconcileStep = ReconcileStep.ENTER,
        val date: LocalDate,
        val amounts: Map<Long, String> = emptyMap(),
        val commonCategoryId: Long? = null,
        /** Számlánként eltérő cél (érték: kategória, null: korrekció). */
        val overrides: Map<Long, Long?> = emptyMap(),
        val picker: Picker? = null,
        val revealed: Boolean = false,
        val isSaving: Boolean = false,
        val saveFailed: Boolean = false,
        val balanceChanged: Boolean = false,
    )

    private data class Picker(val accountId: Long?)

    private class Row(
        val source: AccountWithBalance,
        val currency: Currency,
        val text: String,
        val actualMinor: Long?,
        val target: CategoryEntity?,
        val lastCheck: LocalDate?,
    ) {
        val id: Long get() = source.account.id
        val differenceMinor: Long? = actualMinor?.let { ReconcileCalculator.difference(source.balanceMinor, it) }

        /** A mentendő tényleges egyenleg: az üres mező a nyilvántartottat jelenti. Null: hibás mező vagy kezelhetetlenül nagy egyenleg. */
        val savedMinor: Long? =
            actualMinor ?: source.balanceMinor.takeIf { ReconcileFormat.isBlank(text) && ReconcileCalculator.isComparable(it) }
    }

    /** A számlák állapota a [date] nap végén, és hogy melyiket mikor egyeztették utoljára. */
    private data class Balances(val date: LocalDate, val accounts: List<AccountWithBalance>, val lastChecks: Map<Long, LocalDate>)

    private data class Snapshot(
        val input: Input,
        /** Melyik nap végi egyenlegek vannak a [rows]-ban. */
        val date: LocalDate,
        val rows: List<Row>,
        val categories: List<CategoryEntity>,
        val hideAmounts: Boolean,
    )

    private val input = MutableStateFlow(Input(date = today))

    private val _saved = MutableStateFlow<List<Long>?>(null)

    /** Sikeres mentés után az egyeztetések azonosítói (a visszavonáshoz). */
    val saved: StateFlow<List<Long>?> = _saved

    @OptIn(ExperimentalCoroutinesApi::class)
    private val balances: Flow<Balances> = input.map { it.date }.distinctUntilChanged().flatMapLatest { date ->
        combine(reconcileRepository.observeActiveAccounts(date), reconcileRepository.observeLastDates()) { accounts, checks ->
            Balances(date, accounts, checks)
        }
    }

    private val snapshot: StateFlow<Snapshot?> = combine(
        input,
        balances,
        currencyRepository.observeCurrencies(),
        combine(CategoryType.entries.map { categoryRepository.observeCategories(it) }) { lists -> lists.flatMap { it } },
        hideAmounts,
    ) { input, (date, accounts, lastChecks), currencies, categories, hide ->
        val rows = accounts.mapNotNull { a -> currencies[a.account.currencyCode]?.let { row(a, it, input, categories, lastChecks[a.account.id]) } }
        Snapshot(input, date, rows, categories, hide)
    }.runningFold<Snapshot, Snapshot?>(null) { previous, new ->
        when {
            previous == null -> new
            // Mentés közben az adatbázis már az új egyenleget adja: a képernyő a bezárásig a mentett állapotot mutassa.
            new.input.isSaving -> previous.copy(input = new.input)
            // Dátumváltás után az egyenlegek egy pillanatig még az előző napéi.
            new.date != new.input.date -> previous
            else -> new
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val uiState: StateFlow<ReconcileAllUiState> = snapshot.map { it?.let(::build) ?: ReconcileAllUiState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReconcileAllUiState())

    private fun row(
        source: AccountWithBalance,
        currency: Currency,
        input: Input,
        categories: List<CategoryEntity>,
        lastCheck: LocalDate?,
    ): Row {
        val id = source.account.id
        val text = input.amounts[id].orEmpty()
        val actual = ReconcileFormat.parseActual(text, currency, source.balanceMinor)
        val isIncome = actual != null && actual > source.balanceMinor
        val type = if (isIncome) CategoryType.INCOME else CategoryType.EXPENSE
        val common = input.commonCategoryId.takeUnless { isIncome }
        val override = categories.find { it.id == input.overrides[id] }
        // Ha az összeg átírása után az eltérés iránya megfordult, a korábban választott kategória már nem illik rá.
        val targetId = if (id in input.overrides && (override == null || override.type == type)) override?.id else common
        return Row(source, currency, text, actual, categories.find { it.id == targetId }, lastCheck)
    }

    // ------------------------------------------------------------------ műveletek

    fun onAmountChange(accountId: Long, text: String) = input.update { it.copy(amounts = it.amounts + (accountId to text)) }

    fun onToggleSign(accountId: Long) =
        input.update { it.copy(amounts = it.amounts + (accountId to ReconcileFormat.toggleSign(it.amounts[accountId].orEmpty()))) }

    fun onDateSelect(date: LocalDate) = input.update { it.copy(date = minOf(date, today)) }

    fun onToggleReveal() = input.update { it.copy(revealed = !it.revealed) }

    /** Tovább a rendezéshez; ha minden egyezik, nincs mit rendezni, rögtön ment. */
    fun onContinue() {
        val state = uiState.value
        if (!state.canContinue) return
        if (state.differing == 0) save() else input.update { it.copy(step = ReconcileStep.SETTLE) }
    }

    /** Vissza a beíráshoz. Hamis: nincs hova, a képernyő bezárható. */
    fun onBack(): Boolean {
        if (input.value.step == ReconcileStep.ENTER) return false
        input.update { it.copy(step = ReconcileStep.ENTER) }
        return true
    }

    fun onOpenPicker(accountId: Long?) = input.update { it.copy(picker = Picker(accountId)) }

    fun onClosePicker() = input.update { it.copy(picker = null) }

    /** A nyitott lap választása; null: korrekció. */
    fun onPick(categoryId: Long?) = input.update { s ->
        val accountId = (s.picker ?: return@update s).accountId
        if (accountId != null) s.copy(picker = null, overrides = s.overrides + (accountId to categoryId))
        else s.withCommon(categoryId)
    }

    /** „Mindet ugyanoda”: a hiányok egyedi beállítását felülírja. */
    fun onCommon(categoryId: Long?) = input.update { it.withCommon(categoryId) }

    private fun Input.withCommon(categoryId: Long?): Input {
        val surplus = snapshot.value?.rows.orEmpty().filter { (it.differenceMinor ?: 0) > 0 }.map { it.id }.toSet()
        return copy(picker = null, commonCategoryId = categoryId, overrides = overrides.filterKeys { it in surplus })
    }

    fun save() {
        val s = snapshot.value?.takeUnless { input.value.isSaving } ?: return
        val drafts = s.rows.mapNotNull { it.toDraft(s.input.date) }
        if (drafts.isEmpty()) return
        input.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            // Hiba esetén ne omoljon össze, de ne is tűnjön sikeresnek: a beírt adatok megmaradnak.
            val result = try {
                reconcileRepository.save(drafts)
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                null
            }
            when (result) {
                is ReconcileRepository.Result.Saved -> _saved.value = result.checkIds
                ReconcileRepository.Result.BalanceChanged ->
                    input.update { it.copy(isSaving = false, balanceChanged = true, step = ReconcileStep.ENTER) }
                null -> input.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    private fun Row.toDraft(date: LocalDate): ReconcileRepository.Draft? {
        val actual = savedMinor ?: return null
        val difference = differenceMinor ?: 0L
        val items = if (difference == 0L || target == null) emptyList()
        else listOf(
            ReconcileRepository.Item(
                kind = if (difference > 0) SettleKind.INCOME else SettleKind.EXPENSE,
                amountMinor = difference.absoluteValue,
                date = date,
                categoryId = target.id,
            ),
        )
        return ReconcileRepository.Draft(id, date, source.balanceMinor, actual, items)
    }

    fun dismissMessage() = input.update { it.copy(saveFailed = false, balanceChanged = false) }

    // ------------------------------------------------------------------ állapot

    private fun build(s: Snapshot): ReconcileAllUiState {
        val hidden = s.hideAmounts && !s.input.revealed
        val rows = s.rows.map { row ->
            val account = row.source.account
            ReconcileAllRowUi(
                accountId = account.id,
                name = account.name,
                icon = account.icon,
                color = account.color,
                currencySymbol = row.currency.symbol,
                amountText = row.text,
                amountError = ReconcileFormat.isInvalid(row.text, row.currency, row.source.balanceMinor),
                expectedText = ReconcileFormat.money(row.source.balanceMinor, row.currency, hidden),
                actualText = row.actualMinor?.let { ReconcileFormat.money(it, row.currency) }.orEmpty(),
                differenceText = row.differenceMinor?.let { ReconcileFormat.money(it, row.currency, hidden, plus = true) }.orEmpty(),
                direction = row.differenceMinor?.let { ReconcileFormat.direction(it, hidden) },
                target = row.target?.toOption(),
                // Ha nincs eltérés, nem készül tétel, így a későbbi egyenleg sem változik.
                laterCheck = row.lastCheck?.takeIf { it.isAfter(s.date) && (row.differenceMinor ?: 0L) != 0L },
            )
        }
        return ReconcileAllUiState(
            isLoading = false,
            step = s.input.step,
            date = s.input.date,
            today = today,
            canReveal = s.hideAmounts,
            amountsHidden = hidden,
            rows = rows,
            common = s.categories.find { it.id == s.input.commonCategoryId }?.toOption(),
            picker = s.input.picker?.let { picker(it, s) },
            hasShortfall = s.rows.any { (it.differenceMinor ?: 0) < 0 },
            hasSurplus = s.rows.any { (it.differenceMinor ?: 0) > 0 },
            canContinue = s.rows.any { it.savedMinor != null } && rows.none { it.amountError },
            isSaving = s.input.isSaving,
            saveFailed = s.input.saveFailed,
            balanceChanged = s.input.balanceChanged,
        )
    }

    private fun picker(picker: Picker, s: Snapshot): CategoryPickerUi {
        val row = s.rows.find { it.id == picker.accountId }
        val isIncome = (row?.differenceMinor ?: 0) > 0
        val type = if (isIncome) CategoryType.INCOME else CategoryType.EXPENSE
        return CategoryPickerUi(
            accountId = picker.accountId,
            isIncome = isIncome,
            categories = s.categories.filter { it.type == type }.map { it.toOption() },
            selectedId = if (picker.accountId == null) s.input.commonCategoryId else row?.target?.id,
        )
    }

    private fun CategoryEntity.toOption() = CategoryOption(id, name, color, icon)
}
