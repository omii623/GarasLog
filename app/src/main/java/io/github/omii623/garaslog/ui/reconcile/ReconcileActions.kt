package io.github.omii623.garaslog.ui.reconcile

import io.github.omii623.garaslog.domain.reconcile.SettleKind
import java.time.LocalDate

/*
 * Az egyeztetés képernyőinek eseményei: a képernyő nem ismeri a ViewModelt és a navigációt, csak jelez.
 */

data class ReconcileActions(
    val onBack: () -> Unit = {},
    val onAmount: (String) -> Unit = {},
    val onSign: () -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onToggleReveal: () -> Unit = {},
    val onPending: () -> Unit = {},
    val onExplain: () -> Unit = {},
    val onSave: () -> Unit = {},
)

data class SettleActions(
    val onBack: () -> Unit = {},
    val onToggleReveal: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onRemove: (Int) -> Unit = {},
    val onSave: () -> Unit = {},
    /** Csak korábbi korrekciónál: a korrekció törlése. */
    val onDelete: () -> Unit = {},
)

data class ItemSheetActions(
    val onDismiss: () -> Unit = {},
    val onKind: (SettleKind) -> Unit = {},
    val onTransfer: () -> Unit = {},
    val onAmount: (String) -> Unit = {},
    val onCategory: (Long) -> Unit = {},
    val onSubcategory: (Long) -> Unit = {},
    val onOtherAccount: (Long) -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onAdd: () -> Unit = {},
)

data class ReconcileAllActions(
    val onBack: () -> Unit = {},
    val onToggleReveal: () -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onAmount: (Long, String) -> Unit = { _, _ -> },
    val onSign: (Long) -> Unit = {},
    val onContinue: () -> Unit = {},
    /** Közös cél a hiányoknak (null: korrekció). */
    val onCommon: (Long?) -> Unit = {},
    /** Kategóriaválasztó nyitása egy számlához (null: a közös célhoz). */
    val onOpenPicker: (Long?) -> Unit = {},
    val onSave: () -> Unit = {},
)
