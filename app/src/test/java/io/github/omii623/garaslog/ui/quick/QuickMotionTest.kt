package io.github.omii623.garaslog.ui.quick

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.omii623.garaslog.ui.TestTags
import io.github.omii623.garaslog.ui.theme.CashAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A kis ablak nyitása és zárása képkockánként léptetett órával. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class QuickMotionTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf<QuickEntryUiState?>(null)
    private var closed = 0
    private val typed = mutableListOf<String>()
    private lateinit var back: OnBackPressedDispatcher

    @Before fun stopClock() {
        compose.mainClock.autoAdvance = false
    }

    private fun show(motion: QuickMotion, initial: QuickEntryUiState? = QuickSamples.amount) {
        state = initial
        compose.setContent {
            back = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            CashAppTheme {
                QuickMotionHost(motion, onClosed = { closed++ }) {
                    val shown = state
                    val actions = QuickEntryActions(onDigits = { typed += it }, onClose = motion::close)
                    if (shown == null) QuickScrim(actions.onClose) else QuickEntryScreen(shown, actions)
                }
            }
        }
    }

    /** Állapotváltás a felület szálán, majd egy kis idő, hogy az animáció elinduljon. */
    private fun change(action: () -> Unit) {
        compose.runOnUiThread {
            action()
            Snapshot.sendApplyNotifications()
        }
        advance(FRAMES)
    }

    private fun advance(millis: Long) = compose.mainClock.advanceTimeBy(millis)

    private fun amountTop() = compose.onNodeWithTag(TestTags.QUICK_AMOUNT).fetchSemanticsNode().positionInRoot.y

    /** A rendszer már a helyére tette az ablakot. */
    private fun ready() = QuickMotion(animated = true).apply { onWindowReady() }

    private fun assertMoving(fraction: Float) = assertTrue("$fraction", fraction > 0f && fraction < 1f)

    private fun opened(noMotion: Boolean = false) = ready().also {
        it.noMotion = noMotion
        show(it)
        advance(SETTLED)
    }

    @Test fun `amíg a rendszer nagyítja az ablakot, semmi nem látszik, de örökké nem várunk`() {
        val motion = QuickMotion(animated = true)
        motion.noMotion = false
        show(motion)
        advance(FRAMES)
        assertEquals(0f, motion.scrimFraction)
        assertEquals(0f, motion.sheetFraction)
        advance(2 * SETTLED)
        assertEquals(1f, motion.scrimFraction)
        assertEquals(1f, motion.sheetFraction)
    }

    @Test fun `a távozó Mentve kártya órája nem zárja be az új űrlapot`() {
        opened()
        change { state = QuickSamples.saved }
        advance(SAVED_CARD_MILLIS - 2 * FRAMES)
        change { state = QuickSamples.amount }
        advance(SETTLED)
        assertEquals(0, closed)
    }

    @Test fun `a sötétítés nem várja meg az adatokat, a lap igen`() {
        val motion = ready()
        motion.noMotion = false
        show(motion, initial = null)
        advance(SETTLED)
        assertEquals(1f, motion.scrimFraction)
        assertEquals(0f, motion.sheetFraction)
        change { state = QuickSamples.amount }
        advance(HALFWAY)
        assertMoving(motion.sheetFraction)
        val moving = amountTop()
        advance(SETTLED)
        assertEquals(1f, motion.sheetFraction)
        assertTrue(amountTop() < moving)
    }

    @Test fun `amíg nem tudjuk, melyik mód kell, a lap nem indul el`() {
        val motion = ready()
        show(motion)
        advance(SETTLED)
        assertEquals(0f, motion.sheetFraction)
        change { motion.noMotion = true }
        advance(SETTLED)
        assertEquals(1f, motion.sheetFraction)
    }

    @Test fun `animáció nélküli módban a lap a helyén tűnik be`() {
        val motion = ready()
        motion.noMotion = true
        show(motion, initial = null)
        advance(SETTLED)
        change { state = QuickSamples.amount }
        advance(HALFWAY)
        assertMoving(motion.sheetFraction)
        val fading = amountTop()
        advance(SETTLED)
        assertEquals(1f, motion.sheetFraction)
        assertEquals(amountTop(), fading)
    }

    @Test fun `dupla bezárásra is egyszer záródik, az animáció után`() {
        val motion = opened()
        change {
            motion.close()
            motion.close()
        }
        advance(HALFWAY)
        assertMoving(motion.sheetFraction)
        assertEquals(0, closed)
        change { motion.close() }
        advance(SETTLED)
        assertEquals(0f, motion.sheetFraction)
        assertEquals(0f, motion.scrimFraction)
        assertEquals(1, closed)
    }

    @Test fun `kikapcsolt animációknál azonnal megjelenik és bezárul`() {
        val motion = QuickMotion(animated = false)
        show(motion)
        assertEquals(1f, motion.scrimFraction)
        assertEquals(1f, motion.sheetFraction)
        change { motion.close() }
        assertEquals(0f, motion.sheetFraction)
        advance(FRAMES)
        assertEquals(1, closed)
        advance(SETTLED)
        assertEquals(1, closed)
    }

    @Test fun `záródás közben érkező új koppintásra nyitva marad`() {
        val motion = opened()
        change { motion.close() }
        advance(HALFWAY)
        change { motion.reopen() }
        advance(SETTLED)
        assertEquals(1f, motion.sheetFraction)
        assertEquals(1f, motion.scrimFraction)
        assertEquals(0, closed)
    }

    @Test fun `záródás közben a billentyűzet már nem ír`() {
        val motion = opened()
        val key = compose.onNodeWithTag(TestTags.quickKey("5"))
        key.performTouchInput { down(center); up() }
        advance(FRAMES)
        assertEquals(listOf("5"), typed)
        change { motion.close() }
        key.performTouchInput { down(center); up() }
        advance(FRAMES)
        assertEquals(listOf("5"), typed)
    }

    @Test fun `a lap követi a vissza-gesztust, megszakítva visszaugrik, elengedve bezárul`() {
        val motion = opened()
        change { back.dispatchOnBackStarted(backEvent(0f)) }
        change { back.dispatchOnBackProgressed(backEvent(0.5f)) }
        assertMoving(motion.sheetFraction)
        assertMoving(motion.scrimFraction)
        change { back.dispatchOnBackCancelled() }
        advance(SPRING)
        assertEquals(1f, motion.sheetFraction)
        assertEquals(0, closed)
        change { back.onBackPressed() }
        advance(SETTLED)
        assertEquals(1, closed)
    }

    @Test fun `animáció nélküli módban a lap nem követi az ujjat`() {
        val motion = opened(noMotion = true)
        change { back.dispatchOnBackStarted(backEvent(0f)) }
        change { back.dispatchOnBackProgressed(backEvent(0.5f)) }
        assertEquals(1f, motion.sheetFraction)
        change { back.onBackPressed() }
        advance(SETTLED)
        assertEquals(1, closed)
    }

    @Test fun `mentés után az űrlap áttűnik a kártyába, és nem marad ott`() {
        opened()
        val before = amountTop()
        change { state = QuickSamples.saved }
        compose.onNodeWithTag(TestTags.QUICK_SAVED).assertExists()
        compose.onNodeWithTag(TestTags.QUICK_AMOUNT).assertExists()
        advance(SETTLED)
        compose.onNodeWithTag(TestTags.QUICK_AMOUNT).assertDoesNotExist()
        change { state = QuickSamples.amount }
        advance(SETTLED)
        compose.onNodeWithTag(TestTags.QUICK_SAVED).assertDoesNotExist()
        assertEquals(before, amountTop())
        assertNotEquals(0f, before)
    }

    private fun backEvent(progress: Float) = BackEventCompat(0f, 400f, progress, BackEventCompat.EDGE_LEFT)

    private companion object {
        const val FRAMES = 48L
        const val HALFWAY = 60L
        const val SETTLED = 600L
        const val SPRING = 3_000L
    }
}
