package app.recuro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable

/** Each missing capability is offered once, before the agreement; no forced re-prompt loops. */
internal enum class PermissionStep(val flag: Int, val title: String, val explanation: String) {
    NOTIFICATIONS(1, "Разрешите уведомления", "Recuro использует уведомления, чтобы напоминать об оплате подписок."),
    EXACT(2, "Точные напоминания", "Разрешите точные напоминания, чтобы они приходили в выбранное время."),
    BACKGROUND(4, "Фоновая работа", "Разрешите фоновую работу Recuro, если система её ограничивает.")
}

internal fun nextPermissionStep(agreementAccepted: Boolean, attempted: Int, status: ReminderAccessStatus): PermissionStep? {
    if (agreementAccepted) return null
    return when {
        !status.notificationsEnabled && attempted and PermissionStep.NOTIFICATIONS.flag == 0 -> PermissionStep.NOTIFICATIONS
        !status.exactAllowed && attempted and PermissionStep.EXACT.flag == 0 -> PermissionStep.EXACT
        status.backgroundRestricted && attempted and PermissionStep.BACKGROUND.flag == 0 -> PermissionStep.BACKGROUND
        else -> null
    }
}

/** On API 33+ USE_EXACT_ALARM is normally granted automatically; REQUEST is the actionable screen
 *  only on API 31–32 where this app actually declares SCHEDULE_EXACT_ALARM. */
internal fun permissionSettings(context: Context, step: PermissionStep): Intent = when (step) {
    PermissionStep.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    PermissionStep.EXACT -> if (Build.VERSION.SDK_INT in 31..32)
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
        else appDetails(context)
    PermissionStep.BACKGROUND -> appDetails(context)
}

internal fun appDetails(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))

@Composable
internal fun PermissionWarningDialog(palette: RecuroPalette, access: ReminderAccessStatus, visible: Boolean,
                                     onDismiss: () -> Unit, onOpenOptions: () -> Unit) {
    RecuroDialog(title = "Нужны разрешения", palette = palette, onDismiss = onDismiss,
        visible = visible && access.hasWarning,
        confirmButton = { RecuroDialogAction("Открыть опции", palette, onOpenOptions) },
        dismissButton = { RecuroDialogAction("Позже", palette, onDismiss, primary = false) }) {
        Text("Для правильной работы напоминаний откройте «Опции» и предоставьте недостающие разрешения. ${access.description}.",
            color = palette.inkSecondary)
    }
}
