package io.github.omii623.garaslog.ui.reconcile

import io.github.omii623.garaslog.domain.reconcile.SettleKind
import io.github.omii623.garaslog.ui.transaction.AccountOption
import io.github.omii623.garaslog.ui.transaction.CategoryOption
import io.github.omii623.garaslog.ui.transaction.SubcategoryOption
import java.time.LocalDate

enum class ReconcileStep {
    /** A tényleges összeg beírása. */
    ENTER,

    /** Az eltérés megmagyarázása tételekkel. */
    SETTLE,
}

/** Az eltérés iránya. Rejtett összegeknél [HIDDEN]: annyi látszik, hogy van eltérés. */
enum class DiffDirection { MATCH, LESS, MORE, HIDDEN }

/** Az egyeztetés teljes, már megformázott állapota – a Composable csak megjeleníti. */
data class ReconcileUiState(
    val isLoading: Boolean = true,
    /** Nincs mit egyeztetni (a számlát vagy a korrekciót közben törölték): a képernyő bezárul. */
    val isGone: Boolean = false,
    /** Egy korábbi korrekció utólagos megmagyarázása (nincs beírás, csak rendezés). */
    val isResolving: Boolean = false,
    val step: ReconcileStep = ReconcileStep.ENTER,

    val accountName: String = "",
    val accountIcon: String = "",
    val accountColor: Long = 0,
    val currencyCode: String = "",
    val currencySymbol: String = "",

    val date: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val amountText: String = "",
    val amountError: Boolean = false,

    /** Az összegek elrejtése be van kapcsolva (ilyenkor látszik a szem ikon). */
    val canReveal: Boolean = false,
    val amountsHidden: Boolean = false,

    val expectedText: String = "",
    /** Null, amíg nincs érvényes összeg beírva. */
    val actualText: String? = null,
    val differenceText: String = "",
    val direction: DiffDirection? = null,

    /** A számlán jóváhagyásra váró, a napig esedékes ismétlődő tételek nevei. */
    val pendingNames: List<String> = emptyList(),
    /** Ennyi tétel van a számlán az egyeztetés napja után. */
    val futureCount: Int = 0,
    /** Későbbi egyeztetés napja, ha van. */
    val laterCheck: LocalDate? = null,

    val items: List<SettleItemUi> = emptyList(),
    val remainingText: String = "",
    /** A megmagyarázatlan rész iránya; [DiffDirection.MATCH]: minden megvan. */
    val remainingDirection: DiffDirection = DiffDirection.MATCH,
    /** Null: rejtett összegeknél nincs haladásjelző. */
    val progress: Float? = 0f,

    val sheet: ItemSheetUi? = null,

    val isSaving: Boolean = false,
    val saveFailed: Boolean = false,
    val balanceChanged: Boolean = false,
)

data class SettleItemUi(
    val kind: SettleKind,
    val title: String,
    val icon: String?,
    val color: Long?,
    val date: LocalDate,
    val note: String,
    val amountText: String,
)

/** A „Tétel hozzáadása” lap. */
data class ItemSheetUi(
    val kind: SettleKind,
    val amountText: String,
    val currencySymbol: String,
    val amountError: Boolean,
    val remainingText: String,
    val categories: List<CategoryOption>,
    val categoryId: Long?,
    val categoryError: Boolean,
    val subcategories: List<SubcategoryOption>,
    val subcategoryId: Long?,
    /** A többi, azonos pénznemű számla; ha nincs ilyen, átvezetés sem választható. */
    val otherAccounts: List<AccountOption>,
    val otherAccountId: Long?,
    val otherAccountError: Boolean,
    val date: LocalDate,
    val maxDate: LocalDate,
    val note: String,
)
