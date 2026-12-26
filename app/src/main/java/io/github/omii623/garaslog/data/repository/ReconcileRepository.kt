package io.github.omii623.garaslog.data.repository

import androidx.room.withTransaction
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.BalanceCheckEntity
import io.github.omii623.garaslog.data.local.entity.ExchangeDetailEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.local.model.AccountWithBalance
import io.github.omii623.garaslog.domain.model.RateSource
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.reconcile.ReconcileCalculator
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import kotlin.math.absoluteValue

/**
 * Egyenleg-egyeztetés: a felhasználó beírja, mennyi van a számlán, a különbségből tételek lesznek.
 *
 * - Amit megmagyaráznak, az rendes bevétel, kiadás vagy átvezetés.
 * - A maradék **korrekció**: kategória nélküli bevétel / kiadás, amely az egyeztetésre hivatkozik.
 * - Minden művelet egyetlen adatbázis-tranzakció: vagy minden bekerül, vagy semmi.
 */
class ReconcileRepository(private val db: CashDatabase) {

    private val accountDao = db.accountDao()
    private val transactionDao = db.transactionDao()
    private val checkDao = db.balanceCheckDao()

    /** Egy megmagyarázott rész. Az összeg pozitív, az irányt a [kind] adja. */
    data class Item(
        val kind: SettleKind,
        val amountMinor: Long,
        val date: LocalDate,
        val categoryId: Long? = null,
        val subcategoryId: Long? = null,
        /** Átvezetésnél a másik számla (azonos pénznemű). */
        val otherAccountId: Long? = null,
        val note: String = "",
    ) {
        val effectMinor: Long get() = ReconcileCalculator.effect(kind, amountMinor)
    }

    /** Egy számla egyeztetése. Az [expectedMinor] az az egyenleg, amit a felhasználó a képernyőn látott. */
    data class Draft(
        val accountId: Long,
        val date: LocalDate,
        val expectedMinor: Long,
        val actualMinor: Long,
        val items: List<Item> = emptyList(),
    )

    sealed interface Result {
        data class Saved(val checkIds: List<Long>) : Result

        /** Az egyenleg közben megváltozott: semmi nem került be, a felhasználó nézze át újra. */
        data object BalanceChanged : Result
    }

    /** A számla egyenlege a [date] nap végén, a későbbi tételek nélkül. */
    fun observeAccount(id: Long, date: LocalDate): Flow<AccountWithBalance?> = accountDao.observeWithBalanceAsOf(id, date)

    fun observeActiveAccounts(date: LocalDate): Flow<List<AccountWithBalance>> = accountDao.observeActiveWithBalanceAsOf(date)

    /** Hány tétele van a számlának a [date] nap után. */
    fun observeCountAfter(id: Long, date: LocalDate): Flow<Int> = accountDao.observeCountAfter(id, date)

    fun observeLastDate(accountId: Long): Flow<LocalDate?> = checkDao.observeLastDate(accountId)

    /** Számlánként a legutóbbi egyeztetés napja. */
    fun observeLastDates(): Flow<Map<Long, LocalDate>> =
        checkDao.observeLastDates().map { checks -> checks.associate { it.accountId to it.lastDate } }

    /** Az aktív számlák bármelyikének legutóbbi egyeztetése. */
    fun observeLastDateOfAny(): Flow<LocalDate?> = checkDao.observeLastDateOfAny()

    /** Egy vagy több számla egyeztetése egyszerre. */
    suspend fun save(drafts: List<Draft>): Result = db.withTransaction {
        // Előbb minden számlát ellenőrzünk, csak utána írunk.
        if (drafts.any { accountDao.getBalanceAsOf(it.accountId, it.date) != it.expectedMinor }) return@withTransaction Result.BalanceChanged
        val ids = drafts.map { draft ->
            val account = checkNotNull(accountDao.getById(draft.accountId)) { "Nincs ilyen számla: ${draft.accountId}" }
            val checkId = checkDao.insert(
                BalanceCheckEntity(
                    accountId = account.id,
                    date = draft.date,
                    expectedMinor = draft.expectedMinor,
                    actualMinor = draft.actualMinor,
                ),
            )
            draft.items.forEach { insertItem(it, account, draft.date, checkId) }
            val difference = ReconcileCalculator.difference(draft.expectedMinor, draft.actualMinor)
            val rest = ReconcileCalculator.remaining(difference, draft.items.map { it.effectMinor })
            if (rest != 0L) transactionDao.insert(adjustment(account, draft.date, rest, checkId))
            checkId
        }
        // Biztosíték: rendezés után minden számlán pontosan a beírt összeg legyen; különben az egész visszagördül.
        drafts.forEach { check(accountDao.getBalanceAsOf(it.accountId, it.date) == it.actualMinor) { "Az egyeztetés nem jött ki" } }
        Result.Saved(ids)
    }

