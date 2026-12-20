package io.github.omii623.garaslog.data.session

/**
 * Csak a futó alkalmazásra érvényes alapértékek: nem mentődnek el, az app új indításakor törlődnek
 * ([reset], a MainActivity hívja). Egyetlen példány az AppContainerben.
 */
class SessionDefaults {

    /**
     * A legutóbb mentett új bevétel / kiadás számlája: a következő új tétel ezzel a számlával indul.
     * Ha azóta archiválták vagy törölték, az űrlap az első aktív számlát választja.
     */
    @Volatile
    var lastTransactionAccountId: Long? = null

    fun reset() {
        lastTransactionAccountId = null
    }
}
