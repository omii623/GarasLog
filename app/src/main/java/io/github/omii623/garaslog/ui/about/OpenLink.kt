package io.github.omii623.garaslog.ui.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

/** Webcím megnyitása a böngészőben. Hamis, ha nem sikerült (nincs böngésző, vagy a rendszer nem engedi). */
internal fun openLink(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}
