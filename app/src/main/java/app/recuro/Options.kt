package app.recuro

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.pm.PackageInfoCompat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initMin: Int, onOk: (Int) -> Unit, onDismiss: () -> Unit) {
    val st = rememberTimePickerState(initMin / 60, initMin % 60, true)
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        confirmButton = { TextButton({ onOk(st.hour * 60 + st.minute) }) { Text("ОК") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } },
        text = { TimePicker(st) }
    )
}

@Composable
fun OptionsScreen(onExport: (Uri) -> Unit, onRestore: (Uri) -> Unit) {
    val ctx = LocalContext.current
    var defMin by remember { mutableStateOf(Prefs.defaultMin(ctx)) }
    var showTime by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    val enabled = Notifier.enabled(ctx)

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) { onExport(it); msg = "Бэкап сохранён" }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) { onRestore(it); defMin = Prefs.defaultMin(ctx); msg = "Бэкап загружен" }
    }
    val version = remember {
        PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Опции", style = MaterialTheme.typography.titleLarge)

        Text("Уведомления", style = MaterialTheme.typography.titleMedium)
        Text(if (enabled) "Уведомления разрешены" else "Уведомления выключены. Включите их в настройках, иначе напоминания не придут.")
        OutlinedButton({
            ctx.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            )
        }, Modifier.fillMaxWidth()) { Text("Настройки уведомлений системы") }
        OutlinedButton({
            Notifier.show(ctx, 1, "Recuro", "Так будет выглядеть напоминание")
        }, Modifier.fillMaxWidth()) { Text("Отправить тестовое уведомление") }
        OutlinedButton({ showTime = true }, Modifier.fillMaxWidth()) {
            Text("Время по умолчанию: ${timeText(defMin)}")
        }

        HorizontalDivider()
        Text("Резервная копия", style = MaterialTheme.typography.titleMedium)
        Text("В один zip-файл сохраняются подписки (лого, названия, суммы, даты, время, частота) и настройки.")
        Button({ export.launch("recuro-backup.zip") }, Modifier.fillMaxWidth()) { Text("Сохранить бэкап") }
        OutlinedButton({ restore.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Загрузить бэкап") }
        msg?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

        HorizontalDivider()
        Text("Recuro · версия $version", style = MaterialTheme.typography.bodySmall)
    }

    if (showTime) TimeDialog(defMin, { Prefs.setDefaultMin(ctx, it); defMin = it; showTime = false }) { showTime = false }
}
