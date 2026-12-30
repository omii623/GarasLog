package io.github.omii623.garaslog.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.toPath
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import io.github.omii623.garaslog.domain.model.CategoryIcon
import io.github.omii623.garaslog.ui.components.CategoryIcons
import kotlin.math.roundToInt

/** Kategóriajelvény képként: a widget nem tud Compose-ikont rajzolni. Ugyanaz a kinézet, mint a `CategoryBadge`. */
internal object WidgetIcons {
    private const val SIZE_DP = 32
    private const val CIRCLE_ALPHA = 46 // 18%
    private const val ICON_PART = 0.58f
    private const val LETTER_PART = 0.45f
    private const val TWO_LETTERS_PART = 0.36f

    /** @param name a betűjelhez, ha nincs (vagy ismeretlen) az [icon] */
    fun badge(context: Context, icon: String?, color: Long, name: String): Bitmap {
        val parsed = CategoryIcon.parse(icon)
        val vector = (parsed as? CategoryIcon.Vector)?.let { CategoryIcons.vector(it.key) }
        return if (vector != null) {
            draw(context, color) { size, paint -> icon(vector, size, paint) }
        } else {
            letters(context, (parsed as? CategoryIcon.Letter)?.text ?: name.take(1).uppercase(), color)
        }
    }

    fun letters(context: Context, text: String, color: Long): Bitmap = draw(context, color) { size, paint ->
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = size * if (text.length > 1) TWO_LETTERS_PART else LETTER_PART
        // Hosszabb jel (pl. „din.”) is férjen el a körben.
        val widest = size * (ICON_PART + 1) / 2
        paint.measureText(text).takeIf { it > widest }?.let { paint.textSize *= widest / it }
        drawText(text, size / 2, size / 2 - (paint.ascent() + paint.descent()) / 2, paint)
    }

    private fun draw(context: Context, color: Long, symbol: Canvas.(Float, Paint) -> Unit): Bitmap {
        val size = (SIZE_DP * context.resources.displayMetrics.density).roundToInt()
        return createBitmap(size, size).also { bitmap ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color.toInt()
                alpha = CIRCLE_ALPHA
            }
            with(Canvas(bitmap)) {
                drawCircle(size / 2f, size / 2f, size / 2f, paint)
                paint.color = color.toInt()
                symbol(size.toFloat(), paint)
            }
        }
    }

    private fun Canvas.icon(vector: ImageVector, size: Float, paint: Paint) = withSave {
        val scale = size * ICON_PART / vector.viewportWidth
        val margin = size * (1 - ICON_PART) / 2
        translate(margin, margin)
        scale(scale, scale)
        drawPath(Path().apply { addNodes(vector.root) }, paint)
    }

    /** A beépített ikonokban nincs elforgatott vagy eltolt csoport, ezért az útvonalak egyszerűen összeadhatók. */
    private fun Path.addNodes(group: VectorGroup) {
        group.forEach { node ->
            when (node) {
                is VectorGroup -> addNodes(node)
                is VectorPath -> addPath(node.pathData.toPath().asAndroidPath())
            }
        }
    }
}
