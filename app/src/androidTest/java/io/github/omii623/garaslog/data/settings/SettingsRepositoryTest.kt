package io.github.omii623.garaslog.data.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.data.TestDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Összegek elrejtése: a Beállítás az indításkori alapérték, a szem ikon csak ideiglenesen vált. */
@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {

    private lateinit var settings: SettingsRepository
    private var original = false

    @Before
    fun setUp() = runBlocking {
        settings = SettingsRepository(TestDb.context)
        original = settings.hideAmountsDefault.first()
    }

    @After
    fun tearDown() = runBlocking { settings.setHideAmounts(original) }

    @Test
    fun alapertek_szerint_rejtett() = runBlocking {
        settings.setHideAmounts(true)
        assertTrue(settings.hideAmountsDefault.first())
        assertTrue(settings.hideAmounts.first())
    }

    @Test
    fun ideiglenes_valtas_nem_irja_at_az_alaperteket() = runBlocking {
        settings.setHideAmounts(true)
        settings.setHideAmountsTemporarily(false)
        assertFalse(settings.hideAmounts.first())
        assertTrue(settings.hideAmountsDefault.first())
    }

    @Test
    fun ujrainditas_utan_ismet_az_alapertek() = runBlocking {
        settings.setHideAmounts(true)
        settings.setHideAmountsTemporarily(false)
        // Új indítás: új példány (új folyamat), illetve az Activity a meglévőn is visszaállítja.
        assertTrue(SettingsRepository(TestDb.context).hideAmounts.first())
        settings.resetHideAmountsToDefault()
        assertTrue(settings.hideAmounts.first())
    }

    @Test
    fun beallitas_modositasa_azonnal_ervenyes_es_torli_az_ideiglenest() = runBlocking {
        settings.setHideAmounts(false)
        settings.setHideAmountsTemporarily(true)
        assertTrue(settings.hideAmounts.first())
        settings.setHideAmounts(false)
        assertFalse(settings.hideAmounts.first())
        settings.setHideAmounts(true)
        assertTrue(settings.hideAmounts.first())
    }
}
