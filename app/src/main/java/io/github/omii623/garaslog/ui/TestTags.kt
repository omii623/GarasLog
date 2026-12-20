package io.github.omii623.garaslog.ui

/**
 * Felületi tesztek (Maestro, Compose UI teszt) stabil szelektorai.
 *
 * A gyökérben bekapcsolt `testTagsAsResourceId` miatt ezek resource-id-ként is látszanak, így a Maestro
 * flow-k nyelvtől függetlenül `id: "home_expense"` formában hivatkozhatnak rájuk. Átnevezéskor a
 * `.maestro/` flow-kat is igazítani kell.
 */
object TestTags {
    // Alsó navigációs sáv: "nav_" + útvonal (nav_home, nav_transactions, nav_reports, nav_more).
    fun nav(route: String) = "nav_$route"

    // Főoldal
    const val HOME_INCOME = "home_income"
    const val HOME_EXPENSE = "home_expense"
    const val HOME_EXCHANGE = "home_exchange"
    const val HOME_TOGGLE_AMOUNTS = "home_toggle_amounts"
    const val HOME_TOTAL_BALANCE = "home_total_balance"
    const val HOME_RECENT = "home_recent"

    // Tétel sora a listákban
    const val TX_ROW = "tx_row"

    // Bevétel / kiadás űrlap
    const val TX_AMOUNT = "tx_amount"
    const val TX_ACCOUNT = "tx_account"
    const val TX_NOTE = "tx_note"
    const val TX_SAVE = "tx_save"

    // Képernyők közös elemei
    const val BACK = "back"

    // Továbbiak menü: "menu_" + a menüpont kulcsa (menu_settings, menu_loans_hub, ...).
    fun menu(key: String) = "menu_$key"

    // Beállítások
    const val SETTINGS_HIDE_AMOUNTS = "settings_hide_amounts"
}
