package io.github.omii623.garaslog.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.omii623.garaslog.MainActivity
import io.github.omii623.garaslog.R

/** Értesítés a költségkeret küszöbéről és túllépéséről. Összeget nem ír ki: a zárolt képernyőn is látszhat. */
object BudgetNotifications {

    private const val CHANNEL_ID = "budget"
    private const val TAG = "budget"

    /** Eltér az ismétlődő tételekétől, hogy a két értesítés ne írja felül egymás célját. */
    private const val REQUEST_CODE = 1

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_budget),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** @return hamis, ha nincs engedély, így az értesítés nem jelent meg */
    fun show(context: Context, alert: BudgetAlert): Boolean {
        if (!RecurringNotifications.canNotify(context)) return false
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val open = PendingIntent.getActivity(
            context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (alert.isOver) context.getString(R.string.notif_budget_over)
        else context.getString(R.string.notif_budget_warning, alert.percent)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(alert.categoryName)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(TAG, alert.categoryId.toInt(), notification)
            true
        } catch (_: SecurityException) {
            false // Az engedélyt közben visszavonták.
        }
    }
}
