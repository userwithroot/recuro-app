package app.recuro

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initMin: Int, onOk: (Int) -> Unit, onDismiss: () -> Unit) {
    val st = rememberTimePickerState(initMin / 60, initMin % 60, true)
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = RecuroTokens.SurfaceHigh,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
        confirmButton = {
            TextButton(onClick = { onOk(st.hour * 60 + st.minute) }) {
                Text("Готово", color = RecuroTokens.InkPrimary, fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = RecuroTokens.InkSecondary)
            }
        },
        text = { TimePicker(st) }
    )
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Опции", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Напоминания, резервные копии и обновления.",
                style = MaterialTheme.typography.bodyMedium,
                color = RecuroTokens.InkSecondary
            )
        }

        OptionSection(title = "Уведомления") {
            OptionRow(
                icon = Icons.Outlined.Notifications,
                title = "Статус уведомлений",
                subtitle = if (enabled) "Активны" else "Отключены в системе",
                valueColor = if (enabled) RecuroTokens.Positive else RecuroTokens.Danger,
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    )
                }
            )
            OptionDivider()
            OptionRow(
                icon = Icons.Outlined.Schedule,
                title = "Время по умолчанию",
                subtitle = "Для новых подписок",
                value = timeText(defMin),
                onClick = { showTime = true }
            )
            OptionDivider()
            OptionRow(
                icon = Icons.Outlined.Notifications,
                title = "Тестовое уведомление",
                subtitle = "Проверить доставку и оформление",
                onClick = { Notifier.show(ctx, 1, "Recuro", "Так будет выглядеть напоминание") }
            )
        }

        OptionSection(title = "Резервная копия") {
            OptionRow(
                icon = Icons.Outlined.Storage,
                title = "Экспортировать ZIP",
                subtitle = "Подписки, логотипы и настройки",
                onClick = { export.launch("recuro-backup.zip") }
            )
            OptionDivider()
            OptionRow(
                icon = Icons.Outlined.Storage,
                title = "Восстановить из ZIP",
                subtitle = "Заменить текущие данные из архива",
                onClick = { restore.launch(arrayOf("*/*")) }
            )
        }

        OptionSection(title = "Обновления") {
            OptionRow(
                icon = Icons.Outlined.CloudDownload,
                title = if (checking) "Проверяем..." else "Проверить обновления",
                subtitle = "Текущая сборка · v$version",
                trailing = {
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = RecuroTokens.InkPrimary
                        )
                    } else {
                        Icon(
                            Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = RecuroTokens.InkSecondary
                        )
                    }
                },
                onClick = {
                    if (!checking) {
                        scope.launch {
                            checking = true
                            msg = null
                            val found = onUpdateCheck()
                            checking = false
                            msg = if (found == null) "Новых обновлений не найдено."
                            else "Доступна версия ${found.version}."
                        }
                    }
                }
            )
            OptionDivider()
            OptionRow(
                icon = Icons.Outlined.Refresh,
                title = "Репозиторий GitHub",
                subtitle = Updater.REPO,
                onClick = {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${Updater.REPO}")))
                }
            )
        }

        AnimatedVisibility(visible = msg != null, enter = fadeIn(), exit = fadeOut()) {
            msg?.let { text ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = RecuroTokens.SurfaceHigh,
                    border = BorderStroke(1.dp, RecuroTokens.Hairline)
                ) {
                    Text(
                        text = text,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = RecuroTokens.InkPrimary
                    )
                }
            }
        }

        Text(
            text = "Recuro · сборка $version",
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            style = MaterialTheme.typography.labelSmall,
            color = RecuroTokens.InkSecondary
        )
    }

    if (showTime) {
        TimeDialog(
            initMin = defMin,
            onOk = { Prefs.setDefaultMin(ctx, it); defMin = it; showTime = false },
            onDismiss = { showTime = false }
        )
    }
}

@Composable
private fun OptionSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = RecuroTokens.InkSecondary
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RecuroTokens.SurfaceContainer,
            border = BorderStroke(1.dp, RecuroTokens.Hairline)
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun OptionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp),
        thickness = 1.dp,
        color = RecuroTokens.Hairline.copy(alpha = 0.65f)
    )
}

@Composable
private fun OptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String? = null,
    valueColor: androidx.compose.ui.graphics.Color = RecuroTokens.InkSecondary,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "option_scale"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(RecuroTokens.SurfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = RecuroTokens.InkPrimary)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RecuroTokens.InkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = valueColor)
        }
        if (value != null) {
            Text(value, style = MaterialTheme.typography.labelMedium, color = RecuroTokens.InkPrimary)
        }
        if (trailing != null) {
            trailing()
        } else if (value == null) {
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = RecuroTokens.InkSecondary
            )
        }
    }
}
