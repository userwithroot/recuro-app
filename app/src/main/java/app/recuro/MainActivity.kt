package app.recuro

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent { App(window) }
    }

    override fun onResume() {
        super.onResume()
        runCatching { UpdateDownloader.clearInstalledDownload(this) }
        Reminder.reconcile(this)
    }
}

private fun dateText(d: LocalDate) =
    d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

private fun periodText(p: String) = if (p == "Y") "в год" else "в мес."
private fun daysLeft(d: LocalDate): Long = ChronoUnit.DAYS.between(LocalDate.now(), d).coerceAtLeast(0)

@Composable
private fun GlassBackdrop(palette: RecuroPalette, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(palette.canvas).drawWithCache {
        val radius = size.width.coerceAtLeast(size.height * 0.6f)
        val top = Brush.radialGradient(listOf(palette.glowPrimary, Color.Transparent),
            center = Offset(size.width * 0.18f, size.height * 0.04f), radius = radius)
        val bottom = Brush.radialGradient(listOf(palette.glowSecondary, Color.Transparent),
            center = Offset(size.width * 0.94f, size.height * 0.94f), radius = radius)
        onDrawBehind { drawRect(top); drawRect(bottom) }
    }) { content() }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(window: android.view.Window? = null) {
    val ctx = LocalContext.current
    val subs = remember { mutableStateListOf<Sub>().apply { addAll(Store.load(ctx)) } }
    var themeMode by remember { mutableStateOf(Prefs.themeMode(ctx)) }
    val palette = rememberRecuroPalette(themeMode)
    SideEffect {
        window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !palette.isDark
                isAppearanceLightNavigationBars = !palette.isDark
            }
        }
    }
    var agreementAccepted by remember { mutableStateOf(Prefs.agreementAccepted(ctx)) }

    var tab by rememberSaveable { mutableStateOf(0) }
    // Save only the subscription ID; the current record is loaded from Store.
    var editingId by rememberSaveable { mutableStateOf<Int?>(null) }
    val editing = subs.firstOrNull { it.id == editingId }
    var formKey by rememberSaveable { mutableStateOf(0) }
    var update by remember { mutableStateOf<Update?>(null) }
    var updateDialog by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(Prefs.sortMode(ctx)) }

    // Keep diagnostic state above navigation: the warning must also work on the list/form.
    var reminderAccess by remember(ctx) { mutableStateOf(ReminderAccessStatus.read(ctx)) }
    val refreshReminderAccess = { reminderAccess = ReminderAccessStatus.read(ctx) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, ctx) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshReminderAccess()
        }
        owner.lifecycle.addObserver(observer)
        // These broadcasts also cover permission changes while the app stays visible
        // (e.g. split-screen settings). Background restrictions are refreshed on resume.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refreshReminderAccess()
        }
        val filter = IntentFilter().apply {
            addAction(NotificationManager.ACTION_APP_BLOCK_STATE_CHANGED)
            addAction(NotificationManager.ACTION_NOTIFICATION_CHANNEL_BLOCK_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= 31) {
                addAction(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
            }
        }
        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            ctx.unregisterReceiver(receiver)
        }
    }
    var permissionAttempts by remember { mutableStateOf(Prefs.permissionAttempts(ctx)) }
    var waitingForPermission by rememberSaveable { mutableStateOf(false) }
    var permissionWarningPending by remember { mutableStateOf(Prefs.permissionWarningPending(ctx)) }
    val nextPermission = nextPermissionStep(agreementAccepted, permissionAttempts, reminderAccess)
    fun resolvePermissionReturn() {
        refreshReminderAccess()
        Reminder.reconcile(ctx)
        waitingForPermission = false
    }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { resolvePermissionReturn() }
    val permissionSettingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { resolvePermissionReturn() }
    fun markAttempt(step: PermissionStep) {
        permissionAttempts = permissionAttempts or step.flag
        Prefs.setPermissionAttempts(ctx, permissionAttempts)
    }
    val requestRuntimeNotification = nextPermission == PermissionStep.NOTIFICATIONS && Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    LaunchedEffect(nextPermission, requestRuntimeNotification, waitingForPermission) {
        if (requestRuntimeNotification && !waitingForPermission) {
            waitingForPermission = true
            markAttempt(PermissionStep.NOTIFICATIONS)
            runCatching { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }.onFailure { resolvePermissionReturn() }
        }
    }
    fun dismissPermissionWarning() {
        permissionWarningPending = false
        Prefs.setPermissionWarningPending(ctx, false)
    }
    LaunchedEffect(reminderAccess.hasWarning) {
        if (!reminderAccess.hasWarning && permissionWarningPending) dismissPermissionWarning()
    }
    var showPermissionWarning by remember { mutableStateOf(false) }
    LaunchedEffect(agreementAccepted, permissionWarningPending, reminderAccess.hasWarning) {
        if (agreementAccepted && permissionWarningPending && reminderAccess.hasWarning) {
            // Let the agreement's closing transition finish before showing the reminder.
            delay(RecuroDesign.MotionMillis.toLong() + 40L)
            showPermissionWarning = true
        } else showPermissionWarning = false
    }
    LaunchedEffect(Unit) {
        Notifier.ensureChannel(ctx)
        val found = withContext(Dispatchers.IO) { runCatching { Updater.check(ctx) }.getOrNull() }
        update = found
        if (found != null) {
            updateDialog = true
            Notifier.show(ctx, 9001, "Доступно обновление Recuro", "Вышла версия ${found.version}. Откройте приложение для загрузки.")
        }
    }

    fun upsert(s: Sub): Boolean {
        val i = subs.indexOfFirst { it.id == s.id }
        val previous = subs.getOrNull(i)
        val next = subs.toMutableList().apply { if (i >= 0) set(i, s) else add(s) }
        if (runCatching { Store.save(ctx, next) }.isFailure) {
            android.widget.Toast.makeText(ctx, "Не удалось сохранить подписку", android.widget.Toast.LENGTH_LONG).show()
            return false
        }
        if (i >= 0) subs[i] = s else subs.add(s)
        if (previous != null && (!s.active || previous.remindDay != s.remindDay || previous.remindMin != s.remindMin || previous.period != s.period)) Reminder.forget(ctx, previous)
        Reminder.reconcile(ctx)
        return true
    }
    fun remove(s: Sub): Boolean {
        val next = subs.filterNot { it.id == s.id }
        if (runCatching { Store.save(ctx, next) }.isFailure) {
            android.widget.Toast.makeText(ctx, "Не удалось удалить подписку", android.widget.Toast.LENGTH_LONG).show()
            return false
        }
        subs.removeAll { it.id == s.id }
        Reminder.forget(ctx, s)
        Reminder.reconcile(ctx)
        return true
    }
    fun go(t: Int) { tab = t; editingId = null; formKey++ }

    BackHandler(enabled = tab != 0) { go(0) }

    RecuroTheme(mode = themeMode) {
        UserAgreementDialog(
                palette = palette,
                showAcceptButton = true,
                onAccept = {
                    refreshReminderAccess()
                    permissionWarningPending = reminderAccess.hasWarning
                    Prefs.setPermissionWarningPending(ctx, permissionWarningPending)
                    Prefs.setAgreementAccepted(ctx, true)
                    agreementAccepted = true
                },
                visible = !agreementAccepted && nextPermission == null && !waitingForPermission,
                onDismiss = {}
            )

        // A missing special access is offered with a clear choice before opening system settings.
        nextPermission?.let { step ->
            RecuroDialog(title = step.title, palette = palette, onDismiss = { markAttempt(step) },
                visible = !waitingForPermission && !requestRuntimeNotification,
                confirmButton = { RecuroDialogAction("Открыть настройки", palette, {
                    waitingForPermission = true
                    markAttempt(step)
                    runCatching { permissionSettingsLauncher.launch(permissionSettings(ctx, step)) }
                        .recoverCatching { permissionSettingsLauncher.launch(appDetails(ctx)) }
                        .onFailure { resolvePermissionReturn() }
                }) },
                dismissButton = { RecuroDialogAction("Позже", palette, { markAttempt(step) }, primary = false) }) {
                Text(step.explanation, color = palette.inkSecondary)
            }
        }
        PermissionWarningDialog(palette, reminderAccess,
            visible = showPermissionWarning && permissionWarningPending,
            onDismiss = ::dismissPermissionWarning,
            onOpenOptions = { dismissPermissionWarning(); go(2) })

        update?.let { u ->
                RecuroDialog(
                    title = "Доступно обновление",
                    palette = palette,
                    onDismiss = { updateDialog = false },
                    visible = updateDialog && agreementAccepted && !permissionWarningPending,
                    confirmButton = {
                        TextButton(onClick = {
                            if (runCatching { UpdateDownloader.enqueue(ctx, u.version, u.url) }.isSuccess) {
                                updateDialog = false
                                android.widget.Toast.makeText(ctx, "Загрузка началась", android.widget.Toast.LENGTH_SHORT).show()
                            } else android.widget.Toast.makeText(ctx, "Не удалось начать загрузку", android.widget.Toast.LENGTH_LONG).show()
                        }) { Text("Загрузить", color = palette.accent, fontWeight = FontWeight.SemiBold) }
                    },
                    dismissButton = {
                        TextButton(onClick = { updateDialog = false }) {
                            Text("Позже", color = palette.inkSecondary)
                        }
                    }
                ) {
                    Text(
                        "Вышла версия Recuro (${u.version}). Скачать и установить?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.inkSecondary
                    )
                }
        }

        GlassBackdrop(palette) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.statusBars,
                    title = {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(end = RecuroDesign.ScreenPadding),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val screenTitle = when (tab) {
                                0 -> "Мои подписки"
                                1 -> if (editing != null) "Правка" else "Новая подписка"
                                else -> "Опции"
                            }
                            AnimatedContent(
                                targetState = screenTitle,
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart,
                                transitionSpec = {
                                    fadeIn(recuroMotion(220)) togetherWith fadeOut(recuroMotion(180))
                                },
                                label = "screen_title_transition"
                            ) { title ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (title == "Правка") {
                                        IconButton(
                                            onClick = { go(0) },
                                            modifier = Modifier.size(48.dp).testTag("edit_back")
                                        ) {
                                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Назад",
                                                tint = palette.inkPrimary, modifier = Modifier.size(26.dp))
                                        }
                                    }
                                    Text(title, modifier = Modifier.testTag("screen_title"),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold, color = palette.inkPrimary, maxLines = 2)
                                }
                            }
                            val brandInk = if (palette.isDark) Color.White else palette.inkPrimary
                            Row(
                                modifier = Modifier.graphicsLayer { alpha = 0.82f },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("recuro", style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold, color = brandInk)
                                Box(
                                    modifier = Modifier.size(32.dp)
                                        .border(1.dp, brandInk, RoundedCornerShape(9.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Image(painter = painterResource(R.drawable.ic_stat_recuro),
                                        contentDescription = null, modifier = Modifier.size(28.dp),
                                        colorFilter = ColorFilter.tint(brandInk))
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = palette.surfaceLow
                    )
                )
            },
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RecuroDesign.Panel,
                        color = palette.surfaceHigh,
                        border = BorderStroke(1.dp, glassBorderBrush(palette))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            NavPill(
                                palette = palette,
                                selected = tab == 0,
                                label = "Список",
                                icon = Icons.Outlined.FormatListBulleted,
                                modifier = Modifier.weight(1f),
                                onClick = { go(0) }
                            )
                            NavPill(
                                palette = palette,
                                selected = tab == 1,
                                label = if (editing != null) "Правка" else "Добавить",
                                icon = Icons.Outlined.Add,
                                modifier = Modifier.weight(1f),
                                onClick = { go(1) }
                            )
                            OptionsNavPill(
                                palette = palette,
                                selected = tab == 2,
                                access = reminderAccess,
                                modifier = Modifier.weight(1f),
                                onClick = { go(2) }
                            )
                        }
                    }
                }
            }
        ) { pad ->
            AnimatedContent(
                targetState = tab,
                modifier = Modifier
                    .padding(pad)
                    .fillMaxSize(),
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(
                        animationSpec = recuroMotion(),
                        initialOffsetX = { if (forward) it / 8 else -it / 8 }
                    ) + fadeIn(recuroMotion())) togetherWith (slideOutHorizontally(
                        animationSpec = recuroMotion(),
                        targetOffsetX = { if (forward) -it / 10 else it / 10 }
                    ) + fadeOut(recuroMotion()))
                },
                label = "tab_transition"
            ) { currentTab ->
                when (currentTab) {
                    0 -> ListScreen(subs, palette, sortMode, { sortMode = it; Prefs.setSortMode(ctx, it) }) { editingId = it.id; formKey++; tab = 1 }
                    1 -> key(formKey) {
                        FormScreen(
                            init = editing,
                            palette = palette,
                            onSave = { if (upsert(it)) go(0) },
                            onDelete = editing?.let { e -> { if (remove(e)) go(0) } }
                        )
                    }
                    else -> OptionsScreen(
                        palette = palette,
                        themeMode = themeMode,
                        reminderAccess = reminderAccess,
                        onReminderAccessChanged = refreshReminderAccess,
                        onThemeChange = { mode ->
                            themeMode = mode
                            Prefs.setThemeMode(ctx, mode)
                        },
                        onExport = { Store.export(ctx, it) },
                        onRestore = {
                            if (Store.restore(ctx, it)) {
                                subs.forEach { s -> Reminder.forget(ctx, s) }
                                themeMode = Prefs.themeMode(ctx)
                                sortMode = Prefs.sortMode(ctx)
                                subs.clear(); subs.addAll(Store.load(ctx))
                                Reminder.reconcile(ctx)
                                true
                            } else false
                        },
                        onUpdateCheck = {
                            val found = withContext(Dispatchers.IO) { Updater.check(ctx) }
                            update = found
                            if (found != null) {
                                updateDialog = true
                                Notifier.show(ctx, 9001, "Доступно обновление Recuro", "Вышла версия ${found.version}. Откройте приложение для загрузки.")
                            }
                            found
                        }
                    )
                }
            }
            }
        }
    }
}

