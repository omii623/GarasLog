package io.github.omii623.garaslog.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A PIN-beállítás kérésének „új-e” döntése (a `CashApp` mentett nyugtája és az `AppLockManager` számlálója). */
class PinSetupRequestTest {
    @Test fun `ugyanaz a folyamat és számláló - zárolás és feloldás után nem navigál újra`() {
        assertFalse(isNewRequest(token = "A", count = 1, handledToken = "A", handledCount = 1))
    }

    @Test fun `ugyanabban a folyamatban nőtt a számláló - új kérés`() {
        assertTrue(isNewRequest(token = "A", count = 2, handledToken = "A", handledCount = 1))
    }

    @Test fun `folyamat-visszaállítás után az egyező számláló is új kérés`() {
        // A régi folyamat 1-es nyugtája az új folyamat első kérésével egyezik: a folyamatazonosító dönt.
        assertTrue(isNewRequest(token = "B", count = 1, handledToken = "A", handledCount = 1))
    }
}
