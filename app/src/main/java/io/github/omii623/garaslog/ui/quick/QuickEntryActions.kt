package io.github.omii623.garaslog.ui.quick

import java.time.LocalDate

/** A gyors rögzítés ablakának eseményei. */
data class QuickEntryActions(
    val onDigits: (String) -> Unit = {},
    val onComma: () -> Unit = {},
    val onBackspace: () -> Unit = {},
    val onAccount: (Long) -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onCategory: (Long) -> Unit = {},
    /** A kiválasztott kategória elengedése: visszajön az összes. */
    val onClearCategory: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onSubcategory: (Long) -> Unit = {},
    val onUndo: () -> Unit = {},
    /** A felvett tétel megnyitása az appban (ott a zár is érvényes). */
    val onDetails: (SavedQuickEntry) -> Unit = {},
    val onClose: () -> Unit = {},
)
