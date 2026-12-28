package app.recuro

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.app.ActivityManager
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import androidx.compose.material.icons.outlined.Lock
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

private val AGREEMENT_TEXT = listOf(
    "Приложение Recuro полностью бесплатное: в нём нет рекламы, платных функций и подписок. Используя Приложение, вы соглашаетесь с условиями ниже.",
    "1. Назначение. Recuro помогает вести список ваших подписок и напоминает о предстоящих платежах. Приложение не списывает деньги, не подключается к банковским счетам и не оформляет и не отменяет подписки в сторонних сервисах.",
    "2. Данные. Все записи о подписках, логотипы и настройки хранятся только на вашем устройстве. Вы сами отвечаете за точность введённых сумм, валют и дат.",
    "3. Резервные копии. Создание и восстановление копии выполняются только по вашему действию. Вы отвечаете за хранение файла копии. При восстановлении текущие данные заменяются данными из файла.",
    "4. Уведомления. Напоминания приходят через систему Android. Их своевременная доставка зависит от разрешений, режима энергосбережения и настроек вашего устройства.",
    "5. Обновления и интернет. Приложение может обращаться к GitHub, чтобы проверить новую версию, и загружать изображение по ссылке, которую вы укажете. Установка обновлений происходит только по вашему подтверждению.",
    "6. Отказ от гарантий. Приложение предоставляется «как есть». Разработчик не гарантирует бесперебойную работу и не несёт ответственности за пропущенные платежи или убытки, возникшие из-за неполученного напоминания.",
    "7. Допустимое использование. Запрещается использовать Приложение в противоправных целях. Загружая логотипы, вы подтверждаете, что вправе использовать эти изображения.",
    "8. Изменения. Условия могут обновляться вместе с новыми версиями Приложения. Продолжая пользоваться Приложением, вы принимаете актуальную редакцию.",
    "Связь с разработчиком: github.com/userwithroot/recuro-app (раздел Issues)."
)

private val PRIVACY_TEXT = listOf(
    "Политика конфиденциальности Recuro. Редакция: декабрь 2026. Коротко: Recuro не собирает, не передаёт и не продаёт ваши личные данные.",
    "1. Какие данные есть в Приложении. Названия подписок, суммы, валюты, даты и время напоминаний, выбранные логотипы и настройки (тема, время по умолчанию, сортировка).",
    "2. Где они хранятся. В закрытом хранилище Приложения на устройстве. Если вы включили системное резервное копирование Android, ОС может хранить резервную копию в вашем аккаунте Google. Разработчик не имеет доступа к данным: у Приложения нет аккаунтов и собственных серверов.",
    "3. Что не собирается. Аналитика, рекламные идентификаторы, геолокация, контакты, данные платёжных карт и банковских счетов. Приложение их не запрашивает и не использует.",
    "4. Интернет-запросы. Приложение обращается только к GitHub (api.github.com), чтобы узнать о новой версии, и к адресу изображения, который вы сами указали при добавлении логотипа. В этих запросах не передаются ваши подписки и личные данные. Как и любой сервер, GitHub или сайт с картинкой могут видеть технические данные соединения, например IP-адрес.",
    "5. Разрешения. Уведомления: чтобы присылать напоминания. Точные будильники: чтобы напоминания приходили вовремя. Интернет: для проверки обновлений и загрузки логотипа по ссылке. Автозапуск после перезагрузки: чтобы восстановить напоминания. Доступ к фото и файлам не запрашивается: изображение выбирается через системное окно выбора.",
    "6. Резервные копии. Файл копии создаётся по вашему запросу и сохраняется там, где вы укажете. Он содержит все ваши подписки и логотипы и не шифруется, поэтому храните его в надёжном месте и не передавайте посторонним.",
    "7. Удаление данных. Локальные данные удаляются при удалении Приложения или очистке его данных в настройках Android. Отдельную подписку можно удалить в её карточке. Созданными резервными копиями пользователь управляет отдельно.",
    "8. Дети. Приложение не собирает персональные данные, в том числе данные детей.",
    "9. Изменения политики. При изменениях будет обновлена дата редакции. Актуальный текст всегда доступен в этом разделе.",
    "Вопросы по конфиденциальности: github.com/userwithroot/recuro-app (раздел Issues)."
)

@Composable
fun LegalDialog(
    title: String,
    paragraphs: List<String>,
    palette: RecuroPalette,
    showAcceptButton: Boolean,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!showAcceptButton) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = palette.surfaceHigh,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = palette.inkPrimary) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                paragraphs.forEachIndexed { i, p ->
                    if (i == 0) {
                        Text(p, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = palette.inkPrimary)
                    } else {
                        Text(p, style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                    }
                }
            }
        },
        confirmButton = {
            if (showAcceptButton) {
                Button(
                    onClick = onAccept,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.inkPrimary, contentColor = palette.canvas)
                ) { Text("Принять", fontWeight = FontWeight.SemiBold) }
            } else {
                TextButton(onClick = onDismiss) { Text("Закрыть", color = palette.inkPrimary) }
            }
        }
    )
}