    /** Az egyeztetések visszavonása az összes hozzájuk tartozó tétellel együtt. */
    suspend fun undo(checkIds: List<Long>) = db.withTransaction {
        checkDao.deleteTransactionsOf(checkIds)
        checkDao.deleteByIds(checkIds)
    }

    /** A korrekció tétele, vagy null, ha nincs ilyen (törölték, vagy közben kategóriát kapott). */
    suspend fun getAdjustment(transactionId: Long): TransactionEntity? = transactionDao.getById(transactionId)?.takeIf { it.isAdjustment() }

    /**
     * Egy korábbi korrekció utólagos megmagyarázása: a tételek a korrekció helyére lépnek, a maradék korrekció marad.
     * A számla egyenlege nem változik.
     */
    suspend fun resolveAdjustment(transactionId: Long, shownMinor: Long, items: List<Item>): Result = db.withTransaction {
        val original = getAdjustment(transactionId)
        if (original == null || original.signedMinor() != shownMinor) return@withTransaction Result.BalanceChanged
        val account = checkNotNull(accountDao.getById(original.accountId)) { "Nincs ilyen számla: ${original.accountId}" }
        val checkId = checkNotNull(original.balanceCheckId)
        items.forEach { insertItem(it, account, original.date, checkId) }
        val rest = ReconcileCalculator.remaining(shownMinor, items.map { it.effectMinor })
        if (rest == 0L) {
            transactionDao.deleteById(original.id)
        } else {
            transactionDao.update(
                adjustment(account, original.date, rest, checkId).copy(id = original.id, note = original.note, createdAt = original.createdAt),
            )
        }
        Result.Saved(listOf(checkId))
    }

    private suspend fun insertItem(item: Item, account: AccountEntity, checkDate: LocalDate, checkId: Long) {
        require(item.amountMinor > 0) { "Az összeg legyen pozitív" }
        // Az egyeztetés napja utáni tétel nem magyarázná az aznapi eltérést.
        require(!item.date.isAfter(checkDate)) { "A tétel nem lehet későbbi az egyeztetésnél" }
        if (item.kind.isTransfer) insertTransfer(item, account, checkId) else insertIncomeOrExpense(item, account, checkId)
    }

    private suspend fun insertIncomeOrExpense(item: Item, account: AccountEntity, checkId: Long) {
        requireNotNull(item.categoryId) { "A tételhez kategória kell" }
        transactionDao.insert(
            TransactionEntity(
                type = if (item.kind == SettleKind.INCOME) TransactionType.INCOME else TransactionType.EXPENSE,
                date = item.date,
                amountMinor = item.amountMinor,
                currencyCode = account.currencyCode,
                accountId = account.id,
                accountAmountMinor = item.amountMinor,
                categoryId = item.categoryId,
                subcategoryId = item.subcategoryId,
                note = item.note.trim(),
                balanceCheckId = checkId,
            ),
        )
    }

    /** Átvezetés: váltás két azonos pénznemű saját számla között, 1-es árfolyammal. */
    private suspend fun insertTransfer(item: Item, account: AccountEntity, checkId: Long) {
        val other = checkNotNull(accountDao.getById(requireNotNull(item.otherAccountId) { "Hiányzik a másik számla" })) { "Nincs ilyen számla" }
        require(other.id != account.id && other.currencyCode == account.currencyCode) { "Csak azonos pénznemű, másik számlára lehet" }
        val (from, to) = if (item.kind == SettleKind.TRANSFER_OUT) account to other else other to account
        transactionDao.insertExchange(
            TransactionEntity(
                type = TransactionType.EXCHANGE,
                date = item.date,
                amountMinor = item.amountMinor,
                currencyCode = from.currencyCode,
                accountId = from.id,
                accountAmountMinor = item.amountMinor,
                note = item.note.trim(),
                balanceCheckId = checkId,
            ),
            ExchangeDetailEntity(
                transactionId = 0,
                targetAccountId = to.id,
                targetAmountMinor = item.amountMinor,
                targetCurrencyCode = to.currencyCode,
                rate = 1.0,
                rateSource = RateSource.API,
            ),
        )
    }

    private fun adjustment(account: AccountEntity, date: LocalDate, signedMinor: Long, checkId: Long) = TransactionEntity(
        type = if (signedMinor > 0) TransactionType.INCOME else TransactionType.EXPENSE,
        date = date,
        amountMinor = signedMinor.absoluteValue,
        currencyCode = account.currencyCode,
        accountId = account.id,
        accountAmountMinor = signedMinor.absoluteValue,
        balanceCheckId = checkId,
    )
}

/** Korrekció-e: egyeztetésből született, kategória nélküli bevétel / kiadás. */
internal fun TransactionEntity.isAdjustment(): Boolean = balanceCheckId != null && categoryId == null && type != TransactionType.EXCHANGE

/** Az összeg előjellel, a számla szemszögéből. */
internal fun TransactionEntity.signedMinor(): Long = if (type == TransactionType.INCOME) accountAmountMinor else -accountAmountMinor
