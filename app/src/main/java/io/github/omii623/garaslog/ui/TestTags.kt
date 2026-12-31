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

    // Gyors rögzítés (kis ablak)
    fun quickKey(label: String) = "quick_key_$label"

    const val QUICK_AMOUNT = "quick_amount"
    const val QUICK_ACCOUNT = "quick_account"
    const val QUICK_DATE = "quick_date"
    const val QUICK_BACKSPACE = "quick_backspace"
    const val QUICK_SELECTED_CATEGORY = "quick_selected_category"
    const val QUICK_ERROR = "quick_error"
    const val QUICK_SAVE = "quick_save"
    const val QUICK_CLOSE = "quick_close"
    const val QUICK_SCRIM = "quick_scrim"
    const val QUICK_SAVED = "quick_saved"
    const val QUICK_UNDO = "quick_undo"
    const val QUICK_DETAILS = "quick_details"
    const val QUICK_PIN_NO = "quick_pin_no"
    const val QUICK_PIN_YES = "quick_pin_yes"
    const val QUICK_PIN_CONTINUE = "quick_pin_continue"

    // Egyenleg egyeztetése
    const val REC_OPEN = "rec_open"
    const val REC_OPEN_ALL = "rec_open_all"
    const val REC_AMOUNT = "rec_amount"
    const val REC_SIGN = "rec_sign"
    const val REC_DIFFERENCE = "rec_difference"
    const val REC_EXPLAIN = "rec_explain"
    const val REC_SAVE = "rec_save"
    const val REC_ADD_ITEM = "rec_add_item"
    const val REC_REMAINING = "rec_remaining"
    const val REC_ITEM_AMOUNT = "rec_item_amount"
    const val REC_ITEM_SAVE = "rec_item_save"
    const val REC_ALL_NEXT = "rec_all_next"
    const val REC_ALL_CATEGORY = "rec_all_category"

    fun recAllAmount(accountId: Long) = "rec_all_amount_$accountId"

    // Képernyők közös elemei
    const val BACK = "back"

    // Továbbiak menü: "menu_" + a menüpont kulcsa (menu_settings, menu_loans_hub, ...).
    fun menu(key: String) = "menu_$key"

    // Beállítások
    const val SETTINGS_HIDE_AMOUNTS = "settings_hide_amounts"
    const val SETTINGS_APP_LOCK = "settings_app_lock"
    const val SETTINGS_CHANGE_PIN = "settings_change_pin"
    const val SETTINGS_BIOMETRIC = "settings_biometric"
    const val SETTINGS_BIOMETRIC_ENROLL = "settings_biometric_enroll"
    const val SETTINGS_AUTO_LOCK = "settings_auto_lock"
    const val SETTINGS_SCRAMBLED = "settings_scrambled_keypad"
    const val SETTINGS_RESET_ALL = "settings_reset_all"
    const val SETTINGS_QUICK_ENTRY = "settings_quick_entry"
    const val SETTINGS_ABOUT = "settings_about"
    const val QUICK_SETTINGS_PIN = "quick_settings_pin"
    const val QUICK_SETTINGS_NO_MOTION = "quick_settings_no_motion"
    const val QUICK_SETTINGS_FAVORITES = "quick_settings_favorites"

    // Kedvencek
    fun favorite(id: Long) = "favorite_$id"

    const val FAVORITE_NEW = "favorite_new"
    const val FAVORITE_NAME = "favorite_name"
    const val FAVORITE_AMOUNT = "favorite_amount"
    const val FAVORITE_SAVE = "favorite_save"
    const val FAVORITE_DELETE = "favorite_delete"

    const val WIDGET_CONFIG_DONE = "widget_config_done"
    const val WIDGET_CONFIG_AMOUNTS = "widget_config_amounts"
    const val WIDGET_CONFIG_COUNT_ONLY = "widget_config_count_only"
    const val WIDGET_CONFIG_ADD = "widget_config_add"
    fun widgetItem(key: String) = "widget_item_$key"
    fun widgetAccount(type: String) = "widget_account_$type"
    fun placedWidget(id: Int) = "placed_widget_$id"
    fun quickAddWidget(key: String) = "quick_add_widget_$key"

    // Névjegy
    const val ABOUT_LICENSE = "about_license"
    const val ABOUT_SOURCE = "about_source"
    const val LICENSE_TEXT = "license_text"

    // PIN beállítása / módosítása / kikapcsolása
    const val PIN_SETUP_SCREEN = "pin_setup_screen"
    const val PIN_SETUP_STEP = "pin_setup_step"
    const val PIN_SETUP_CONTINUE = "pin_setup_continue"
    const val PIN_SETUP_ERROR = "pin_setup_error"
    const val PIN_SETUP_WEAK = "pin_setup_weak"

    // PIN-billentyűzet: a gombok a számjegyhez kötöttek (pin_key_7), nem a pozícióhoz – a kevert elrendezésben is.
    fun pinKey(digit: Int) = "pin_key_$digit"

    const val PIN_DELETE = "pin_delete"
    const val PIN_BIOMETRIC = "pin_biometric"
    const val PIN_DOTS = "pin_dots"

    // Zárolóképernyő
    const val LOCK_SCREEN = "lock_screen"
    const val LOCK_ERROR = "lock_error"
    const val LOCK_LOCKOUT = "lock_lockout"
    const val LOCK_FORGOT = "lock_forgot"
    const val LOCK_FORGOT_DEVICE_CREDENTIAL = "lock_forgot_device_credential"
    const val LOCK_FORGOT_RESET = "lock_forgot_reset"
    const val LOCK_BIOMETRIC_NOTICE_OK = "lock_biometric_notice_ok"

    // Megerősítés érzékeny műveletek előtt
    const val REAUTH_SCREEN = "reauth_screen"
    const val REAUTH_REASON = "reauth_reason"
    const val REAUTH_ERROR = "reauth_error"

    // Export / import
    const val BACKUP_JSON = "backup_json"
    const val BACKUP_RESTORE = "backup_restore"
    const val BACKUP_CSV = "backup_csv"
    const val BACKUP_PASSWORD = "backup_password"
    const val BACKUP_PASSWORD_REPEAT = "backup_password_repeat"
    const val BACKUP_NO_PASSWORD = "backup_no_password"
    const val BACKUP_NO_PASSWORD_WARNING = "backup_no_password_warning"
    const val BACKUP_PASSWORD_CONFIRM = "backup_password_confirm"
    const val BACKUP_IMPORT_PASSWORD = "backup_import_password"
    const val BACKUP_IMPORT_OPEN = "backup_import_open"
    const val BACKUP_IMPORT_ERROR = "backup_import_error"
    const val BACKUP_CONFIRM_RESTORE = "backup_confirm_restore"
    const val BACKUP_PIN_OFFER = "backup_pin_offer"
}
