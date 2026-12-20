package io.github.omii623.garaslog.data.repository

import io.github.omii623.garaslog.data.local.dao.TransactionDao
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.report.ReportCalculator.Entry
import io.github.omii623.garaslog.domain.report.ReportCalculator.GroupAmount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** Kimutatások adatai (csak olvasás). A számítás a [io.github.omii623.garaslog.domain.report.ReportCalculator]-ban van. */
class ReportRepository(private val dao: TransactionDao) {

    fun observeByCategory(type: TransactionType, from: LocalDate, to: LocalDate): Flow<List<GroupAmount>> =
        dao.observeCategoryTotals(type.name, from, to).map { list -> list.map { GroupAmount(it.id, it.currencyCode, it.amountMinor) } }

    fun observeBySubcategory(categoryId: Long, type: TransactionType, from: LocalDate, to: LocalDate): Flow<List<GroupAmount>> =
        dao.observeSubcategoryTotals(categoryId, type.name, from, to).map { list ->
            list.map { GroupAmount(it.id, it.currencyCode, it.amountMinor) }
        }

    fun observeEntries(from: LocalDate, to: LocalDate): Flow<List<Entry>> =
        dao.observeAmountRows(from, to).map { list -> list.map { Entry(it.date, it.type, it.amountMinor, it.currencyCode) } }
}
