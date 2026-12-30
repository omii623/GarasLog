package io.github.omii623.garaslog.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import io.github.omii623.garaslog.data.local.entity.ExchangeDetailEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.local.model.AmountRow
import io.github.omii623.garaslog.data.local.model.CategoryCurrencyTotal
import io.github.omii623.garaslog.data.local.model.GroupTotal
import io.github.omii623.garaslog.data.local.model.TransactionListItem
import io.github.omii623.garaslog.data.local.model.TypeCurrencyTotal
import io.github.omii623.garaslog.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Listaelem lekérdezés közös része ([TransactionListItem] mezői). */
private const val LIST_SELECT = """
        SELECT t.id, t.type, t.date, t.amountMinor, t.currencyCode, t.note,
               t.accountId, a.name AS accountName,
               t.accountAmountMinor, a.currencyCode AS accountCurrencyCode,
               c.name AS categoryName, c.color AS categoryColor, c.icon AS categoryIcon,
               s.name AS subcategoryName,
               e.targetAccountId, e.targetAmountMinor, e.targetCurrencyCode, e.rate AS exchangeRate,
               ta.name AS targetAccountName,
               t.loanId, l.personName AS loanName, l.direction AS loanDirection, t.loanOpening,
               l.color AS loanColor, l.icon AS loanIcon,
               t.bankLoanId, b.name AS bankLoanName, b.kind AS bankLoanKind, b.color AS bankLoanColor, b.icon AS bankLoanIcon,
               t.balanceCheckId
        FROM transactions t
        JOIN accounts a ON a.id = t.accountId
        LEFT JOIN categories c ON c.id = t.categoryId
        LEFT JOIN subcategories s ON s.id = t.subcategoryId
        LEFT JOIN exchange_details e ON e.transactionId = t.id
        LEFT JOIN accounts ta ON ta.id = e.targetAccountId
        LEFT JOIN loans l ON l.id = t.loanId
        LEFT JOIN bank_loans b ON b.id = t.bankLoanId
"""

@Dao
interface TransactionDao {

