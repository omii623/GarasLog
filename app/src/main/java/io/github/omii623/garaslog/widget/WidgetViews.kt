package io.github.omii623.garaslog.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.IdRes
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.R
import io.github.omii623.garaslog.ui.navigation.AppPage

/** A kártya margói összesen, és egy szövegsor magassága alapméretű betűvel (dp). */
internal const val CARD_PADDING = 24
internal const val HEADER_HEIGHT = 28

/** A számlák oldalát megnyitó kérések számai innen indulnak, hogy az [AppPage] számaival ne ütközzenek. */
private const val ACCOUNT_REQUESTS = 1_000

/** Ettől a betűmérettől (a telefon beállítása) az ikonok és a mellékes szavak elmaradnak. */
internal const val LARGE_FONT = 1.3f

/** Ennél keskenyebb widget a kis, egy elemet mutató változat (dp). */
internal const val SMALL_WIDTH = 180

internal val Context.fontScale: Float get() = resources.configuration.fontScale

internal val Context.isLargeFont: Boolean get() = fontScale >= LARGE_FONT

/** Hány [rowHeight] magas sor fér a kártyára; legalább egy. A magasságok már a betűméretet is tartalmazzák. */
internal fun rowsThatFit(height: Int, headerHeight: Float, rowHeight: Float): Int =
    ((height - CARD_PADDING - headerHeight) / rowHeight).toInt().coerceIn(1, MAX_WIDGET_ITEMS)

/** A [views] közül csak a [shown] látszik; a szövege és a színe így a téma szerinti erőforrásból jöhet. */
internal fun RemoteViews.showOnly(@IdRes shown: Int?, @IdRes vararg views: Int) =
    views.forEach { setViewVisibility(it, if (it == shown) View.VISIBLE else View.GONE) }

internal fun RemoteViews.show(@IdRes view: Int, visible: Boolean) = setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)

/** Egymondatos kártya: üres állapot vagy hiba, alatta a teendővel. */
internal fun messageViews(context: Context, message: String, action: String, onClick: PendingIntent): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_message).apply {
        setTextViewText(R.id.widget_message, message)
        setTextViewText(R.id.widget_message_action, action)
        setOnClickPendingIntent(R.id.widget_root, onClick)
    }

internal fun openApp(context: Context): PendingIntent = activity(context, MainActivity.intent(context), requestCode = 0)

/** A főablak egy oldala; bekapcsolt zárnál előbb a PIN-t kéri. */
internal fun openPage(context: Context, page: AppPage): PendingIntent =
    // Az extrák nem különböztetik meg a kéréseket, ezért oldalanként külön szám kell.
    activity(context, MainActivity.openPageIntent(context, page), requestCode = page.ordinal + 1)

/** Egy számla oldala; bekapcsolt zárnál előbb a PIN-t kéri. */
internal fun openAccount(context: Context, accountId: Long): PendingIntent =
    activity(context, MainActivity.openAccountIntent(context, accountId), requestCode = ACCOUNT_REQUESTS + accountId.toInt())

internal fun activity(context: Context, intent: Intent, requestCode: Int = 0): PendingIntent =
    PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
