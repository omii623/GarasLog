package io.github.omii623.garaslog.notifications

import io.github.omii623.garaslog.data.local.dao.RecurringDao
import io.github.omii623.garaslog.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Mikor kell szólni az esedékes ismétlődő tételekről: ha a legutóbbi értesítés óta vált esedékessé tétel. Így nem kap
 * minden nap ugyanarról értesítést, de az elhalasztott tétel az új napján ismét jelez.
 *
 * A `generateDue()` eredménye erre nem jó: a folyamat indulása (`AppContainer.start`) többnyire már létrehozta a
 * tételeket, mire a napi feladat ideér.
 */
class RecurringReminder(private val dao: RecurringDao, private val settings: SettingsRepository) {

    /** Az esedékes tételek számával hívja a [show]-t, ha van miről szólni. */
    suspend fun remind(today: LocalDate, show: (Int) -> Unit) {
        val log = settings.recurringNoticeLog
        if (!settings.recurringNotifications.first() || dao.countDueAfter(log.lastShown.first(), today) == 0) return
        show(dao.countDueAfter(null, today))
        log.setLastShown(today)
    }
}
