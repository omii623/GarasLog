package io.github.omii623.garaslog.ui.reports

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.CategoryEntity
import io.github.omii623.garaslog.data.local.entity.SubcategoryEntity
import io.github.omii623.garaslog.data.local.entity.TransactionEntity
import io.github.omii623.garaslog.data.repository.ReportRepository
import io.github.omii623.garaslog.data.settings.SettingsRepository
import io.github.omii623.garaslog.domain.model.CategoryType
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.ui.reconcile.ReconcileTestBase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Törölt (archivált) kategória a kimutatásban: a neve, a színe és az alkategóriái is megmaradnak (#34). */
@RunWith(AndroidJUnit4::class)
class ReportsArchivedCategoryTest : ReconcileTestBase() {
    override val today: LocalDate = LocalDate.now()

    @Test fun `az archivált kategória neve és alkategóriái látszanak`() = runBlocking {
        val category = db.categoryDao().insert(CategoryEntity(name = "Régi kategória", type = CategoryType.EXPENSE, icon = "car", color = 0xFF123456))
        val sub = db.categoryDao().insertSubcategory(SubcategoryEntity(categoryId = category, name = "Régi alkategória"))
        db.transactionDao().insert(
            TransactionEntity(
                type = TransactionType.EXPENSE, date = today, amountMinor = 5_000, currencyCode = "HUF", accountId = cash,
                accountAmountMinor = 5_000, categoryId = category, subcategoryId = sub,
            ),
        )
        assertFalse(categories.deleteCategory(category)) // használatban van → csak archiválódik

        val settings = SettingsRepository(ApplicationProvider.getApplicationContext<Application>())
        val vm = ReportsViewModel(ReportRepository(db.transactionDao()), categories, currencies, settings).let { it.watched(it.uiState) }
        val slice = vm.uiState.await { it.slices.isNotEmpty() }.slices.single()
        assertEquals("Régi kategória" to 0xFF123456, slice.name to slice.color)
        assertTrue(slice.canDrill)

        vm.drillInto(category)
        val drilled = vm.uiState.await { s -> s.slices.singleOrNull()?.id == sub }
        assertEquals("Régi kategória", drilled.drillName)
        assertEquals("Régi alkategória", drilled.slices.single().name)
        assertFalse(drilled.slices.single().canDrill)
        // Új választáshoz nem kínáljuk fel az archivált kategóriát.
        assertFalse(drilled.categoryOptions.any { it.id == category })
    }
}