@Composable
fun UserAgreementDialog(palette: RecuroPalette, showAcceptButton: Boolean, onAccept: () -> Unit, onDismiss: () -> Unit) {
    LegalDialog("Пользовательское соглашение", AGREEMENT_TEXT, palette, showAcceptButton, onAccept, onDismiss)
}

@Composable
fun PrivacyPolicyDialog(palette: RecuroPalette, onDismiss: () -> Unit) {
    LegalDialog("Политика конфиденциальности", PRIVACY_TEXT, palette, false, {}, onDismiss)
}

@Composable
fun RecuroDialog(
    title: String,
    palette: RecuroPalette,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit = {
        TextButton(onClick = onDismiss) { Text("Закрыть", color = palette.inkSecondary) }
    },
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.84f)
                .widthIn(max = 340.dp),
            shape = RoundedCornerShape(24.dp),
            color = palette.surfaceHigh,
            border = BorderStroke(1.dp, glassBorderBrush(palette)),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.inkPrimary)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), content = content)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                        Spacer(Modifier.width(6.dp))
                    }
                    confirmButton()
                }
            }
        }
    }
}

@Composable
fun ThemeDialog(current: ThemeMode, palette: RecuroPalette, onSelect: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    RecuroDialog(title = "Тема приложения", palette = palette, onDismiss = onDismiss) {
        ThemeMode.entries.forEach { mode ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(mode) }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = mode == current,
                    onClick = { onSelect(mode) },
                    colors = RadioButtonDefaults.colors(
                        selectedColor = palette.inkPrimary,
                        unselectedColor = palette.inkSecondary
                    )
                )
                Spacer(Modifier.width(4.dp))
                Text(mode.label, style = MaterialTheme.typography.bodyMedium, color = palette.inkPrimary)
            }
        }
    }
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = palette.inkSecondary) } },
        text = { TimePicker(st) }
    )
}

private fun buildMonthText(ctx: Context): String = try {
    java.time.YearMonth.parse(ctx.getString(R.string.build_month))
        .format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy", java.util.Locale("ru")))
} catch (e: Exception) { "" }

