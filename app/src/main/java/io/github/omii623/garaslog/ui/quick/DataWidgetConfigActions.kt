package io.github.omii623.garaslog.ui.quick

import io.github.omii623.garaslog.ui.navigation.AppPage

/** Az adatot mutató widget beállító ablakának műveletei. */
class DataWidgetConfigActions(
    val onItem: (key: String, shown: Boolean) -> Unit = { _, _ -> },
    val onAmounts: (Boolean) -> Unit = {},
    val onCountOnly: (Boolean) -> Unit = {},
    /** Egy oldal megnyitása az appban, ahol a widget tartalma felvehető. */
    val onPage: (AppPage) -> Unit = {},
    val onDone: () -> Unit = {},
    val onClose: () -> Unit = {},
)
