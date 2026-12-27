package io.github.omii623.garaslog.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import io.github.omii623.garaslog.data.local.entity.BalanceCheckEntity
import io.github.omii623.garaslog.data.local.model.LastCheck
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Egyenleg-egyeztetések. */
@Dao
interface BalanceCheckDao {

    @Insert
    suspend fun insert(check: BalanceCheckEntity): Long

    @Query("SELECT * FROM balance_checks WHERE id = :id")
    suspend fun getById(id: Long): BalanceCheckEntity?

    /** Mikor volt a számla utoljára egyeztetve (null: még soha). */
    @Query("SELECT MAX(date) FROM balance_checks WHERE accountId = :accountId")
    fun observeLastDate(accountId: Long): Flow<LocalDate?>

    /** Számlánként a legutóbbi egyeztetés napja; a soha nem egyeztetett számla nincs benne. */
    @Query("SELECT accountId, MAX(date) AS lastDate FROM balance_checks GROUP BY accountId")
    fun observeLastDates(): Flow<List<LastCheck>>

    /** Az aktív számlák bármelyikének legutóbbi egyeztetése (null: még soha). */
    @Query("SELECT MAX(b.date) FROM balance_checks b JOIN accounts a ON a.id = b.accountId WHERE a.isArchived = 0")
    fun observeLastDateOfAny(): Flow<LocalDate?>

    /** Az egyeztetésekhez tartozó tételek törlése (átvezetésnél a cél oldal CASCADE-del megy vele). */
    @Query("DELETE FROM transactions WHERE balanceCheckId IN (:checkIds)")
    suspend fun deleteTransactionsOf(checkIds: List<Long>)

    @Query("DELETE FROM balance_checks WHERE id IN (:checkIds)")
    suspend fun deleteByIds(checkIds: List<Long>)

    @Query("DELETE FROM balance_checks WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: Long)
}
