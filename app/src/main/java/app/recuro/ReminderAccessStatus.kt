package app.recuro

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager

/** The same current system status is used by both the options page and its navigation pill. */
internal data class ReminderAccessStatus(
    val notificationsEnabled: Boolean,
    val exactAllowed: Boolean,
    val backgroundRestricted: Boolean,
    val batteryOptimizationIgnored: Boolean
) {
    // Ordinary battery optimization is a healthy state, not an actual background restriction.
    val hasWarning: Boolean get() = !notificationsEnabled || !exactAllowed || backgroundRestricted

    val description: String
        get() = if (!hasWarning) {
            "Разрешения для напоминаний активны"
        } else {
            "Требуется внимание: " + buildList {
                if (!notificationsEnabled) add("уведомления отключены")
                if (!exactAllowed) add("точные напоминания не разрешены")
                if (backgroundRestricted) add("фоновая работа ограничена")
            }.joinToString(", ")
        }

    companion object {
        fun read(context: Context) = ReminderAccessStatus(
            notificationsEnabled = Notifier.enabled(context),
            exactAllowed = Reminder.exactAllowed(context),
            backgroundRestricted = context.getSystemService(ActivityManager::class.java).isBackgroundRestricted,
            batteryOptimizationIgnored = context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName)
        )
    }
}
