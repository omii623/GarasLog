package io.github.omii623.garaslog.ui.navigation

/** A widgetekről közvetlenül megnyitható oldalak. */
enum class AppPage(val route: String) {
    CATEGORIES(Routes.CATEGORIES),
    CURRENCIES(Routes.CURRENCIES),
    RECURRING(Routes.RECURRING),
    FAVORITES(Routes.FAVORITES),
}
