package io.github.omii623.garaslog.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import io.github.omii623.garaslog.data.local.CashDatabase
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.CurrencyEntity
import io.github.omii623.garaslog.domain.model.CategoryType

/** Közös segédek a műszeres tesztekhez: memóriabeli adatbázis + alapadatok. */
object TestDb {
    val context: Context get() = ApplicationProvider.getApplicationContext()

    /** @param onQuery minden lefuttatott SQL és a paraméterei (a lekérdezési terv ellenőrzéséhez) */
    fun inMemory(onQuery: ((String, List<Any?>) -> Unit)? = null): CashDatabase =
        Room.inMemoryDatabaseBuilder(context, CashDatabase::class.java)
            .allowMainThreadQueries()
            .apply { if (onQuery != null) setQueryCallback(RoomDatabase.QueryCallback(onQuery)) { it.run() } }
            .build()

    /** Egy HUF pénznem, egy számla és egy kiadás kategória; visszaadja: (számla id, kategória id). */
    suspend fun seedBasics(db: CashDatabase): Pair<Long, Long> {
        db.currencyDao().insertAll(listOf(CurrencyEntity("HUF", "Forint", "Ft", 0)))
        val accountId = db.accountDao().insert(AccountEntity(name = "Pénztárca", currencyCode = "HUF", color = 0xFF000000, icon = "wallet"))
        val categoryId = db.categoryDao().insert(CategoryEntity(name = "Élelmiszer", type = CategoryType.EXPENSE, icon = "food", color = 0xFF00FF00))
        return accountId to categoryId
    }
}