@Composable
internal fun OptionsNavPill(
    palette: RecuroPalette,
    selected: Boolean,
    access: ReminderAccessStatus,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) = NavPill(
    palette = palette,
    selected = selected,
    label = "Опции",
    icon = if (access.hasWarning) Icons.Outlined.ErrorOutline else Icons.Outlined.Tune,
    modifier = modifier.testTag("options_nav"),
    // Preserve contrast against the selected pill in either theme.
    iconTint = if (!access.hasWarning) null else if (!selected)
        palette.warning else palette.warningOnAccent,
    diagnosticDescription = access.description,
    onClick = onClick
)

@Composable
private fun NavPill(
    palette: RecuroPalette,
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    iconTint: Color? = null,
    diagnosticDescription: String? = null,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = recuroMotion(RecuroDesign.PressMillis),
        label = "nav_scale"
    )
    val bg by animateColorAsState(if (selected) palette.accent else Color.Transparent, recuroMotion(), label = "nav_background")
    val fg by animateColorAsState(if (selected) palette.onAccent else palette.inkSecondary, recuroMotion(), label = "nav_foreground")
    val isSelected = selected

    Column(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RecuroDesign.Control)
            .background(bg)
            .semantics {
                this.selected = isSelected
                if (diagnosticDescription != null) stateDescription = diagnosticDescription
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .defaultMinSize(minHeight = 52.dp)
            .padding(vertical = 5.dp, horizontal = 4.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = iconTint ?: fg)
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun AnimatedMoney(
    target: Double,
    currency: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    var appeared by remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = recuroMotion(380),
        label = "monthly_total_entrance"
    )
    LaunchedEffect(Unit) { appeared = true }
    AnimatedContent(
        targetState = money(target, currency),
        modifier = modifier.graphicsLayer {
            alpha = progress
            translationY = (1f - progress) * 8.dp.toPx()
        },
        transitionSpec = { fadeIn(recuroMotion()) togetherWith fadeOut(recuroMotion()) },
        label = "monthly_total"
    ) { amount -> Text(amount, style = style, color = color) }
}

