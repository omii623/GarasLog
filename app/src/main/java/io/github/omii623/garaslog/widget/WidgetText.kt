package io.github.omii623.garaslog.widget

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.IdRes

private const val MEASURE_SIZE = 100f

/** Egy szövegsor magassága a betűmérethez képest. */
internal const val LINE_HEIGHT = 1.35f

/**
 * Egysoros érték, amely nem vágódhat el: ha [maxSp] méretben nem fér el [width] dp-n, kisebb betűt kap. Az Android saját
 * automatikus betűmérete rögzített magasságot kérne, az pedig nem nőne a telefon betűméretével.
 */
internal fun RemoteViews.setFittingText(context: Context, @IdRes view: Int, text: String, maxSp: Float, width: Int) {
    setTextViewText(view, text)
    val paint = Paint().apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = MEASURE_SIZE
    }
    val needed = paint.measureText(text) / MEASURE_SIZE * maxSp * context.fontScale
    val size = if (needed > width) maxSp * width.coerceAtLeast(1) / needed else maxSp
    setTextViewTextSize(view, TypedValue.COMPLEX_UNIT_SP, size)
}
