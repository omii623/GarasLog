package io.github.omii623.garaslog.ui.favorite

import io.github.omii623.garaslog.domain.model.TransactionType

/** A kedvenc szerkesztőjének eseményei. */
data class FavoriteEditActions(
    val onBack: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onType: (TransactionType) -> Unit = {},
    val onCategory: (Long) -> Unit = {},
    val onSubcategory: (Long) -> Unit = {},
    /** `null`: az alapszámla. */
    val onAccount: (Long?) -> Unit = {},
    val onAmount: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
)
