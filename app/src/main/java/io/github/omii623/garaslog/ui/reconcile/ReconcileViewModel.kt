package io.github.omii623.garaslog.ui.reconcile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.SubcategoryEntity
import io.github.omii623.garaslog.data.repository.AccountRepository
import io.github.omii623.garaslog.data.repository.CategoryRepository
import io.github.omii623.garaslog.data.repository.CurrencyRepository
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.data.repository.RecurringRepository
import io.github.omii623.garaslog.data.repository.TransactionRepository
import io.github.omii623.garaslog.data.repository.signedMinor
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.Currency
import io.github.omii623.garaslog.domain.money.AmountParser
import io.github.omii623.garaslog.domain.reconcile.ReconcileCalculator
import io.github.omii623.garaslog.domain.reconcile.SettleKind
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
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.absoluteValue

/**
 * Egy számla egyeztetése, vagy ([adjustmentId] megadásakor) egy korábbi korrekció utólagos megmagyarázása.
 * A két eset ugyanazt a rendező lépést használja; csak a mentés más.
 */
@Suppress("TooManyFunctions", "LongParameterList") // minden beviteli mezőnek és adatforrásnak saját bejárata van
class ReconcileViewModel(
    accountId: Long?,
    private val adjustmentId: Long?,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    currencyRepository: CurrencyRepository,
    recurringRepository: RecurringRepository,
    private val transactionRepository: TransactionRepository,
    private val reconcileRepository: ReconcileRepository,
    hideAmounts: Flow<Boolean>,
    private val today: LocalDate = LocalDate.now(),
) : ViewModel() {

    /** Amit a felhasználó beállított. */
    private data class Input(
        val accountId: Long? = null,
        val step: ReconcileStep = ReconcileStep.ENTER,
        val date: LocalDate,
        val amountText: String = "",
        /** Megmagyarázandó korrekció előjeles összege. */
        val adjustmentMinor: Long? = null,
        val items: List<ReconcileRepository.Item> = emptyList(),
        val sheet: SheetInput? = null,
        val revealed: Boolean = false,
        val isGone: Boolean = false,
        val isSaving: Boolean = false,
        val saveFailed: Boolean = false,
        val balanceChanged: Boolean = false,
    )

    private data class SheetInput(
        val kind: SettleKind,
        val amountText: String,
        val date: LocalDate,
        val categoryId: Long? = null,
        val subcategoryId: Long? = null,
        val otherAccountId: Long? = null,
        val note: String = "",
        val showErrors: Boolean = false,
    )

    /** A számla állapota az egyeztetés napján. */
    private data class AccountData(
        val date: LocalDate,
        val account: AccountEntity?,
        val expectedMinor: Long,
        val futureCount: Int,
        val lastCheck: LocalDate?,
        val pendingNames: List<String>,
    )

    private data class Lookups(
        val currencies: Map<String, Currency>,
        val categories: List<CategoryEntity>,
        val subcategories: List<SubcategoryEntity>,
        val accounts: List<AccountEntity>,
        val hideAmounts: Boolean,
    )

    private val input = MutableStateFlow(Input(accountId = accountId, date = today))

    private val _saved = MutableStateFlow<List<Long>?>(null)

    /** Sikeres mentés után az egyeztetések azonosítói (a visszavonáshoz); utólagos rendezésnél üres lista. */
    val saved: StateFlow<List<Long>?> = _saved

    init {
        require((accountId == null) != (adjustmentId == null)) { "Számla vagy korrekció kell, pontosan az egyik" }
        if (adjustmentId != null) viewModelScope.launch { loadAdjustment(adjustmentId) }
    }

    private suspend fun loadAdjustment(id: Long) {
        val tx = reconcileRepository.getAdjustment(id)
        input.update {
            if (tx == null) it.copy(isGone = true)
            else it.copy(accountId = tx.accountId, step = ReconcileStep.SETTLE, date = tx.date, adjustmentMinor = tx.signedMinor())
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val accountData: Flow<AccountData> = input
        .map { s -> s.accountId?.let { it to s.date } }
        .filterNotNull()
        .distinctUntilChanged()
        .flatMapLatest { (id, date) ->
            combine(
                reconcileRepository.observeAccount(id, date),
                reconcileRepository.observeCountAfter(id, date),
                reconcileRepository.observeLastDate(id),
                recurringRepository.observePending(),
            ) { account, future, last, pending ->
                AccountData(
                    date = date,
                    account = account?.account,
                    expectedMinor = account?.balanceMinor ?: 0,
                    futureCount = future,
                    lastCheck = last,
                    pendingNames = pending.filter { it.accountId == id && !it.effectiveDate.isAfter(date) }.map { it.ruleName },
                )
            }
        }

    private val lookups: Flow<Lookups> = combine(
        currencyRepository.observeCurrencies(),
        combine(CategoryType.entries.map { categoryRepository.observeCategories(it) }) { lists -> lists.flatMap { it } },
        combine(CategoryType.entries.map { categoryRepository.observeSubcategories(it) }) { lists -> lists.flatMap { it } },
        accountRepository.observeActive(),
        hideAmounts,
        ::Lookups,
    )

    /** Minden, amiből az állapot és a mentendő adat is készül. */
    private data class Snapshot(val input: Input, val data: AccountData, val lookups: Lookups, val account: AccountEntity, val currency: Currency) {
        val hidden: Boolean = lookups.hideAmounts && !input.revealed
        val actualMinor: Long? = ReconcileFormat.parseActual(input.amountText, currency, data.expectedMinor)
        val differenceMinor: Long? = input.adjustmentMinor ?: actualMinor?.let { ReconcileCalculator.difference(data.expectedMinor, it) }
        val remainingMinor: Long = ReconcileCalculator.remaining(differenceMinor ?: 0, input.items.map { it.effectMinor })
        val otherAccounts: List<AccountEntity> = lookups.accounts.filter { it.id != account.id && it.currencyCode == account.currencyCode }
    }

    private val snapshot: StateFlow<Snapshot?> = combine(input, accountData, lookups) { input, data, lookups ->
        val account = data.account ?: return@combine null
        val currency = lookups.currencies[account.currencyCode] ?: return@combine null
        Snapshot(input, data, lookups, account, currency)
    }.runningFold<Snapshot?, Snapshot?>(null) { previous, new ->
        when {
            new == null || previous == null -> new
            // Mentés közben az adatbázis már az új egyenleget adja: a képernyő a bezárásig a mentett állapotot mutassa.
            new.input.isSaving -> previous.copy(input = new.input)
            // Dátumváltás után a számla adatai egy pillanatig még az előző napéi.
            new.data.date != new.input.date -> previous
            else -> new
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** A számla közben eltűnt. */
    private val accountMissing: StateFlow<Boolean> = accountData.map { it.account == null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val uiState: StateFlow<ReconcileUiState> = combine(snapshot, input, accountMissing) { snapshot, input, missing ->
        when {
            input.isGone || missing -> ReconcileUiState(isLoading = false, isGone = true)
            snapshot == null -> ReconcileUiState(isResolving = adjustmentId != null)
            else -> build(snapshot)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReconcileUiState(isResolving = adjustmentId != null))

    // ------------------------------------------------------------------ beírás

    fun onAmountChange(text: String) = input.update { it.copy(amountText = text) }

    fun onToggleSign() = input.update { it.copy(amountText = ReconcileFormat.toggleSign(it.amountText)) }

    /** Jövőbeli nap nem egyeztethető. A már felvett tételek sem lehetnek későbbiek az új napnál. */
    fun onDateSelect(date: LocalDate) {
        val day = minOf(date, today)
        input.update { s -> s.copy(date = day, items = s.items.map { it.copy(date = minOf(it.date, day)) }) }
    }

    fun onToggleReveal() = input.update { it.copy(revealed = !it.revealed) }

    /** Tovább a rendezéshez; első alkalommal rögtön a tétel-lap nyílik, a teljes eltéréssel kitöltve. */
    fun onExplain() {
        if (snapshot.value?.differenceMinor == null) return
        val first = input.value.items.isEmpty()
        input.update { it.copy(step = ReconcileStep.SETTLE) }
        if (first) onOpenSheet()
    }

    /** Vissza a beíráshoz (a tételek megmaradnak). Hamis: nincs hova, a képernyő bezárható. */
    fun onBack(): Boolean {
        if (adjustmentId != null || input.value.step == ReconcileStep.ENTER) return false
        input.update { it.copy(step = ReconcileStep.ENTER) }
        return true
    }

    // ------------------------------------------------------------------ tétel-lap

    fun onOpenSheet() {
        val s = snapshot.value ?: return
        val rest = s.remainingMinor
        input.update {
            it.copy(
                sheet = SheetInput(
                    // Rejtett összegeknél az előre választott irány és a kitöltés is elárulná az eltérést.
                    kind = if (rest > 0 && !s.hidden) SettleKind.INCOME else SettleKind.EXPENSE,
                    amountText = if (rest == 0L || s.hidden) "" else AmountParser.toEditText(rest.absoluteValue, s.currency.decimals),
                    date = it.date,
                ),
            )
        }
    }

    fun onCloseSheet() = input.update { it.copy(sheet = null) }

    private fun updateSheet(change: (SheetInput) -> SheetInput) = input.update { it.copy(sheet = it.sheet?.let(change)) }

    fun onItemKind(kind: SettleKind) = updateSheet {
        if (kind == it.kind) it else it.copy(kind = kind, categoryId = null, subcategoryId = null, showErrors = false)
    }

    /** Az „Átvezetés” fül: az irányt a maradék előjele adja (rejtett összegeknél nem), de átállítható. */
    fun onItemTransfer() {
        if (input.value.sheet?.kind?.isTransfer != false) return
        val incoming = snapshot.value?.let { !it.hidden && it.remainingMinor > 0 } == true
        onItemKind(if (incoming) SettleKind.TRANSFER_IN else SettleKind.TRANSFER_OUT)
    }

    fun onItemAmount(text: String) = updateSheet { it.copy(amountText = text) }

    fun onItemCategory(id: Long) = updateSheet { it.copy(categoryId = id, subcategoryId = null) }

    fun onItemSubcategory(id: Long) = updateSheet { it.copy(subcategoryId = if (it.subcategoryId == id) null else id) }

    fun onItemOtherAccount(id: Long) = updateSheet { it.copy(otherAccountId = id) }

    fun onItemDate(date: LocalDate) = input.update { s -> s.copy(sheet = s.sheet?.copy(date = minOf(date, s.date))) }

    fun onItemNote(text: String) = updateSheet { it.copy(note = text) }

    fun onAddItem() {
        val s = snapshot.value ?: return
        val item = input.value.sheet?.toItem(s)
        if (item == null) updateSheet { it.copy(showErrors = true) }
        else input.update { it.copy(items = it.items + item, sheet = null) }
    }

    /** Null, ha valamelyik kötelező mező hiányzik vagy hibás. */
    private fun SheetInput.toItem(s: Snapshot): ReconcileRepository.Item? {
        val amount = parseAmount(s.currency) ?: return null
        val base = ReconcileRepository.Item(kind, amount, date, note = note.trim())
        return if (kind.isTransfer) otherAccountId(s)?.let { base.copy(otherAccountId = it) }
        else categoryId?.let { base.copy(categoryId = it, subcategoryId = subcategoryId) }
    }

    fun onRemoveItem(index: Int) = input.update { s -> s.copy(items = s.items.filterIndexed { i, _ -> i != index }) }

    private fun SheetInput.parseAmount(currency: Currency): Long? =
        AmountParser.parseAmount(amountText, currency.decimals)?.takeIf(ReconcileCalculator::isAcceptable)

    /** Egyetlen szóba jöhető számlánál nem kell választani. */
    private fun SheetInput.otherAccountId(s: Snapshot): Long? = otherAccountId ?: s.otherAccounts.singleOrNull()?.id

    // ------------------------------------------------------------------ mentés

    fun save() {
        val s = snapshot.value?.takeUnless { input.value.isSaving } ?: return
        val difference = s.differenceMinor ?: return // nincs érvényes összeg beírva
        launchSaving {
            if (adjustmentId != null) {
                reconcileRepository.resolveAdjustment(adjustmentId, difference, s.input.items)
            } else {
                val expected = s.data.expectedMinor
                reconcileRepository.save(
                    listOf(ReconcileRepository.Draft(s.account.id, s.input.date, expected, expected + difference, s.input.items)),
                )
            }
        }
    }

    private fun launchSaving(block: suspend () -> ReconcileRepository.Result) {
        input.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            // Hiba esetén ne omoljon össze, de ne is tűnjön sikeresnek: a beírt adatok megmaradnak.
            val result = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
                null
            }
            when (result) {
                is ReconcileRepository.Result.Saved -> _saved.value = if (adjustmentId == null) result.checkIds else emptyList()
                ReconcileRepository.Result.BalanceChanged -> {
                    input.update { it.copy(isSaving = false, balanceChanged = true) }
                    if (adjustmentId != null) loadAdjustment(adjustmentId)
                }
                null -> input.update { it.copy(isSaving = false, saveFailed = true) }
            }
        }
    }

    /** A korrekció törlése: a számla egyenlege visszaáll az egyeztetés előttire. */
    fun deleteAdjustment() {
        val id = adjustmentId ?: return
        if (input.value.isSaving) return
        input.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val ok = runCatching { transactionRepository.delete(id) }.isSuccess
            input.update { if (ok) it.copy(isGone = true) else it.copy(isSaving = false, saveFailed = true) }
        }
    }

    fun dismissMessage() = input.update { it.copy(saveFailed = false, balanceChanged = false) }

    // ------------------------------------------------------------------ állapot

    private fun build(s: Snapshot): ReconcileUiState {
        val difference = s.differenceMinor
        fun money(minor: Long, plus: Boolean = false) = ReconcileFormat.money(minor, s.currency, s.hidden, plus)
        return ReconcileUiState(
            isLoading = false,
            isResolving = adjustmentId != null,
            step = s.input.step,
            accountName = s.account.name,
            accountIcon = s.account.icon,
            accountColor = s.account.color,
            currencyCode = s.account.currencyCode,
            currencySymbol = s.currency.symbol,
            date = s.input.date,
            today = today,
            amountText = s.input.amountText,
            amountError = ReconcileFormat.isInvalid(s.input.amountText, s.currency, s.data.expectedMinor),
            canReveal = s.lookups.hideAmounts,
            amountsHidden = s.hidden,
            expectedText = money(s.data.expectedMinor),
            // A saját kezűleg beírt összeg rejtett módban is látszik, különben nem lehetne ellenőrizni.
            actualText = s.actualMinor?.let { ReconcileFormat.money(it, s.currency) },
            differenceText = difference?.let { money(it, plus = true) }.orEmpty(),
            direction = difference?.let { ReconcileFormat.direction(it, s.hidden) },
            pendingNames = s.data.pendingNames,
            futureCount = s.data.futureCount,
            laterCheck = s.data.lastCheck?.takeIf { it.isAfter(s.input.date) },
            items = s.input.items.map { it.toUi(s) },
            remainingText = money(s.remainingMinor, plus = true),
            remainingDirection = ReconcileFormat.direction(s.remainingMinor, s.hidden),
            progress = if (s.hidden) null else ReconcileCalculator.progress(difference ?: 0, s.remainingMinor),
            sheet = s.input.sheet?.toUi(s),
            isSaving = s.input.isSaving,
            saveFailed = s.input.saveFailed,
            balanceChanged = s.input.balanceChanged,
        )
    }

    private fun ReconcileRepository.Item.toUi(s: Snapshot): SettleItemUi {
        val category = s.lookups.categories.find { it.id == categoryId }
        val subcategory = s.lookups.subcategories.find { it.id == subcategoryId }
        val title = if (kind.isTransfer) s.otherAccounts.find { it.id == otherAccountId }?.name.orEmpty()
        else listOfNotNull(category?.name, subcategory?.name).joinToString(" · ")
        val amount = ReconcileFormat.money(effectMinor, s.currency, s.hidden, plus = true)
        return SettleItemUi(kind, title, category?.icon, category?.color, date, note, amount)
    }

    private fun SheetInput.toUi(s: Snapshot): ItemSheetUi {
        val type = if (kind.isIncoming) CategoryType.INCOME else CategoryType.EXPENSE
        val otherId = otherAccountId(s)
        return ItemSheetUi(
            kind = kind,
            amountText = amountText,
            currencySymbol = s.currency.symbol,
            amountError = showErrors && parseAmount(s.currency) == null,
            remainingText = ReconcileFormat.money(s.remainingMinor, s.currency, s.hidden, plus = true),
            categories = s.lookups.categories.filter { it.type == type }.map { CategoryOption(it.id, it.name, it.color, it.icon) },
            categoryId = categoryId,
            categoryError = showErrors && categoryId == null,
            subcategories = s.lookups.subcategories.filter { it.categoryId == categoryId }.map { SubcategoryOption(it.id, it.name) },
            subcategoryId = subcategoryId,
            otherAccounts = s.otherAccounts.map { AccountOption(it.id, it.name, it.currencyCode) },
            otherAccountId = otherId,
            otherAccountError = showErrors && otherId == null,
            date = date,
            maxDate = s.input.date,
            note = note,
        )
    }
}
