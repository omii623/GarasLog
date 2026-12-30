package io.github.omii623.garaslog.ui.quick

import io.github.omii623.garaslog.widget.QuickWidget

/** A Beállítások → Gyors rögzítés oldal eseményei. */
data class QuickSettingsActions(
    val onBack: () -> Unit = {},
    val onAddWidget: (QuickWidget) -> Unit = {},
    val onConfigureWidget: (Int) -> Unit = {},
    val onAccount: (Long) -> Unit = {},
    val onNoMotion: (Boolean) -> Unit = {},
    val onAskPin: (Boolean) -> Unit = {},
)
