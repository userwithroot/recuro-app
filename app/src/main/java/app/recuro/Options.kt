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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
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

@Composable
fun UserAgreementDialog(
    palette: RecuroPalette,
    showAcceptButton: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    val scroll = rememberScrollState()
    AlertDialog(
        onDismissRequest = { if (!showAcceptButton) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.surfaceHigh,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                "Пользовательское соглашение",
                style = MaterialTheme.typography.titleLarge,
                color = palette.inkPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .heightIn(max = 360.dp)
                    .verticalScroll(scroll)
                    .autoHideVerticalScrollbar(scroll, palette.inkSecondary),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Приложение Recuro полностью бесплатное, не имеет ограничений по функционалу, рекламы и платных подписок.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.inkPrimary
                )
                Text(
                    "1. Локальное хранение данных. Все записи о подписках, логотипы и настройки хранятся локально на вашем устройстве. Разработчик не имеет доступа к вашим данным.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
                Text(
                    "2. Резервные копии. Экспорт и импорт выполняются в формат .recuro по вашей инициативе. Ответственность за сохранность файлов резервных копий несёт пользователь.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
                Text(
                    "3. Напоминания. Доставка уведомлений зависит от настроек энергосбережения и разрешений системы Android.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
                Text(
                    "4. Обновления. Приложение может проверять наличие новых релизов на GitHub и открывать ссылку для загрузки.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
            }
        },
        confirmButton = {
            if (showAcceptButton) {
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.inkPrimary,
                        contentColor = palette.canvas
                    )
                ) { Text("Принять", fontWeight = FontWeight.SemiBold) }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Закрыть", color = palette.inkPrimary)
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initMin: Int, palette: RecuroPalette, onOk: (Int) -> Unit, onDismiss: () -> Unit) {
    val st = rememberTimePickerState(initMin / 60, initMin % 60, true)
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.surfaceHigh,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
        confirmButton = {
            TextButton(onClick = { onOk(st.hour * 60 + st.minute) }) {
                Text("Готово", color = palette.inkPrimary, fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = palette.inkSecondary)
            }
        },
        text = { TimePicker(st) }
    )
}

@Composable
fun OptionsScreen(
    palette: RecuroPalette,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onExport: (Uri) -> Unit,
    onRestore: (Uri) -> Unit,
    onUpdateCheck: suspend () -> Update?
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    var defMin by remember { mutableStateOf(Prefs.defaultMin(ctx)) }
    var showTime by remember { mutableStateOf(false) }
    var showAgreement by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val enabled = Notifier.enabled(ctx)

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        if (it != null) { onExport(it); msg = "Резервная копия (.recuro) сохранена" }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) { onRestore(it); defMin = Prefs.defaultMin(ctx); msg = "Резервная копия восстановлена" }
    }
    val pkgInfo = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }
    val versionCode = remember { PackageInfoCompat.getLongVersionCode(pkgInfo) }
    val versionName = remember { pkgInfo.versionName ?: "1.$versionCode" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .autoHideVerticalScrollbar(scroll, palette.inkSecondary)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Опции", style = MaterialTheme.typography.headlineSmall, color = palette.inkPrimary)
            Text(
                "Оформление, напоминания, резервные копии и обновления.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.inkSecondary
            )
        }

        OptionSection(title = "Оформление", palette = palette) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Palette, contentDescription = null, tint = palette.inkPrimary)
                    Text("Тема приложения", style = MaterialTheme.typography.titleMedium, color = palette.inkPrimary)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = themeMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { onThemeChange(mode) },
                            label = { Text(mode.label, maxLines = 1) },
                            shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.surfaceLow,
                                labelColor = palette.inkSecondary,
                                selectedContainerColor = palette.inkPrimary,
                                selectedLabelColor = palette.canvas
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = palette.hairline
                            )
                        )
                    }
                }
            }
        }

        OptionSection(title = "Уведомления", palette = palette) {
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Notifications,
                title = "Статус уведомлений",
                subtitle = if (enabled) "Активны" else "Отключены в системе",
                valueColor = if (enabled) palette.positive else palette.danger,
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    )
                }
            )
            OptionDivider(palette)
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Schedule,
                title = "Время по умолчанию",
                subtitle = "Для новых подписок",
                value = timeText(defMin),
                onClick = { showTime = true }
            )
            OptionDivider(palette)
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Notifications,
                title = "Тестовое уведомление",
                subtitle = "Проверить доставку и оформление",
                onClick = { Notifier.show(ctx, 1, "Recuro", "Так будет выглядеть напоминание") }
            )
        }

        OptionSection(title = "Резервная копия", palette = palette) {
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Storage,
                title = "Экспортировать .recuro",
                subtitle = "Подписки, логотипы и настройки",
                onClick = { export.launch("recuro-backup.recuro") }
            )
            OptionDivider(palette)
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Storage,
                title = "Восстановить из .recuro",
                subtitle = "Заменить текущие данные из файла",
                onClick = { restore.launch(arrayOf("*/*")) }
            )
        }

        OptionSection(title = "Обновления", palette = palette) {
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.CloudDownload,
                title = if (checking) "Проверяем..." else "Проверить обновления",
                subtitle = "Текущая сборка · $versionCode",
                trailing = {
                    if (checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = palette.inkPrimary
                        )
                    } else {
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = palette.inkSecondary)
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
                            else "Доступна новая версия ${found.version} — откройте окно обновления."
                        }
                    }
                }
            )
            OptionDivider(palette)
            OptionRow(
                palette = palette,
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
                    color = palette.surfaceHigh,
                    border = BorderStroke(1.dp, palette.hairline)
                ) {
                    Text(
                        text = text,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkPrimary
                    )
                }
            }
        }

        OutlinedButton(
            onClick = { showAgreement = true },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, palette.hairline),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.inkPrimary)
        ) {
            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Пользовательское соглашение")
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Recuro версии $versionName (${Updater.RELEASE_DATE})",
                style = MaterialTheme.typography.labelSmall,
                color = palette.inkSecondary
            )
            Text(
                text = "Приложение Recuro полностью бесплатное и не имеет ограничений и платных подписок.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.inkSecondary
            )
        }
    }

    if (showTime) {
        TimeDialog(
            initMin = defMin,
            palette = palette,
            onOk = { Prefs.setDefaultMin(ctx, it); defMin = it; showTime = false },
            onDismiss = { showTime = false }
        )
    }

    if (showAgreement) {
        UserAgreementDialog(
            palette = palette,
            showAcceptButton = false,
            onAccept = { showAgreement = false },
            onDismiss = { showAgreement = false }
        )
    }
}

@Composable
private fun OptionSection(title: String, palette: RecuroPalette, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title.uppercase(),
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = palette.inkSecondary
        )
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surfaceContainer,
            border = BorderStroke(1.dp, palette.hairline)
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

@Composable
private fun OptionDivider(palette: RecuroPalette) {
    HorizontalDivider(
        modifier = Modifier.padding(start = 54.dp),
        thickness = 1.dp,
        color = palette.hairline.copy(alpha = 0.65f)
    )
}

@Composable
private fun OptionRow(
    palette: RecuroPalette,
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String? = null,
    valueColor: androidx.compose.ui.graphics.Color = palette.inkSecondary,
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
                .background(palette.surfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.inkPrimary)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.inkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = valueColor)
        }
        if (value != null) {
            Text(value, style = MaterialTheme.typography.labelMedium, color = palette.inkPrimary)
        }
        if (trailing != null) {
            trailing()
        } else if (value == null) {
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = palette.inkSecondary
            )
        }
    }
}
