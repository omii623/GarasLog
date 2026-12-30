package io.github.omii623.garaslog.ui.navigation

/** A widgetekről közvetlenül megnyitható oldalak. */
enum class AppPage(val route: String) {
    CATEGORIES(Routes.CATEGORIES),
    CURRENCIES(Routes.CURRENCIES),
    RECURRING(Routes.RECURRING),
    FAVORITES(Routes.FAVORITES),
    ACCOUNTS(Routes.ACCOUNTS),
}

/**
 * Egy widgetről kért oldal.
 *
 * @param accountId az [AppPage.ACCOUNTS] helyett ennek a számlának az oldala
 */
data class PageRequest(val page: AppPage, val accountId: Long? = null)
