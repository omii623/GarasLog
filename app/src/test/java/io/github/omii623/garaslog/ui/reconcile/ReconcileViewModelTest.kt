package io.github.omii623.garaslog.ui.reconcile

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.local.entity.RecurringRuleEntity
import io.github.omii623.garaslog.data.repository.ReconcileRepository
import io.github.omii623.garaslog.domain.model.RecurrenceFrequency
import io.github.omii623.garaslog.domain.model.TransactionType
import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.ui.home.HomeViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ReconcileViewModelTest : ReconcileTestBase() {
    private val hide = MutableStateFlow(false)

    private fun single(accountId: Long? = cash, adjustmentId: Long? = null) = ReconcileViewModel(
        accountId, adjustmentId, accounts, categories, currencies, recurring, transactions, repository, hide, today,
    ).let { it.watched(it.uiState) }

    private fun all() = ReconcileAllViewModel(categories, currencies, repository, hide, today).let { it.watched(it.uiState) }

    @Test fun `az üres mező nem nulla, a nulla érvényes`() = runBlocking {
        val vm = single()
        assertNull(vm.uiState.await { !it.isLoading }.direction)
        vm.save() // üresen nem történik semmi
        vm.onToggleSign() // árva mínusz sem érték
        assertNull(vm.uiState.await { it.amountText == "−" }.direction)
        vm.onAmountChange("0")
        assertEquals("−84\u00A0300\u00A0Ft", vm.uiState.await { it.direction == DiffDirection.LESS }.differenceText)
        assertNull(repository.observeLastDate(cash).first())
    }

    @Test fun `előjelváltás és hibás összeg`() = runBlocking {
        val vm = single(euro)
        vm.onAmountChange("12,50")
        vm.onToggleSign()
        assertEquals("−12,50\u00A0€", vm.uiState.await { it.direction != null }.actualText)
        vm.onToggleSign()
        assertEquals("12,50", vm.uiState.await { it.actualText == "12,50\u00A0€" }.amountText)
        vm.onAmountChange("12,505")
        val state = vm.uiState.await { it.amountError }
        assertNull(state.direction)
    }

    @Test fun `korrekció rögzítése dupla koppintással is egyszer`() = runBlocking {
        val vm = single()
        vm.onAmountChange("71 850")
        vm.uiState.await { it.direction == DiffDirection.LESS }
        vm.save()
        vm.save()
        assertEquals(1, vm.saved.awaitSaved().size)
        assertEquals(71_850L, balance(cash))
        assertTrue(rows(cash).single().isAdjustment)
        // A bezárásig a mentett állapot látszik, nem villan át „egyezik”-re.
        assertEquals(DiffDirection.LESS, vm.uiState.value.direction)
    }

    @Test fun `felosztás kiadásra és átvezetésre, a maradék korrekció`() = runBlocking {
        val vm = single()
        vm.onAmountChange("71850")
        vm.uiState.await { it.direction != null }
        vm.onExplain()
        val sheet = checkNotNull(vm.uiState.await { it.sheet != null }.sheet)
        assertEquals("12450", sheet.amountText)
        assertEquals(SettleKind.EXPENSE, sheet.kind)
        vm.onAddItem()
        assertTrue(checkNotNull(vm.uiState.await { it.sheet?.categoryError == true }.sheet).amountError.not())
        vm.onItemCategory(food)
        vm.onItemAmount("6500")
        vm.onAddItem()
        assertEquals("−5\u00A0950\u00A0Ft", vm.uiState.await { it.items.size == 1 }.remainingText)
        vm.onOpenSheet()
        vm.onItemTransfer()
        vm.onItemAmount("1500")
        // Egyetlen másik forintos számla van: nem kell választani.
        assertEquals(bank, vm.uiState.await { it.sheet?.kind == SettleKind.TRANSFER_OUT }.sheet?.otherAccountId)
        vm.onAddItem()
        vm.uiState.await { it.items.size == 2 }
        assertTrue(vm.onBack())
        assertEquals(2, vm.uiState.await { it.step == ReconcileStep.ENTER }.items.size)
        assertFalse(vm.onBack())
        vm.save()
        vm.saved.awaitSaved()
        assertEquals(71_850L, balance(cash))
        assertEquals(613_980L, balance(bank))
        assertEquals(4_450L, rows(cash).single { it.isAdjustment }.amountMinor)
    }

    @Test fun `rejtett összegeknél sem az eltérés, sem a kitöltés nem árul el semmit`() = runBlocking {
        hide.value = true
        val vm = single()
        vm.onAmountChange("71850")
        val state = vm.uiState.await { it.direction != null }
        assertEquals(DiffDirection.HIDDEN, state.direction)
        assertEquals(HomeViewModel.MASK, state.expectedText)
        assertEquals(HomeViewModel.MASK, state.differenceText)
        assertEquals("71\u00A0850\u00A0Ft", state.actualText)
        vm.onExplain()
        assertEquals("", vm.uiState.await { it.sheet != null }.sheet?.amountText)
        vm.onToggleReveal()
        assertEquals("−12\u00A0450\u00A0Ft", vm.uiState.await { !it.amountsHidden }.differenceText)
    }

    @Test fun `jövőbeli nap nem választható, korábbi napnál a tétel dátuma is igazodik`() = runBlocking {
        val vm = single()
        vm.onDateSelect(today.plusDays(5))
        vm.onAmountChange("80000")
        assertEquals(today, vm.uiState.await { it.direction != null }.date)
        vm.onExplain()
        vm.onItemCategory(food)
        vm.onItemDate(today.plusDays(1))
        vm.onAddItem()
        assertEquals(today, vm.uiState.await { it.items.size == 1 }.items.single().date)
        vm.onDateSelect(today.minusDays(3))
        assertEquals(today.minusDays(3), vm.uiState.await { it.date != today }.items.single().date)
    }

    @Test fun `korrekció utólagos megmagyarázása és törlése`() = runBlocking {
        repository.save(listOf(ReconcileRepository.Draft(cash, today, 84_300, 71_850)))
        val id = rows(cash).single().id
        val vm = single(null, id)
        assertEquals("−12\u00A0450\u00A0Ft", vm.uiState.await { it.step == ReconcileStep.SETTLE }.differenceText)
        vm.onOpenSheet()
        vm.onItemAmount("10000")
        vm.onItemCategory(food)
        vm.onAddItem()
        vm.uiState.await { it.items.size == 1 }
        vm.save()
        assertEquals(emptyList<Long>(), vm.saved.awaitSaved())
        assertEquals(71_850L, balance(cash))
        val second = single(null, id)
        second.uiState.await { it.step == ReconcileStep.SETTLE }
        second.deleteAdjustment()
        second.uiState.await { it.isGone }
        assertEquals(74_300L, balance(cash))
        single(null, id).uiState.await { it.isGone }
        Unit
    }

    @Test fun `több számla - közös kategória, egyedi beállítás, üresen hagyott számla`() = runBlocking {
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, "71850")
        vm.onAmountChange(euro, "250,00")
        assertEquals(2, vm.uiState.await { it.canContinue && it.filled.size == 2 }.differing)
        vm.onContinue()
        vm.onCommon(food)
        var state = vm.uiState.await { it.step == ReconcileStep.SETTLE && it.common != null }
        // A közös (kiadási) kategória a többletre nem vonatkozik.
        assertEquals(listOf("Élelmiszer", null), state.filled.map { it.target?.name })
        vm.onOpenPicker(euro)
        assertEquals(listOf("Fizetés"), vm.uiState.await { it.picker != null }.picker?.categories?.map { it.name })
        vm.onPick(salary)
        state = vm.uiState.await { it.picker == null && it.filled.last().target != null }
        assertEquals(listOf("Élelmiszer", "Fizetés"), state.filled.map { it.target?.name })
        vm.save()
        val ids = vm.saved.awaitSaved()
        // Az üresen hagyott bankszámla is egyeztetettnek számít, tétel nélkül.
        assertEquals(3, ids.size)
        assertEquals(0, rows(bank).size)
        assertEquals(today, repository.observeLastDates().first()[bank])
        assertEquals(listOf(71_850L, 612_480L, 25_000L), listOf(cash, bank, euro).map { balance(it) })
        assertEquals(TransactionType.INCOME, rows(euro).single().type)
        val undo = ReconcileUndoViewModel(repository).watched()
        undo.undo(ReconcileUndoViewModel.Message(ids))
        withTimeout(TIMEOUT) { db.transactionDao().observeForAccount(cash, Int.MAX_VALUE).first { it.isEmpty() } }
        assertEquals(84_300L, balance(cash))
    }

    @Test fun `több számla - ha minden egyezik, rögtön ment, hibás mezővel nem enged tovább`() = runBlocking {
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, "84300")
        vm.onAmountChange(euro, "1,234")
        assertFalse(vm.uiState.await { s -> s.rows.any { it.amountError } }.canContinue)
        vm.onAmountChange(euro, "")
        vm.uiState.await { it.canContinue }
        vm.onContinue()
        assertEquals(3, vm.saved.awaitSaved().size)
        assertEquals(0, rows(cash).size)
    }

    @Test fun `több számla - kitöltés nélkül minden változatlan, és egyeztetettnek számít`() = runBlocking {
        val vm = all()
        val state = vm.uiState.await { it.rows.size == 3 }
        assertTrue(state.canContinue)
        assertEquals(0, state.filled.size)
        vm.onToggleSign(cash) // az árva előjel sem számít beírt összegnek
        vm.uiState.await { it.canContinue && it.rows.first().amountText == "−" }
        vm.onContinue()
        assertEquals(3, vm.saved.awaitSaved().size)
        assertEquals(listOf(84_300L, 612_480L, 24_000L), listOf(cash, bank, euro).map { balance(it) })
        assertEquals(0, listOf(cash, bank, euro).sumOf { rows(it).size })
        assertEquals(setOf(cash, bank, euro), repository.observeLastDates().first().keys)
    }

    @Test fun `jövőbeli tétel jelzése`() = runBlocking {
        expense(500, today.plusDays(7))
        val state = single().uiState.await { !it.isLoading }
        assertEquals(1, state.futureCount)
        assertEquals("84\u00A0300\u00A0Ft", state.expectedText)
    }

    // ------------------------------------------------------------------ hibaágak és jelzések

    @Test fun `ha közben változott az egyenleg, szól, és a friss értékkel újra lehet menteni`() = runBlocking {
        val vm = single()
        vm.onAmountChange("71850")
        vm.uiState.await { it.direction != null }
        // A képernyő még a régi egyenleget mutatja, amikor a mentés elindul (a figyelő szál csak utána ér oda).
        db.openHelper.writableDatabase.execSQL("UPDATE accounts SET initialBalanceMinor = 80000 WHERE id = $cash")
        vm.save()
        vm.uiState.await { it.balanceChanged && !it.isSaving }
        assertNull(vm.saved.value)
        assertEquals(0, rows(cash).size)
        vm.dismissMessage()
        db.invalidationTracker.refreshAsync()
        assertEquals("−8\u00A0150\u00A0Ft", vm.uiState.await { !it.balanceChanged && it.expectedText.startsWith("80") }.differenceText)
        vm.save()
        vm.saved.awaitSaved()
        assertEquals(71_850L, balance(cash))
    }

    @Test fun `sikertelen mentésnél a beírt adatok megmaradnak`() = runBlocking {
        val vm = single()
        vm.onAmountChange("71850")
        vm.uiState.await { it.direction != null }
        vm.onExplain()
        vm.onItemCategory(food)
        vm.onAddItem()
        vm.uiState.await { it.items.size == 1 }
        makeSavingFail()
        vm.save()
        val state = vm.uiState.await { it.saveFailed }
        assertEquals("71850", state.amountText)
        assertFalse(state.isSaving)
        assertEquals(84_300L, balance(cash))
        vm.dismissMessage()
        assertFalse(vm.uiState.await { !it.saveFailed }.balanceChanged)
    }

    @Test fun `tétel-lap - hibás összeg, alkategória, megjegyzés, bezárás és eltávolítás`() = runBlocking {
        val vm = single()
        vm.onAmountChange("71850")
        vm.uiState.await { it.direction != null }
        vm.onExplain()
        vm.onItemAmount("0")
        vm.onItemCategory(food)
        vm.onAddItem()
        assertTrue(vm.uiState.await { it.sheet?.amountError == true }.items.isEmpty())
        vm.onItemAmount("2450")
        vm.onItemSubcategory(market)
        assertEquals(market, vm.uiState.await { it.sheet?.subcategoryId != null }.sheet?.subcategoryId)
        vm.onItemSubcategory(market) // újra koppintva leveszi
        assertNull(vm.uiState.await { it.sheet?.subcategoryId == null }.sheet?.subcategoryId)
        vm.onItemSubcategory(market)
        vm.onItemNote("  szilveszter ")
        vm.onAddItem()
        val item = vm.uiState.await { it.items.size == 1 }.items.single()
        assertEquals("Élelmiszer · Piac", item.title)
        assertEquals("szilveszter", item.note)
        vm.onOpenSheet()
        vm.onItemKind(SettleKind.INCOME) // más irány: a kiadási kategória nem maradhat
        assertEquals(listOf("Fizetés"), vm.uiState.await { it.sheet?.kind == SettleKind.INCOME }.sheet?.categories?.map { it.name })
        vm.onCloseSheet()
        vm.uiState.await { it.sheet == null }
        vm.onRemoveItem(0)
        assertEquals(0f, vm.uiState.await { it.items.isEmpty() }.progress)
    }

    @Test fun `átvezetésnél több lehetséges számlából választani kell`() = runBlocking {
        val savings = account("Megtakarítás", "HUF", 0)
        val vm = single()
        vm.onAmountChange("90000")
        vm.uiState.await { it.direction == DiffDirection.MORE }
        vm.onExplain()
        vm.onItemTransfer()
        val sheet = checkNotNull(vm.uiState.await { it.sheet?.kind == SettleKind.TRANSFER_IN && it.sheet.otherAccounts.size == 2 }.sheet)
        assertNull(sheet.otherAccountId)
        vm.onItemTransfer() // már átvezetés: az irány marad
        vm.onAddItem()
        assertTrue(vm.uiState.await { it.sheet?.otherAccountError == true }.items.isEmpty())
        vm.onItemOtherAccount(savings)
        vm.onAddItem()
        val state = vm.uiState.await { it.items.size == 1 }
        assertEquals("Megtakarítás", state.items.single().title)
        assertEquals(DiffDirection.MATCH, state.remainingDirection)
        vm.save()
        vm.saved.awaitSaved()
        assertEquals(listOf(90_000L, -5_700L), listOf(balance(cash), balance(savings)))
        assertTrue(rows(cash).none { it.isAdjustment })
    }

    @Test fun `eurós számlának nincs másik azonos pénznemű párja, átvezetés nem választható`() = runBlocking {
        val vm = single(euro)
        vm.onAmountChange("100")
        vm.uiState.await { it.direction != null }
        vm.onExplain()
        assertEquals("140,00", vm.uiState.await { it.sheet != null }.sheet?.amountText)
        assertTrue(vm.uiState.value.sheet?.otherAccounts.orEmpty().isEmpty())
    }

    @Test fun `jóváhagyásra váró tételek közül csak a számla esedékes tételei látszanak, és a későbbi egyeztetés is`() = runBlocking {
        suspend fun rule(name: String, accountId: Long, due: LocalDate) = recurring.saveRule(
            RecurringRuleEntity(
                name = name, type = TransactionType.EXPENSE, amountMinor = 100, currencyCode = "HUF", accountId = accountId, categoryId = food,
                frequency = RecurrenceFrequency.MONTHLY, startDate = due, nextDueDate = due,
            ),
            today,
        )
        rule("Netflix", cash, today.minusDays(1))
        rule("Lakbér", bank, today.minusDays(1))
        rule("Edzőterem", cash, today)
        recurring.generateDue(today)
        repository.save(listOf(ReconcileRepository.Draft(cash, today, 84_300, 84_300)))
        val vm = single()
        assertEquals(setOf("Netflix", "Edzőterem"), vm.uiState.await { it.pendingNames.isNotEmpty() }.pendingNames.toSet())
        assertNull(vm.uiState.value.laterCheck)
        vm.onDateSelect(today.minusDays(1))
        val earlier = vm.uiState.await { it.laterCheck != null }
        assertEquals(today, earlier.laterCheck)
        assertEquals(listOf("Netflix"), earlier.pendingNames)
    }

    @Test fun `törölt számlánál a képernyő bezárul`() = runBlocking {
        val vm = single(999)
        assertTrue(vm.uiState.await { !it.isLoading }.isGone)
    }

    @Test fun `elavult korrekciónál szól, és a friss összeget tölti be`() = runBlocking {
        repository.save(listOf(ReconcileRepository.Draft(cash, today, 84_300, 74_300)))
        val id = rows(cash).single().id
        val vm = single(null, id)
        vm.uiState.await { it.step == ReconcileStep.SETTLE }
        assertFalse(vm.onBack()) // utólagos rendezésnél nincs beíró lépés
        vm.onOpenSheet()
        vm.onItemCategory(food)
        vm.onAddItem()
        vm.uiState.await { it.items.size == 1 }
        repository.resolveAdjustment(id, -10_000, listOf(ReconcileRepository.Item(SettleKind.EXPENSE, 4_000, today, food)))
        vm.save()
        val state = vm.uiState.await { it.balanceChanged && it.differenceText.contains('6') }
        assertEquals("−6\u00A0000\u00A0Ft", state.differenceText)
        assertEquals(74_300L, balance(cash))
    }

    @Test fun `több számla - előjel, dátum, rejtett mód, visszalépés és választás visszavonása`() = runBlocking {
        hide.value = true
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        assertFalse(vm.onBack())
        vm.onToggleSign(cash)
        vm.onAmountChange(cash, "500")
        vm.onToggleSign(cash)
        val hidden = vm.uiState.await { it.rows.first().direction != null }
        assertEquals(DiffDirection.HIDDEN, hidden.rows.first().direction)
        assertEquals(HomeViewModel.MASK, hidden.rows.first().differenceText)
        assertEquals("−500\u00A0Ft", hidden.rows.first().actualText)
        vm.onToggleReveal()
        assertEquals("−84\u00A0800\u00A0Ft", vm.uiState.await { !it.amountsHidden }.rows.first().differenceText)
        vm.onDateSelect(today.plusDays(1))
        assertEquals(today, vm.uiState.value.date)
        vm.onDateSelect(today.minusDays(1))
        vm.uiState.await { it.date == today.minusDays(1) && it.canContinue }
        vm.onContinue()
        vm.uiState.await { it.step == ReconcileStep.SETTLE }
        vm.onPick(food) // nyitott lap nélkül nem csinál semmit
        assertNull(vm.uiState.value.common)
        vm.onOpenPicker(null)
        assertNull(vm.uiState.await { it.picker != null }.picker?.accountId)
        vm.onPick(food)
        assertEquals("Élelmiszer", vm.uiState.await { it.common != null }.common?.name)
        vm.onOpenPicker(cash)
        vm.onPick(null) // ez a számla mégis korrekció
        assertNull(vm.uiState.await { it.picker == null && it.rows.first().target == null }.rows.first().target)
        vm.onOpenPicker(cash)
        vm.onClosePicker()
        assertTrue(vm.onBack())
        assertEquals(ReconcileStep.ENTER, vm.uiState.await { it.step == ReconcileStep.ENTER && it.picker == null }.step)
    }

    @Test fun `több számla - az irány megfordulásakor a régi kategória nem marad`() = runBlocking {
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, "80000")
        vm.onOpenPicker(cash)
        vm.onPick(food)
        assertEquals("Élelmiszer", vm.uiState.await { it.rows.first().target != null }.rows.first().target?.name)
        vm.onAmountChange(cash, "90000")
        assertNull(vm.uiState.await { it.rows.first().direction == DiffDirection.MORE }.rows.first().target)
    }

    @Test fun `több számla - változott egyenleg és sikertelen mentés`() = runBlocking {
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, "80000")
        vm.uiState.await { it.canContinue }
        vm.onContinue()
        vm.onCommon(food)
        vm.uiState.await { it.rows.first().target != null }
        db.openHelper.writableDatabase.execSQL("UPDATE accounts SET initialBalanceMinor = 84000 WHERE id = $cash")
        vm.save()
        assertEquals(ReconcileStep.ENTER, vm.uiState.await { it.balanceChanged }.step)
        vm.dismissMessage()
        db.openHelper.writableDatabase.execSQL("UPDATE accounts SET initialBalanceMinor = 84300 WHERE id = $cash")
        db.invalidationTracker.refreshAsync()
        vm.uiState.await { !it.balanceChanged && it.rows.first().expectedText.startsWith("84\u00A0300") }
        makeSavingFail()
        vm.save()
        assertFalse(vm.uiState.await { it.saveFailed }.isSaving)
        assertNull(vm.saved.value)
        assertEquals(0, rows(cash).size)
    }

    @Test fun `a visszavonás üzenete csak új egyeztetésnél jelenik meg`() {
        val vm = ReconcileUndoViewModel(repository).watched()
        vm.onSaved(emptyList())
        assertNull(vm.message.value)
        vm.onSaved(listOf(1L))
        val first = checkNotNull(vm.message.value)
        vm.onSaved(listOf(2L))
        vm.onMessageGone(first) // egy régebbi üzenet eltűnése nem viszi el az újat
        val second = checkNotNull(vm.message.value)
        assertEquals(listOf(2L), second.checkIds)
        vm.onMessageGone(second)
        assertNull(vm.message.value)
    }

    @Test fun `sikertelen visszavonásnál semmi nem törlődik, és újra lehet próbálni`() = runBlocking {
        val saved = repository.save(listOf(ReconcileRepository.Draft(cash, today, 84_300, 80_000))) as ReconcileRepository.Result.Saved
        val sql = db.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER fail_undo BEFORE DELETE ON balance_checks BEGIN SELECT RAISE(ABORT, 'teszthiba'); END")
        val vm = ReconcileUndoViewModel(repository).watched()
        vm.onSaved(saved.checkIds)
        repeat(2) { attempt ->
            val message = checkNotNull(vm.message.value)
            assertEquals(attempt, message.failedAttempts)
            vm.undo(message)
            vm.onMessageGone(message)
            assertEquals(saved.checkIds, vm.message.await { it?.failedAttempts == attempt + 1 }?.checkIds)
            assertEquals(80_000L, balance(cash))
        }
        sql.execSQL("DROP TRIGGER fail_undo")
        val message = checkNotNull(vm.message.value)
        vm.undo(message)
        vm.onMessageGone(message)
        withTimeout(TIMEOUT) { db.transactionDao().observeForAccount(cash, Int.MAX_VALUE).first { it.isEmpty() } }
        assertEquals(84_300L, balance(cash))
        assertNull(vm.message.value)
    }

    @Test fun `számjegy nélküli beírás hibás, az üres mező és az árva előjel csak hiányzik`() = runBlocking {
        val huf = checkNotNull(currencies.observeCurrencies().first()["HUF"])
        listOf(".", ",", "-.", "abc").forEach { assertTrue(it, ReconcileFormat.isInvalid(it, huf, 0)) }
        listOf("", "  ", "-", "−", "0", "-500").forEach { assertFalse(it, ReconcileFormat.isInvalid(it, huf, 0)) }
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, ".")
        vm.onAmountChange(bank, "600000")
        val state = vm.uiState.await { s -> s.rows.any { it.direction != null } }
        assertTrue(state.rows.first().amountError)
        assertFalse(state.canContinue)
    }

    @Test fun `számolhatatlanul nagy nyilvántartott egyenlegnél hibát jelez, nem omlik össze`() = runBlocking {
        val huge = account("Elírt", "HUF", Long.MAX_VALUE)
        val vm = single(huge)
        vm.onAmountChange("-2")
        assertNull(vm.uiState.await { it.amountError }.direction)
        val all = all()
        all.uiState.await { it.rows.size == 4 }
        all.onAmountChange(huge, "-2")
        assertFalse(all.uiState.await { s -> s.rows.any { it.amountError } }.canContinue)
    }

    @Test fun `rejtett összegeknél a tétel-lap iránya és a felvett tétel összege sem árulkodik`() = runBlocking {
        hide.value = true
        val vm = single()
        vm.onAmountChange("90000") // többlet
        vm.uiState.await { it.direction == DiffDirection.HIDDEN }
        vm.onExplain()
        assertEquals(SettleKind.EXPENSE, vm.uiState.await { it.sheet != null }.sheet?.kind)
        vm.onItemTransfer()
        assertEquals(SettleKind.TRANSFER_OUT, vm.uiState.await { it.sheet?.kind?.isTransfer == true }.sheet?.kind)
        vm.onCloseSheet()
        vm.onToggleReveal()
        vm.uiState.await { !it.amountsHidden && it.sheet == null }
        vm.onOpenSheet()
        assertEquals(SettleKind.INCOME, vm.uiState.await { it.sheet != null }.sheet?.kind)
        vm.onItemCategory(salary)
        vm.onAddItem()
        assertEquals("+5\u00A0700\u00A0Ft", vm.uiState.await { it.items.size == 1 }.items.single().amountText)
        vm.onToggleReveal()
        assertEquals(HomeViewModel.MASK, vm.uiState.await { it.amountsHidden }.items.single().amountText)
    }

    @Test fun `több számla - csak az eltérő számlánál szól a későbbi egyeztetésről`() = runBlocking {
        val drafts = listOf(ReconcileRepository.Draft(cash, today, 84_300, 84_300), ReconcileRepository.Draft(bank, today, 612_480, 612_480))
        repository.save(drafts)
        val vm = all()
        vm.uiState.await { it.rows.size == 3 }
        vm.onAmountChange(cash, "80000")
        vm.onAmountChange(bank, "612480")
        vm.onAmountChange(euro, "100")
        val sameDay = vm.uiState.await { it.filled.size == 3 }
        assertTrue(sameDay.rows.all { it.laterCheck == null })
        vm.onDateSelect(today.minusDays(3))
        val earlier = vm.uiState.await { it.date == today.minusDays(3) && it.rows.first().laterCheck != null }
        assertEquals(listOf(today, null, null), earlier.rows.map { it.laterCheck })
    }
}
