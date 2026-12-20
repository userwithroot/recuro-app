package app.recuro

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initMin: Int, onOk: (Int) -> Unit, onDismiss: () -> Unit) {
    val st = rememberTimePickerState(initMin / 60, initMin % 60, true)
    AlertDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false),
        confirmButton = { TextButton({ onOk(st.hour * 60 + st.minute) }) { Text("Готово") } },
        dismissButton = { TextButton(onDismiss) { Text("Отмена") } }, text = { TimePicker(st) })
}

@Composable
fun OptionsScreen(
    onExport: (Uri) -> Unit,
    onRestore: (Uri) -> Unit,
    onUpdateCheck: suspend () -> Update?
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var defMin by remember { mutableStateOf(Prefs.defaultMin(ctx)) }
    var showTime by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val enabled = Notifier.enabled(ctx)

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) { onExport(it); msg = "Резервная копия сохранена" }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) { onRestore(it); defMin = Prefs.defaultMin(ctx); msg = "Резервная копия восстановлена" }
    }
    val version = remember {
        PackageInfoCompat.getLongVersionCode(ctx.packageManager.getPackageInfo(ctx.packageName, 0))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Опции", style = MaterialTheme.typography.headlineSmall)
        Text("Настройте напоминания, резервные копии и обновления.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        OptionGroup(title = "Уведомления", icon = { Icon(Icons.Default.Notifications, null) }) {
            Text(if (enabled) "Уведомления включены" else "Уведомления отключены",
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error)
            Text("Разрешите уведомления в системе, чтобы не пропускать даты оплаты.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton({
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Настройки уведомлений") }
            OutlinedButton({ Notifier.show(ctx, 1, "Recuro", "Так будет выглядеть напоминание") },
                Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Тестовое уведомление") }
            OutlinedButton({ showTime = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Время напоминания по умолчанию · ${timeText(defMin)}")
            }
        }

        OptionGroup(title = "Резервная копия", icon = { Icon(Icons.Default.Storage, null) }) {
            Text("Сохраните подписки, логотипы и настройки в один ZIP-файл. Его можно использовать для переноса данных.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button({ export.launch("recuro-backup.zip") }, Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)) { Text("Создать резервную копию") }
            OutlinedButton({ restore.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)) { Text("Восстановить из копии") }
        }

        OptionGroup(title = "Обновления", icon = { Icon(Icons.Default.Refresh, null) }) {
            Text("Текущая версия: $version", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(onClick = {
                scope.launch {
                    checking = true
                    msg = null
                    val found = onUpdateCheck()
                    checking = false
                    msg = if (found == null) "Новых обновлений не найдено или сервер недоступен."
                    else "Доступна версия ${found.version} — откройте предложение об обновлении."
                }
            }, enabled = !checking, modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)) {
                if (checking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.CloudDownload, null)
                Spacer(Modifier.width(8.dp))
                Text(if (checking) "Проверяем..." else "Проверить обновления")
            }
            OutlinedButton({
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${Updater.REPO}")))
            }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Text("Открыть репозиторий GitHub")
            }
        }

        msg?.let {
            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(12.dp)) {
                Text(it, Modifier.fillMaxWidth().padding(12.dp), color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Text("Recuro · версия $version", Modifier.fillMaxWidth().padding(top = 4.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (showTime) TimeDialog(defMin, { Prefs.setDefaultMin(ctx, it); defMin = it; showTime = false }) { showTime = false }
}

@Composable
private fun OptionGroup(title: String, icon: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                icon()
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}
