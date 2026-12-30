package io.github.omii623.garaslog.data.local.model

import androidx.room.Embedded
import io.github.omii623.garaslog.data.local.entity.AccountEntity
import io.github.omii623.garaslog.data.local.entity.BankLoanEntity
import io.github.omii623.garaslog.data.local.entity.FavoriteEntity
import io.github.omii623.garaslog.data.local.entity.LoanEntity
import io.github.omii623.garaslog.data.local.entity.RecurringRuleEntity
import io.github.omii623.garaslog.domain.model.BankLoanKind
import io.github.omii623.garaslog.domain.model.LoanDirection
import io.github.omii623.garaslog.domain.model.LoanOpeningPart
import io.github.omii623.garaslog.domain.model.TransactionType
import java.time.LocalDate

/** Számla + számolt egyenleg (a számla saját pénznemében). */
data class AccountWithBalance(
    @Embedded val account: AccountEntity,
    val balanceMinor: Long,
)

/** Összeg típusonként és pénznemenként egy időszakra. */
data class TypeCurrencyTotal(
    val type: TransactionType,
    val currencyCode: String,
    val totalMinor: Long,
)

/** Csoportösszeg (kategória / alkategória szerint) egy pénznemben. */
data class GroupTotal(val id: Long?, val currencyCode: String, val amountMinor: Long)

/** Egy tétel összege a havi kimutatáshoz. */
data class AmountRow(val date: LocalDate, val type: TransactionType, val amountMinor: Long, val currencyCode: String)

/** Jóváhagyásra váró ismétlődő tétel a szabály adataival. */
data class PendingItem(
    val id: Long,
    val ruleId: Long,
    val dueDate: LocalDate,
    val postponedTo: LocalDate?,
    val ruleName: String,
    val type: TransactionType,
    val amountMinor: Long,
    val currencyCode: String,
    val accountId: Long,
    val accountName: String,
    /** Null: kategória nélküli (banki hitel) szabály – ekkor a bankLoan* mezők töltöttek. */
    val categoryName: String?,
    val categoryColor: Long?,
    val categoryIcon: String?,
    val subcategoryName: String?,
    val bankLoanId: Long? = null,
    val bankLoanName: String? = null,
    val bankLoanKind: BankLoanKind? = null,
    val bankLoanColor: Long? = null,
    val bankLoanIcon: String? = null,
) {
    /** Az elhalasztás után ez számít esedékességnek. */
    val effectiveDate: LocalDate get() = postponedTo ?: dueDate
}

/** Ismétlődő szabály a listához. */
data class RuleItem(
    @Embedded val rule: RecurringRuleEntity,
    val accountName: String,
    /** Null: kategória nélküli (banki hitel) szabály – ekkor a bankLoan* mezők töltöttek. */
    val categoryName: String?,
    val categoryColor: Long?,
    val categoryIcon: String?,
    val bankLoanId: Long? = null,
    val bankLoanName: String? = null,
    val bankLoanKind: BankLoanKind? = null,
    val bankLoanColor: Long? = null,
    val bankLoanIcon: String? = null,
)

/** Kedvenc a listához és a widgethez. */
data class FavoriteItem(
    @Embedded val favorite: FavoriteEntity,
    val categoryName: String,
    val categoryIcon: String,
    val categoryColor: Long,
    val categoryArchived: Boolean,
    val subcategoryName: String?,
    val accountName: String?,
)

/** Egy számla legutóbbi egyeztetésének napja. */
data class LastCheck(val accountId: Long, val lastDate: LocalDate)

/** Összeg kategóriánként és pénznemenként. */
data class CategoryCurrencyTotal(
    val categoryId: Long,
    val currencyCode: String,
    val totalMinor: Long,
)

/** Tranzakció listaelem a kapcsolódó nevekkel együtt. */
data class TransactionListItem(
    val id: Long,
    val type: TransactionType,
    val date: LocalDate,
    val amountMinor: Long,
    val currencyCode: String,
    val note: String,
    val accountId: Long,
    val accountName: String,
    /** Az összeg a forrás számla pénznemében (összesítésekhez). */
    val accountAmountMinor: Long,
    val accountCurrencyCode: String,
    val categoryName: String?,
    val categoryColor: Long?,
    val categoryIcon: String?,
    val subcategoryName: String?,
    val targetAccountId: Long?,
    val targetAmountMinor: Long?,
    val targetCurrencyCode: String?,
    val exchangeRate: Double?,
    val targetAccountName: String? = null,
    /** Magánkölcsön mozgásánál a kölcsön adatai (különben null). */
    val loanId: Long? = null,
    val loanName: String? = null,
    val loanDirection: LoanDirection? = null,
    /** Nem null: a kölcsön nyitó adatából könyvelt tétel. */
    val loanOpening: LoanOpeningPart? = null,
    /** A kölcsön választott jelölése (null: alapértelmezett). */
    val loanColor: Long? = null,
    val loanIcon: String? = null,
    /** Banki hitel tételénél (részlet / előtörlesztés) a hitel adatai (különben null). */
    val bankLoanId: Long? = null,
    val bankLoanName: String? = null,
    val bankLoanKind: BankLoanKind? = null,
    val bankLoanColor: Long? = null,
    val bankLoanIcon: String? = null,
    /** Nem null: egyenleg-egyeztetésből született tétel. */
    val balanceCheckId: Long? = null,
) {
    /** Korrekció: az egyeztetés megmagyarázatlan eltérése (kategória nélküli bevétel / kiadás). */
    val isAdjustment: Boolean
        get() = balanceCheckId != null && categoryName == null && type != TransactionType.EXCHANGE
}

/** Magánkölcsön + számolt hátralék (a kölcsön pénznemében; 0 = rendezve). */
data class LoanWithBalance(
    @Embedded val loan: LoanEntity,
    val outstandingMinor: Long,
    val lastMovementDate: LocalDate?,
)

/**
 * Banki hitel + a befizetett részletek száma (a követés előtt befizetettekkel együtt, előtörlesztések nélkül)
 * és az utolsó hozzá könyvelt tétel dátuma. A hátralék a törlesztési tervből számol.
 */
data class BankLoanWithProgress(
    @Embedded val loan: BankLoanEntity,
    val paidInstallments: Int,
    val lastPaymentDate: LocalDate?,
)
