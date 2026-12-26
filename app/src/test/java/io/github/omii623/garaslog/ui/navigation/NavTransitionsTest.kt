package io.github.omii623.garaslog.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavTransitionsTest {

    @Test
    fun `alsó sáv fő oldalai között áttűnés van`() {
        assertTrue(NavTransitions.isTopLevelSwitch(Routes.HOME, Routes.TRANSACTIONS))
        assertTrue(NavTransitions.isTopLevelSwitch(Routes.MORE, Routes.HOME))
        assertTrue(NavTransitions.isTopLevelSwitch(Routes.REPORTS, Routes.MORE))
    }

    @Test
    fun `mélyebb oldalra lépés és visszalépés oldalirányú csúszás`() {
        assertFalse(NavTransitions.isTopLevelSwitch(Routes.MORE, Routes.ACCOUNTS))
        assertFalse(NavTransitions.isTopLevelSwitch(Routes.ACCOUNTS, Routes.MORE))
        assertFalse(NavTransitions.isTopLevelSwitch(Routes.ACCOUNTS, Routes.ACCOUNT_DETAIL))
        assertFalse(NavTransitions.isTopLevelSwitch(Routes.HOME, Routes.TRANSACTION_FORM))
    }

    @Test
    fun `ismeretlen útvonal nem számít fő oldalnak`() {
        assertFalse(NavTransitions.isTopLevelSwitch(null, Routes.HOME))
        assertFalse(NavTransitions.isTopLevelSwitch(Routes.HOME, null))
    }
}
