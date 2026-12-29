package io.github.omii623.garaslog.data.repository

import io.github.omii623.garaslog.data.local.dao.TransactionDao
import io.github.omii623.garaslog.data.local.entity.ExchangeDetailEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.local.model.CategoryCurrencyTotal
import io.github.omii623.garaslog.data.local.model.TransactionListItem
import io.github.omii623.garaslog.data.local.model.TypeCurrencyTotal
import io.github.omii623.garaslog.domain.model.TransactionFilter
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.YearMonth

class TransactionRepository(private val transactionDao: TransactionDao) {

    fun observeRecent(limit: Int): Flow<List<TransactionListItem>> = transactionDao.observeRecent(limit)

    fun observeForAccount(accountId: Long): Flow<List<TransactionListItem>> = transactionDao.observeForAccount(accountId)

    fun observeMonthTotals(month: YearMonth): Flow<List<TypeCurrencyTotal>> =
        transactionDao.observeTotals(month.atDay(1), month.atEndOfMonth())

    fun observeMonthExpenseByCategory(month: YearMonth): Flow<List<CategoryCurrencyTotal>> =
        transactionDao.observeExpenseByCategory(month.atDay(1), month.atEndOfMonth())

    fun observeFiltered(filter: TransactionFilter): Flow<List<TransactionListItem>> =
        transactionDao.observeFiltered(
            from = filter.month.atDay(1),
            to = filter.month.atEndOfMonth(),
            types = (filter.type?.let(::listOf) ?: TransactionType.entries).map { it.name },
            accountId = filter.accountId,
            categoryId = filter.categoryId,
            query = escapeLike(filter.query.trim()),
        )

    /** A beírt `%` és `_` szó szerint értendő, nem helyettesítő karakterként. */
    private fun escapeLike(text: String) = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    suspend fun get(id: Long): TransactionEntity? = transactionDao.getById(id)

    suspend fun getExchangeDetail(transactionId: Long): ExchangeDetailEntity? = transactionDao.getExchangeDetail(transactionId)

    /** Tétel törlése (váltásnál a cél oldallal együtt). */
    suspend fun delete(id: Long) = transactionDao.deleteById(id)

    /**
     * Meglévő bevétel/kiadás módosítása. Az eredeti létrehozási idő és ismétlődő-szabály
     * hivatkozás megmarad (azokat az űrlap nem szerkeszti). A beolvasás és írás atomi.
     */
    suspend fun updateIncomeOrExpense(id: Long, edited: TransactionEntity) {
        require(edited.amountMinor > 0 && edited.accountAmountMinor > 0) { "Az összeg legyen pozitív" }
        transactionDao.updateIncomeOrExpenseKeepingMeta(id, edited)
    }

    /** Alkategória kijelölése, vagy ha már az van kijelölve, a törlése. Visszaadja a tétel új alkategóriáját. */
    suspend fun toggleSubcategory(id: Long, subcategoryId: Long): Long? {
        check(transactionDao.toggleSubcategory(id, subcategoryId) == 1) { "A tétel közben törlődött vagy más kategóriába került: $id" }
        return transactionDao.getById(id)?.subcategoryId
    }

    /** Meglévő váltás módosítása (forrás tétel + cél oldal), egy adatbázis-tranzakcióban. */
    suspend fun updateExchange(id: Long, transaction: TransactionEntity, detail: ExchangeDetailEntity) {
        validateExchange(transaction, detail)
        transactionDao.updateExchangeKeepingMeta(id, transaction, detail)
    }

    /** Bevétel vagy kiadás mentése (a váltásnak cél oldala is van → [saveExchange]). */
    suspend fun saveIncomeOrExpense(transaction: TransactionEntity): Long {
        require(transaction.type != TransactionType.EXCHANGE) { "Váltást nem ezzel kell menteni" }
        require(transaction.amountMinor > 0 && transaction.accountAmountMinor > 0) { "Az összeg legyen pozitív" }
        return transactionDao.insert(transaction)
    }

    /**
     * Pénzváltás mentése egy adatbázis-tranzakcióban: forrás tétel + cél oldal.
     * A díj a forrás tétel összegében van ([ExchangeDetailEntity.feeMinor] csak nyilvántartja).
     */
    suspend fun saveExchange(transaction: TransactionEntity, detail: ExchangeDetailEntity): Long {
        validateExchange(transaction, detail)
        return transactionDao.insertExchange(transaction, detail)
    }

    private fun validateExchange(transaction: TransactionEntity, detail: ExchangeDetailEntity) {
        require(transaction.type == TransactionType.EXCHANGE)
        require(transaction.amountMinor > 0 && detail.targetAmountMinor > 0) { "Az összeg legyen pozitív" }
        require(transaction.accountId != detail.targetAccountId) { "A két számla nem lehet ugyanaz" }
        require(detail.feeMinor in 0 until transaction.amountMinor) { "A díj nem lehet negatív vagy nagyobb az összegnél" }
    }
}