@Composable
fun ListScreen(
    subs: List<Sub>,
    palette: RecuroPalette,
    sortMode: SortMode,
    onSortChange: (SortMode) -> Unit,
    onClick: (Sub) -> Unit
) {
    val active = subs.filter { it.active }
    val inactive = subs.filter { !it.active }.sortedBy { it.name.lowercase() }
    var displayedSort by remember { mutableStateOf(sortMode) }
    val sortOpacity = remember { Animatable(1f) }
    LaunchedEffect(sortMode) {
        if (displayedSort != sortMode) {
            sortOpacity.animateTo(0f, recuroMotion(150))
            displayedSort = sortMode
        }
        sortOpacity.animateTo(1f, recuroMotion(220))
    }
    val sorted = when (displayedSort) {
        SortMode.SOON -> active.sortedWith(compareBy({ nextDate(it) }, { it.remindMin }))
        SortMode.LATE -> active.sortedWith(compareBy<Sub>({ nextDate(it) }, { it.remindMin }).reversed())
        SortMode.EXPENSIVE -> active.sortedByDescending { approxRub(it) }
        SortMode.CHEAP -> active.sortedBy { approxRub(it) }
    }
    val monthly = active.groupBy { it.currency }
        .mapValues { (_, l) -> l.sumOf { if (it.period == "Y") it.amount / 12 else it.amount } }
    val order = monthly.keys.sortedWith(compareBy({ it != "RUB" }, { it }))
    val primary = order.firstOrNull() ?: "RUB"
    val perMonth = monthly[primary] ?: 0.0
    val others = order.drop(1).joinToString(" · ") { money(monthly[it] ?: 0.0, it) }
    var showInactive by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    LazyColumn(state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = RecuroDesign.ScreenPadding).glassScrollbar(listState, palette),
        contentPadding = PaddingValues(bottom = RecuroDesign.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(RecuroDesign.Gap)
    ) {
        item(key = "summary") {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .animateContentSize(animationSpec = recuroMotion()),
            shape = RecuroDesign.Panel,
            color = palette.surfaceContainer,
            border = BorderStroke(1.dp, glassBorderBrush(palette))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AnimatedMoney(
                        target = perMonth,
                        currency = primary,
                        style = MaterialTheme.typography.headlineLarge,
                        color = palette.inkPrimary,
                        modifier = Modifier.weight(1f, fill = false).testTag("monthly_total")
                    )
                    Text(
                        "/ месяц",
                        modifier = Modifier.padding(bottom = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkSecondary
                    )
                }
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Ещё: $others", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                }
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = palette.hairline.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                var detailsAppeared by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { delay(260); detailsAppeared = true }
                val detailsOpacity by animateFloatAsState(
                    targetValue = if (detailsAppeared) 1f else 0f,
                    animationSpec = recuroMotion(380), label = "summary_details_entrance"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().graphicsLayer {
                        alpha = detailsOpacity
                        translationY = (1f - detailsOpacity) * 8.dp.toPx()
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = "${active.size} ${subscriptionWord(active.size)}",
                        transitionSpec = { fadeIn(recuroMotion()) togetherWith fadeOut(recuroMotion()) },
                        label = "subscription_count"
                    ) { count -> Text(count, style = MaterialTheme.typography.labelMedium, color = palette.inkPrimary) }
                    AnimatedContent(
                        targetState = "≈ ${money(perMonth * 12, primary)} / год",
                        transitionSpec = { fadeIn(recuroMotion()) togetherWith fadeOut(recuroMotion()) },
                        label = "annual_total"
                    ) { total -> Text(total, style = MaterialTheme.typography.labelMedium, color = palette.inkSecondary) }
                }
            }
        }

        }
        item(key = "list_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Активные", style = MaterialTheme.typography.titleLarge, color = palette.inkPrimary)
            Box {
                TextButton(onClick = { sortMenu = true }, modifier = Modifier.testTag("sort_menu_button"), shape = RecuroDesign.Control) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        contentDescription = "Сортировка",
                        modifier = Modifier.size(18.dp),
                        tint = palette.inkSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(sortMode.label, style = MaterialTheme.typography.labelMedium, color = palette.inkSecondary)
                }
                RecuroMenu(sortMenu, palette, { sortMenu = false }) {
                    SortMode.entries.forEach { m ->
                        RecuroMenuItem((if (m == sortMode) "✓ " else "") + m.label,
                            m == sortMode, sortMenu, palette) { onSortChange(m); sortMenu = false }
                    }
                }
            }
        }
        }
        if (subs.isEmpty()) {
            item(key = "empty") {
            Box(
                modifier = Modifier.fillMaxWidth().heightIn(min = 180.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = palette.surfaceContainer,
                        border = BorderStroke(1.dp, glassBorderBrush(palette))
                    ) {
                        Icon(
                            Icons.Outlined.FormatListBulleted,
                            contentDescription = null,
                            modifier = Modifier.padding(16.dp).size(26.dp),
                            tint = palette.inkSecondary
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Пока ничего нет", style = MaterialTheme.typography.titleMedium, color = palette.inkPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Добавьте первую подписку во вкладке «Добавить».",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
            }
            }
        } else {
                if (active.isEmpty()) {
                    item(key = "no_active") {
                        Text(
                            "Активных подписок нет.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                    }
                }
                items(sorted, key = { "a${it.id}" }) { s ->
                    Box(Modifier.graphicsLayer { alpha = sortOpacity.value }) {
                        SubCard(s, palette, false) { onClick(s) }
                    }
                }
                if (inactive.isNotEmpty()) {
                    item(key = "inactive_header") {
                        RecuroClickableCard(palette = palette, onClick = { showInactive = !showInactive },
                            modifier = Modifier.fillMaxWidth(), color = palette.surfaceLow) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Деактивированные · ${inactive.size}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.inkSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    if (showInactive) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = palette.inkSecondary
                                )
                            }
                        }
                    }
                    if (showInactive) {
                        items(inactive, key = { "i${it.id}" }) { s -> SubCard(s, palette, true) { onClick(s) } }
                    }
                }
        }
    }
}