    @Query("$LIST_SELECT ORDER BY t.date DESC, t.id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionListItem>>

    /**
     * Egy számla legújabb [limit] tétele: saját tételei + a hozzá bejövő váltások.
     * A két forrás külön-külön, a saját indexéből adja a legújabbjait: egyetlen `OR` feltétellel egy ritkán használt
     * számlánál a teljes táblát végig kellene olvasni.
     */
    @Query(
        """
        $LIST_SELECT
        WHERE t.id IN (
            SELECT id FROM (
                SELECT own.id FROM transactions own
                WHERE own.accountId = :accountId
                ORDER BY own.date DESC, own.id DESC LIMIT :limit
            )
            UNION ALL
            SELECT id FROM (
                SELECT src.id FROM exchange_details inc JOIN transactions src ON src.id = inc.transactionId
                WHERE inc.targetAccountId = :accountId
                ORDER BY src.date DESC, src.id DESC LIMIT :limit
            )
        )
        ORDER BY t.date DESC, t.id DESC LIMIT :limit
        """
    )
    fun observeForAccount(accountId: Long, limit: Int): Flow<List<TransactionListItem>>

    /** Egy magánkölcsön mozgásai (kölcsön / törlesztés), legújabb elöl – a nyitó adatokból könyveltek nélkül. */
    @Query("$LIST_SELECT WHERE t.loanId = :loanId AND t.loanOpening IS NULL ORDER BY t.date DESC, t.id DESC")
    fun observeForLoan(loanId: Long): Flow<List<TransactionListItem>>

    /** A kölcsön nyitó adataiból könyvelt tételek (legfeljebb egy összeg és egy visszafizetett rész). */
    @Query("$LIST_SELECT WHERE t.loanId = :loanId AND t.loanOpening IS NOT NULL")
    fun observeLoanOpenings(loanId: Long): Flow<List<TransactionListItem>>

    @Query("SELECT * FROM transactions WHERE loanId = :loanId AND loanOpening IS NOT NULL")
    suspend fun getLoanOpenings(loanId: Long): List<TransactionEntity>

    /**
     * Tranzakciók lap: szűrt lista. A null / üres paraméter azt jelenti, hogy arra nincs szűrés.
     * A keresés a megjegyzésben, kategória-, alkategória- és számlanévben keres.
     * A [query] `%`, `_` és `\` karaktere elé `\` kell (a TransactionRepository teszi elé).
     * Számlaszűrésnél a hozzá bejövő váltások is benne vannak.
     */
    @Query(
        """
        $LIST_SELECT
        WHERE t.date BETWEEN :from AND :to
          AND t.type IN (:types)
          AND (:accountId IS NULL OR t.accountId = :accountId OR e.targetAccountId = :accountId)
          AND (:categoryId IS NULL OR t.categoryId = :categoryId)
          AND (:query = ''
               OR t.note LIKE '%' || :query || '%' ESCAPE '\'
               OR c.name LIKE '%' || :query || '%' ESCAPE '\'
               OR s.name LIKE '%' || :query || '%' ESCAPE '\'
               OR a.name LIKE '%' || :query || '%' ESCAPE '\'
               OR l.personName LIKE '%' || :query || '%' ESCAPE '\'
               OR b.name LIKE '%' || :query || '%' ESCAPE '\')
        ORDER BY t.date DESC, t.id DESC
        """
    )
    fun observeFiltered(
        from: LocalDate,
        to: LocalDate,
        types: List<String>,
        accountId: Long?,
        categoryId: Long?,
        query: String,
    ): Flow<List<TransactionListItem>>

    /**
     * Bevétel/kiadás összegek a [from]..[to] (zárt) intervallumban, a **számla pénznemében**
     * csoportosítva. Így a rögzítéskor használt (akár kézi) árfolyam számít, és idegen
     * pénznemű tételhez sem kell utólag árfolyam.
     */
    @Query(
        """
        SELECT t.type AS type, a.currencyCode AS currencyCode, SUM(t.accountAmountMinor) AS totalMinor
        FROM transactions t
        JOIN accounts a ON a.id = t.accountId
        WHERE t.type IN ('INCOME', 'EXPENSE') AND t.date BETWEEN :from AND :to
        GROUP BY t.type, a.currencyCode
        """
    )
    fun observeTotals(from: LocalDate, to: LocalDate): Flow<List<TypeCurrencyTotal>>

    /** Kiadások kategóriánként a számla pénznemében (költségkeret „elköltött” értékéhez). */
    @Query(
        """
        SELECT t.categoryId AS categoryId, a.currencyCode AS currencyCode, SUM(t.accountAmountMinor) AS totalMinor
        FROM transactions t
        JOIN accounts a ON a.id = t.accountId
        WHERE t.type = 'EXPENSE' AND t.categoryId IS NOT NULL AND t.date BETWEEN :from AND :to
        GROUP BY t.categoryId, a.currencyCode
        """
    )
    fun observeExpenseByCategory(from: LocalDate, to: LocalDate): Flow<List<CategoryCurrencyTotal>>

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    // ------------------------------------------------------------------ Kimutatások

    /**
     * Összeg kategóriánként (a számla pénznemében) egy típusra és időszakra.
     * A kategória nélküli kölcsöntételek külön csoportokba kerülnek: magánkölcsön-mozgások id = -1
     * (ReportCalculator.LOAN_GROUP_ID), banki hitel tételei id = -2 (ReportCalculator.BANK_LOAN_GROUP_ID),
     * az egyeztetések korrekciói id = -3 (ReportCalculator.ADJUSTMENT_GROUP_ID).
     */
    @Query(
        """
        SELECT CASE WHEN t.loanId IS NOT NULL THEN -1 WHEN t.bankLoanId IS NOT NULL THEN -2
                    WHEN t.categoryId IS NULL AND t.balanceCheckId IS NOT NULL THEN -3 ELSE t.categoryId END AS id,
               a.currencyCode AS currencyCode, SUM(t.accountAmountMinor) AS amountMinor
        FROM transactions t JOIN accounts a ON a.id = t.accountId
        WHERE t.type = :type AND t.date BETWEEN :from AND :to
        GROUP BY CASE WHEN t.loanId IS NOT NULL THEN -1 WHEN t.bankLoanId IS NOT NULL THEN -2
                      WHEN t.categoryId IS NULL AND t.balanceCheckId IS NOT NULL THEN -3 ELSE t.categoryId END, a.currencyCode
        """
    )
    fun observeCategoryTotals(type: String, from: LocalDate, to: LocalDate): Flow<List<GroupTotal>>

    /** Egy kategórián belül alkategóriánként (id = null: alkategória nélkül). */
    @Query(
        """
        SELECT t.subcategoryId AS id, a.currencyCode AS currencyCode, SUM(t.accountAmountMinor) AS amountMinor
        FROM transactions t JOIN accounts a ON a.id = t.accountId
        WHERE t.categoryId = :categoryId AND t.type = :type AND t.date BETWEEN :from AND :to
        GROUP BY t.subcategoryId, a.currencyCode
        """
    )
    fun observeSubcategoryTotals(categoryId: Long, type: String, from: LocalDate, to: LocalDate): Flow<List<GroupTotal>>

    /** Bevétel/kiadás tételek a havi oszlopdiagramhoz (a számla pénznemében). */
    @Query(
        """
        SELECT t.date AS date, t.type AS type, t.accountAmountMinor AS amountMinor, a.currencyCode AS currencyCode
        FROM transactions t JOIN accounts a ON a.id = t.accountId
        WHERE t.type IN ('INCOME', 'EXPENSE') AND t.date BETWEEN :from AND :to
        """
    )
    fun observeAmountRows(from: LocalDate, to: LocalDate): Flow<List<AmountRow>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM exchange_details WHERE transactionId = :transactionId")
    suspend fun getExchangeDetail(transactionId: Long): ExchangeDetailEntity?

    /** A váltás cél oldala CASCADE-del törlődik vele együtt. */
    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert
    suspend fun insertExchangeDetail(detail: ExchangeDetailEntity)

    @Update
    suspend fun updateExchangeDetail(detail: ExchangeDetailEntity)

    /** Meglévő váltás módosítása egy tranzakcióban. */
    @Transaction
    suspend fun updateExchange(transaction: TransactionEntity, detail: ExchangeDetailEntity) {
        update(transaction)
        updateExchangeDetail(detail.copy(transactionId = transaction.id))
    }

    /**
     * Meglévő bevétel/kiadás módosítása egy tranzakcióban: az eredeti beolvasása és a
     * felülírás atomi. A létrehozási idő, az ismétlődő-szabály, a banki hitel és az egyeztetés hivatkozása megmarad.
     */
    @Transaction
    suspend fun updateIncomeOrExpenseKeepingMeta(id: Long, edited: TransactionEntity) {
        val original = checkNotNull(getById(id)) { "Nincs ilyen tétel: $id" }
        require(original.type == edited.type) { "A tétel típusa nem változhat" }
        update(
            edited.copy(
                id = id,
                createdAt = original.createdAt,
                recurringRuleId = original.recurringRuleId,
                bankLoanId = original.bankLoanId,
                balanceCheckId = original.balanceCheckId,
            )
        )
    }

    /** Meglévő váltás módosítása egy tranzakcióban, az eredeti létrehozási idő és egyeztetés-hivatkozás megtartásával. */
    @Transaction
    suspend fun updateExchangeKeepingMeta(id: Long, transaction: TransactionEntity, detail: ExchangeDetailEntity) {
        val original = checkNotNull(getById(id)) { "Nincs ilyen tétel: $id" }
        require(original.type == TransactionType.EXCHANGE)
        updateExchange(transaction.copy(id = id, createdAt = original.createdAt, balanceCheckId = original.balanceCheckId), detail)
    }

    /** Váltás mentése egy tranzakcióban: forrás tétel (díjjal együtt) + cél oldal. */
    @Transaction
    suspend fun insertExchange(transaction: TransactionEntity, detail: ExchangeDetailEntity): Long {
        val id = insert(transaction)
        insertExchangeDetail(detail.copy(transactionId = id))
        return id
    }
}