@Composable
fun OptionsScreen(
    palette: RecuroPalette,
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onExport: (Uri) -> Boolean,
    onRestore: (Uri) -> Boolean,
    onUpdateCheck: suspend () -> Update?
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var alertSound by remember { mutableStateOf(Prefs.alertSound(ctx)) }
    var showSound by remember { mutableStateOf(false) }
    var defaultMin by remember { mutableStateOf(Prefs.defaultMin(ctx)) }
    var showDefaultTime by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showAgreement by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(Notifier.enabled(ctx)) }
    var exact by remember { mutableStateOf(Reminder.exactAllowed(ctx)) }
    var completedUpdate by remember { mutableStateOf(runCatching { UpdateDownloader.completedId(ctx) }.getOrNull()) }
    var restricted by remember { mutableStateOf(ctx.getSystemService(ActivityManager::class.java).isBackgroundRestricted) }
    var unrestricted by remember { mutableStateOf(ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                enabled = Notifier.enabled(ctx)
                exact = Reminder.exactAllowed(ctx)
                completedUpdate = runCatching { UpdateDownloader.completedId(ctx) }.getOrNull()
                restricted = ctx.getSystemService(ActivityManager::class.java).isBackgroundRestricted
                unrestricted = ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        if (it != null) android.widget.Toast.makeText(ctx, if (onExport(it)) "Резервная копия сохранена" else "Не удалось сохранить копию", android.widget.Toast.LENGTH_SHORT).show()
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) {
            val ok = onRestore(it)
            if (ok) { alertSound = Prefs.alertSound(ctx); defaultMin = Prefs.defaultMin(ctx); enabled = Notifier.enabled(ctx) }
            android.widget.Toast.makeText(ctx, if (ok) "Резервная копия восстановлена" else "Не удалось восстановить: проверьте файл", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val pkgInfo = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }
    val versionCode = remember { PackageInfoCompat.getLongVersionCode(pkgInfo) }
    val versionName = remember { pkgInfo.versionName ?: "1.$versionCode" }
    val buildMonth = remember { buildMonthText(ctx) }
    val versionLine = "Recuro версии $versionName" + if (buildMonth.isNotBlank()) " ($buildMonth)" else ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Palette,
                title = "Тема приложения",
                subtitle = themeMode.label,
                onClick = { showTheme = true }
            )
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
            if (Build.VERSION.SDK_INT >= 31) {
                OptionRow(
                    palette = palette,
                    icon = Icons.Outlined.Schedule,
                    title = "Точные напоминания",
                    subtitle = if (exact) "Разрешены" else "ОС может задерживать уведомления",
                    valueColor = if (exact) palette.positive else palette.danger,
                    onClick = {
                        val intent = if (!exact && Build.VERSION.SDK_INT <= 32)
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
                            else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        runCatching { ctx.startActivity(intent) }
                    }
                )
            }
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Schedule,
                title = "Фоновая работа",
                subtitle = when {
                    restricted -> "Ограничена: напоминания могут задерживаться"
                    unrestricted -> "Без ограничений батареи"
                    else -> "Оптимизация батареи включена"
                },
                valueColor = if (restricted) palette.danger else palette.inkSecondary,
                onClick = { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
            )
            Text("На Samsung для стабильной доставки исключите Recuro из списка спящих приложений, если уведомления запаздывают. Android не гарантирует доставку при принудительном ограничении фоновой работы.", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Notifications,
                title = "Звук уведомления",
                subtitle = alertSound.label,
                onClick = { showSound = true }
            )
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Schedule,
                title = "Время по умолчанию",
                subtitle = "${timeText(defaultMin)} для новых подписок",
                onClick = { showDefaultTime = true }
            )
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Notifications,
                title = "Тестовое уведомление",
                subtitle = "Проверить доставку и оформление",
                onClick = {
                    if (!Notifier.show(ctx, 1, "Recuro", "Так будет выглядеть напоминание"))
                        android.widget.Toast.makeText(ctx, "Разрешите уведомления в настройках Android", android.widget.Toast.LENGTH_LONG).show()
                }
            )
        }

        OptionSection(title = "Резервная копия", palette = palette) {
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Storage,
                title = "Создать резервную копию",
                subtitle = "Подписки, логотипы и настройки",
                onClick = { export.launch("recuro-backup.recuro") }
            )
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Storage,
                title = "Восстановить из копии",
                subtitle = "Заменить текущие данные из файла",
                onClick = { restore.launch(arrayOf("*/*")) }
            )
        }

        OptionSection(title = "Обновления", palette = palette) {
            completedUpdate?.let { id ->
                OptionRow(palette = palette, icon = Icons.Outlined.CloudDownload,
                    title = "Установить скачанное обновление", subtitle = "Открыть системный установщик",
                    onClick = { runCatching { UpdateDownloader.promptInstall(ctx, id) } })
            }
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.CloudDownload,
                title = if (checking) "Проверяем..." else "Проверить обновления",
                subtitle = versionLine,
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
                            try {
                                val found = onUpdateCheck()
                                if (found == null) android.widget.Toast.makeText(ctx, "Обновлений нет", android.widget.Toast.LENGTH_SHORT).show()
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (_: Exception) { android.widget.Toast.makeText(ctx, "Не удалось проверить обновления. Проверьте интернет.", android.widget.Toast.LENGTH_LONG).show() }
                            finally { checking = false }
                        }
                    }
                }
            )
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

        OptionSection(title = "О приложении", palette = palette) {
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Description,
                title = "Пользовательское соглашение",
                subtitle = "Условия использования",
                onClick = { showAgreement = true }
            )
            OptionRow(
                palette = palette,
                icon = Icons.Outlined.Lock,
                title = "Политика конфиденциальности",
                subtitle = "Как мы обращаемся с данными",
                onClick = { showPrivacy = true }
            )
        }

        Spacer(Modifier.height(8.dp))
    }

    if (showTheme) {
        ThemeDialog(themeMode, palette, { onThemeChange(it); showTheme = false }) { showTheme = false }
    }
    if (showDefaultTime) {
        TimeDialog(defaultMin, palette, { min ->
            Prefs.setDefaultMin(ctx, min); defaultMin = min; showDefaultTime = false
        }, { showDefaultTime = false })
    }
    if (showSound) {
        RecuroDialog(title = "Звук уведомления", palette = palette, onDismiss = { showSound = false }) {
            AlertSound.entries.forEach { s ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            Prefs.setAlertSound(ctx, s)
                            alertSound = s
                            Notifier.ensureChannel(ctx)
                            enabled = Notifier.enabled(ctx)
                            Reminder.reconcile(ctx)
                            showSound = false
                        }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = s == alertSound,
                        onClick = {
                            Prefs.setAlertSound(ctx, s)
                            alertSound = s
                            Notifier.ensureChannel(ctx)
                            enabled = Notifier.enabled(ctx)
                            Reminder.reconcile(ctx)
                            showSound = false
                        },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = palette.inkPrimary,
                            unselectedColor = palette.inkSecondary
                        )
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(s.label, style = MaterialTheme.typography.bodyMedium, color = palette.inkPrimary)
                }
            }
        }
    }
    if (showAgreement) {
        UserAgreementDialog(palette, false, { showAgreement = false }) { showAgreement = false }
    }
    if (showPrivacy) {
        PrivacyPolicyDialog(palette) { showPrivacy = false }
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
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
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
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RoundedCornerShape(20.dp),
        color = palette.surfaceContainer,
        border = BorderStroke(1.dp, glassBorderBrush(palette))
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
}