@Composable
private fun SubCard(s: Sub, palette: RecuroPalette, gray: Boolean, onClick: () -> Unit) {
    val date = nextDate(s)
    val days = daysLeft(date)
    RecuroClickableCard(palette = palette, onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Logo(s.logo, 48, palette, gray)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    s.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (gray) palette.inkSecondary else palette.inkPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (gray) "Не активна" else dateText(date),
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.inkSecondary
                )
                if (!gray) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (days) {
                            0L -> "Сегодня"
                            1L -> "Завтра"
                            else -> "Через $days дн."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (days <= 10) palette.danger else palette.inkSecondary
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    money(s.amount, s.currency),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (gray) palette.inkSecondary else palette.inkPrimary
                )
                Text(periodText(s.period), style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = palette.inkSecondary
            )
        }
    }
}

private fun subscriptionWord(n: Int) = when {
    n % 10 == 1 && n % 100 != 11 -> "подписка"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "подписки"
    else -> "подписок"
}

@Composable
fun Logo(name: String?, size: Int, palette: RecuroPalette = RecuroTokens.Dark, gray: Boolean = false) {
    val ctx = LocalContext.current
    val bmp = remember(name) { name?.let { BitmapFactory.decodeFile(Store.logoFile(ctx, it).path)?.asImageBitmap() } }
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RecuroDesign.Control)
            .background(palette.surfaceHigh)
            .border(1.dp, palette.hairline, RecuroDesign.Control),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bmp,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alpha = if (gray) 0.7f else 1f,
                colorFilter = if (gray) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) else null
            )
        } else {
            Icon(Icons.Outlined.Image, contentDescription = null, tint = palette.inkSecondary)
        }
    }
}

