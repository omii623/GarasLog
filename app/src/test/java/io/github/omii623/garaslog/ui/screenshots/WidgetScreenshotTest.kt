package io.github.omii623.garaslog.ui.screenshots

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.omii623.garaslog.data.settings.WidgetOptions
import io.github.omii623.garaslog.widget.DataWidgetRenderer
import io.github.omii623.garaslog.widget.WidgetFrame
import io.github.omii623.garaslog.widget.WidgetSamples
import io.github.omii623.garaslog.widget.WidgetSize
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Az adatot mutató widgetek (design/widget-otletek), egymás alatt több méretben. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "hu-rHU-w400dp-h880dp-xhdpi", application = Application::class)
class WidgetScreenshotTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    private fun capture(name: String, renderer: DataWidgetRenderer, vararg frames: WidgetFrame, dark: Boolean = false, fontScale: Float = 1f) {
        val config = Configuration(app.resources.configuration).apply {
            uiMode = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            this.fontScale = fontScale
        }
        val context = app.createConfigurationContext(config)
        stack(context, frames.map { it.size to renderer.views(context, it).apply(context, FrameLayout(context)) }).captureRoboImage(
            filePath = "src/test/screenshots/$name.png",
            roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
        )
    }

    /** Pontosan akkora helyre rajzolva, amekkorát a kezdőképernyő ad: ami nem fér ki, az itt is levágódik. */
    private fun stack(context: Context, views: List<Pair<WidgetSize, View>>): Bitmap {
        val density = context.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val bitmap = createBitmap(px(views.maxOf { it.first.width } + 2 * GAP), px(views.sumOf { it.first.height + GAP } + GAP))
        val canvas = Canvas(bitmap).apply { drawColor(WALLPAPER) }
        var top = px(GAP)
        views.forEach { (size, view) ->
            view.measure(
                View.MeasureSpec.makeMeasureSpec(px(size.width), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(px(size.height), View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            canvas.save()
            canvas.translate(px(GAP).toFloat(), top.toFloat())
            canvas.clipRect(0, 0, view.width, view.height)
            view.draw(canvas)
            canvas.restore()
            top += px(size.height + GAP)
        }
        return bitmap
    }

    private val wide = WidgetSize(330, 210)
    private val small = WidgetSize(155, 150)

    @Test fun `keretek`() = capture(
        "widget_keretek", WidgetSamples.budgets,
        WidgetFrame(1, wide, showAmounts = true), WidgetFrame(1, wide), WidgetFrame(1, small, showAmounts = true), WidgetFrame(1, small),
    )

    @Test fun `keretek sötétben`() = capture(
        "widget_keretek_sotet", WidgetSamples.budgets, WidgetFrame(1, wide, showAmounts = true), WidgetFrame(1, small), dark = true,
    )

    @Test fun `keretek nagy betűvel`() = capture(
        "widget_keretek_nagy_betu", WidgetSamples.budgets,
        WidgetFrame(1, wide, showAmounts = true), WidgetFrame(1, small, showAmounts = true), fontScale = 1.5f,
    )

    private val row = WidgetSize(330, 84)

    @Test fun `kedvencek`() = capture(
        "widget_kedvencek", WidgetSamples.favorites,
        WidgetFrame(1, row, showAmounts = true), WidgetFrame(1, row), WidgetFrame(1, WidgetSize(160, 84)),
        WidgetFrame(1, WidgetSize(330, 52), showAmounts = true),
    )

    @Test fun `kedvencek sötétben`() = capture("widget_kedvencek_sotet", WidgetSamples.favorites, WidgetFrame(1, row, showAmounts = true), dark = true)

    @Test fun `kedvencek nagy betűvel`() = capture(
        "widget_kedvencek_nagy_betu", WidgetSamples.favorites, WidgetFrame(1, row, showAmounts = true), fontScale = 1.5f,
    )

    @Test fun `árfolyam`() = capture("widget_arfolyam", WidgetSamples.rates, WidgetFrame(1, wide), WidgetFrame(1, small), WidgetFrame(1, WidgetSize(155, 60)))

    @Test fun `árfolyam sötétben`() = capture("widget_arfolyam_sotet", WidgetSamples.rates, WidgetFrame(1, wide), WidgetFrame(1, small), dark = true)

    @Test fun `árfolyam nagy betűvel`() = capture(
        "widget_arfolyam_nagy_betu", WidgetSamples.rates, WidgetFrame(1, wide), WidgetFrame(1, small), WidgetFrame(1, WidgetSize(110, 60)), fontScale = 1.5f,
    )

    @Test fun `esedékes`() = capture(
        "widget_esedekes", WidgetSamples.due,
        WidgetFrame(1, wide), WidgetFrame(1, wide, showAmounts = true), WidgetFrame(1, wide, WidgetOptions(countOnly = true)), WidgetFrame(1, small),
    )

    @Test fun `esedékes sötétben`() = capture(
        "widget_esedekes_sotet", WidgetSamples.due, WidgetFrame(1, wide, showAmounts = true), WidgetFrame(1, small), dark = true,
    )

    @Test fun `esedékes nagy betűvel`() = capture(
        "widget_esedekes_nagy_betu", WidgetSamples.due, WidgetFrame(1, wide, showAmounts = true), WidgetFrame(1, small), fontScale = 1.5f,
    )

    private val bank = WidgetOptions(items = listOf("2"))
    private val cell = WidgetSize(160, 84)

    @Test fun `egyenleg`() = capture(
        "widget_egyenleg", WidgetSamples.balances,
        WidgetFrame(1, cell), WidgetFrame(1, cell, showAmounts = true), WidgetFrame(1, cell, bank, showAmounts = true),
        WidgetFrame(1, WidgetSize(110, 52), bank, showAmounts = true), WidgetFrame(1, row, showAmounts = true),
    )

    @Test fun `egyenleg sötétben`() = capture(
        "widget_egyenleg_sotet", WidgetSamples.balances, WidgetFrame(1, cell), WidgetFrame(1, cell, bank, showAmounts = true), dark = true,
    )

    @Test fun `egyenleg nagy betűvel`() = capture(
        "widget_egyenleg_nagy_betu", WidgetSamples.balances, WidgetFrame(1, cell), WidgetFrame(1, cell, bank, showAmounts = true), fontScale = 1.5f,
    )

    private companion object {
        const val GAP = 12
        const val WALLPAPER = 0xFF4F7480.toInt()
    }
}
