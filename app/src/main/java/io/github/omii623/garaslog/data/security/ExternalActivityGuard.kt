package io.github.omii623.garaslog.data.security

/**
 * Rövid kivétel a zárolás alól egy rendszerablak (fájlválasztó, biometrikus prompt, a rendszer beállításai) idejére,
 * hogy a visszatérés ne zároljon vissza (TERV 2.5). Az [AppLockManager] valósítja meg; a ViewModelek ezen át érik el.
 */
interface ExternalActivityGuard {
    /** Közvetlenül a rendszerablak indítása előtt. */
    fun beginExternalActivity()

    /** Az ablak eredményének megérkezésekor. */
    fun endExternalActivity()

    /** Zár nélküli környezet (tesztek): nem csinál semmit. */
    object None : ExternalActivityGuard {
        override fun beginExternalActivity() = Unit

        override fun endExternalActivity() = Unit
    }
}