@Composable
private fun LogoChoice(palette: RecuroPalette, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RecuroDesign.Control)
            .clickable(onClick = onClick)
            .heightIn(min = RecuroDesign.Touch)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.inkPrimary)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.inkPrimary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScreen(init: Sub?, palette: RecuroPalette = RecuroTokens.Dark, onSave: (Sub) -> Unit, onDelete: (() -> Unit)?) {
    val ctx = LocalContext.current
    val scroll = rememberScrollState()
    var name by rememberSaveable { mutableStateOf(init?.name ?: "") }
    var amount by rememberSaveable {
        mutableStateOf(init?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "")
    }
    var day by rememberSaveable { mutableStateOf(init?.remindDay ?: LocalDate.now().plusDays(1).toEpochDay()) }
    var min by rememberSaveable { mutableStateOf(init?.remindMin ?: Prefs.defaultMin(ctx)) }
    var period by rememberSaveable { mutableStateOf(init?.period ?: "M") }
    var logo by rememberSaveable { mutableStateOf(init?.logo) }
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var dateSession by rememberSaveable { mutableStateOf(0) }
    var timeSession by rememberSaveable { mutableStateOf(0) }
    var currency by rememberSaveable { mutableStateOf(init?.currency ?: "RUB") }
    var active by rememberSaveable { mutableStateOf(init?.active ?: true) }
    var remindDayBefore by rememberSaveable { mutableStateOf(init?.remindDayBefore ?: false) }
    var showCur by rememberSaveable { mutableStateOf(false) }
    var showLogoMenu by rememberSaveable { mutableStateOf(false) }
    var showLink by rememberSaveable { mutableStateOf(false) }
    var link by rememberSaveable { mutableStateOf("") }
    var linkError by rememberSaveable { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Store.saveLogo(ctx, uri)?.let { logo = it }
    }

    val fieldColors = recuroFieldColors(palette)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .glassScrollbar(scroll, palette)
            .verticalScroll(scroll)
            .padding(horizontal = RecuroDesign.ScreenPadding, vertical = RecuroDesign.Gap),
        verticalArrangement = Arrangement.spacedBy(RecuroDesign.Gap)
    ) {
        RecuroClickableCard(palette, { showLogoMenu = true }, Modifier.fillMaxWidth().testTag("service_logo")) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Logo(logo, 60, palette)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Логотип сервиса", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.inkPrimary)
                    Text(
                        "Нажмите, чтобы выбрать изображение",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.inkSecondary
                    )
                }
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = palette.inkSecondary)
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Название") },
            singleLine = true,
            shape = RecuroDesign.Control,
            colors = fieldColors
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it },
                modifier = Modifier.weight(1f),
                label = { Text("Стоимость") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RecuroDesign.Control,
                colors = fieldColors
            )
            Box(modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(
                    onClick = { showCur = true },
                    modifier = Modifier.heightIn(min = 56.dp),
                    shape = RecuroDesign.Control,
                    border = BorderStroke(1.dp, glassBorderBrush(palette)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.surfaceContainer,
                        contentColor = palette.inkPrimary
                    )
                ) {
                    Text("${curOf(currency).symbol} $currency")
                    val arrowRot by animateFloatAsState(
                        targetValue = if (showCur) 180f else 0f,
                        animationSpec = recuroMotion(),
                        label = "cur_arrow"
                    )
                    Icon(
                        Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = arrowRot }
                    )
                }
                CurrencyMenu(
                    expanded = showCur,
                    selected = currency,
                    palette = palette,
                    onDismissRequest = { showCur = false },
                    onSelect = { currency = it; showCur = false }
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth().testTag("payment_date_time"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { dateSession++; showDate = true },
                modifier = Modifier.weight(1.4f).heightIn(min = RecuroDesign.Touch).testTag("date_button"),
                shape = RecuroDesign.Control,
                contentPadding = PaddingValues(horizontal = 10.dp),
                border = BorderStroke(1.dp, glassBorderBrush(palette)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.surfaceContainer, contentColor = palette.inkPrimary)
            ) { Text(LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("ru"))), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            OutlinedButton(
                onClick = { timeSession++; showTime = true },
                modifier = Modifier.weight(1f).heightIn(min = RecuroDesign.Touch).testTag("time_button"),
                shape = RecuroDesign.Control,
                border = BorderStroke(1.dp, glassBorderBrush(palette)),
                colors = ButtonDefaults.outlinedButtonColors(containerColor = palette.surfaceContainer, contentColor = palette.inkPrimary)
            ) { Text(timeText(min)) }
        }

        Row(modifier = Modifier.fillMaxWidth().testTag("payment_period"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = period == "M",
                onClick = { period = "M" },
                label = { Text("Каждый месяц", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                modifier = Modifier.weight(1f).heightIn(min = RecuroDesign.Touch),
                shape = RecuroDesign.Control,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surfaceContainer,
                    labelColor = palette.inkSecondary,
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.onAccent
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = period == "M",
                    borderColor = palette.hairline
                )
            )
            FilterChip(
                selected = period == "Y",
                onClick = { period = "Y" },
                label = { Text("Каждый год", modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                modifier = Modifier.weight(1f).heightIn(min = RecuroDesign.Touch),
                shape = RecuroDesign.Control,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surfaceContainer,
                    labelColor = palette.inkSecondary,
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.onAccent
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = period == "Y",
                    borderColor = palette.hairline
                )
            )
        }

        RecuroToggleCard(title = "Напоминать заранее",
            subtitle = "Доставлять и в дату, и за сутки до даты", checked = remindDayBefore,
            onCheckedChange = { remindDayBefore = it }, palette = palette,
            modifier = Modifier.testTag("payment_early_reminder"))

        if (init != null) {
            RecuroToggleCard(title = "Подписка активна",
                subtitle = if (active) "Напоминания включены" else "Скрыта из основного списка, без напоминаний",
                checked = active, onCheckedChange = { active = it }, palette = palette)
        }

        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                onSave(
                    Sub(
                        init?.id ?: Random.nextInt(1, Int.MAX_VALUE),
                        name.trim(),
                        amount.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        day,
                        logo,
                        period,
                        min,
                        currency,
                        active,
                        remindDayBefore
                    )
                )
            },
            enabled = name.isNotBlank() && amount.replace(',', '.').toDoubleOrNull()?.let { it.isFinite() && it > 0.0 } == true,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RecuroDesign.Control,
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.accent,
                contentColor = palette.onAccent,
                disabledContainerColor = palette.surfaceHigh,
                disabledContentColor = palette.inkSecondary
            )
        ) { Text("Сохранить", fontWeight = FontWeight.SemiBold) }

        if (onDelete != null) {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth(),
                shape = RecuroDesign.Control,
                colors = ButtonDefaults.textButtonColors(contentColor = palette.danger)
            ) { Text("Удалить подписку") }
        }
        Spacer(Modifier.height(12.dp))
    }

    RecuroDialog(title = "Логотип сервиса", palette = palette, onDismiss = { showLogoMenu = false }, visible = showLogoMenu) {
            LogoChoice(palette, Icons.Outlined.PhotoLibrary, "Выбрать из галереи") {
                showLogoMenu = false
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            LogoChoice(palette, Icons.Outlined.Link, "Вставить по ссылке") {
                showLogoMenu = false; linkError = null; showLink = true
            }
            if (logo != null) {
                LogoChoice(palette, Icons.Outlined.Close, "Убрать логотип") {
                    logo = null; showLogoMenu = false
                }
            }
    }
    RecuroDialog(title = "Логотип по ссылке", palette = palette, onDismiss = { if (!loading) showLink = false },
            visible = showLink, dismissible = !loading,
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = link,
                        onValueChange = { link = it; linkError = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Ссылка на изображение") },
                        singleLine = true,
                        enabled = !loading,
                        shape = RecuroDesign.Control,
                        colors = fieldColors
                    )
                    TextButton(onClick = {
                        clipboard.getText()?.text?.let { link = it.trim(); linkError = null }
                    }) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.inkPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Вставить из буфера", color = palette.accent)
                    }
                    linkError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.danger) }
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.accent)
                    }
                }
            },
            confirmButton = {
                RecuroDialogAction("Загрузить", palette, enabled = link.isNotBlank() && !loading, onClick = {
                        loading = true
                        linkError = null
                        scope.launch {
                            val n = withContext(Dispatchers.IO) { Store.downloadLogo(ctx, link) }
                            loading = false
                            if (n != null) {
                                logo = n; showLink = false; link = ""
                            } else {
                                linkError = "Не удалось загрузить изображение. Проверьте ссылку."
                            }
                        }
                    }
                )
            },
            dismissButton = { RecuroDialogAction("Отмена", palette, { if (!loading) showLink = false }, primary = false, enabled = !loading) }
        )

    key(dateSession) { RecuroDateDialog(day, palette, showDate, { day = it; showDate = false }, { showDate = false }) }
    key(timeSession) { TimeDialog(min, palette, { min = it; showTime = false }, visible = showTime) { showTime = false } }
}
