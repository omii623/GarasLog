package io.github.omii623.garaslog.ui.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder

/*
 * Képernyőváltás csak arról a képernyőről, amelyik éppen elöl van. A kilépő képernyő gombjai az animáció alatt még
 * koppinthatók: a második koppintás ezek nélkül a következő oldalt is bezárná (a főoldalt is – üres képernyő), vagy
 * kétszer nyitná meg ugyanazt. Az életciklust szándékosan nem nézzük: háttérben befejeződő mentés után is vissza kell lépni.
 */

/** Visszalépés a(z) [entry] képernyőről; ha már nem az van elöl, nincs hatása. */
internal fun NavHostController.popFrom(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) popBackStack()
}

/** Továbblépés a(z) [entry] képernyőről; ha már nem az van elöl, nincs hatása. */
internal fun NavHostController.navigateFrom(entry: NavBackStackEntry, route: String, builder: NavOptionsBuilder.() -> Unit = {}) {
    if (currentBackStackEntry?.id == entry.id) navigate(route, builder)
}
