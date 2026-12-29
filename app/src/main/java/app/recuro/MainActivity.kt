package app.recuro

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.LocalIndication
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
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
        setContent { App() }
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(palette.glowPrimary, Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(220f, 90f),
                        radius = 780f
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(320.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(palette.glowSecondary, Color.Transparent),
                        radius = 620f
                    )
                )
        )
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    val subs = remember { mutableStateListOf<Sub>().apply { addAll(Store.load(ctx)) } }
    var themeMode by remember { mutableStateOf(Prefs.themeMode(ctx)) }
    val palette = rememberRecuroPalette(themeMode)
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
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshReminderAccess()
        Reminder.reconcile(ctx)
    }
    LaunchedEffect(Unit) {
        Notifier.ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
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
        if (!agreementAccepted) {
            UserAgreementDialog(
                palette = palette,
                showAcceptButton = true,
                onAccept = {
                    Prefs.setAgreementAccepted(ctx, true)
                    agreementAccepted = true
                },
                onDismiss = {}
            )
        }

        if (updateDialog) {
            update?.let { u ->
                RecuroDialog(
                    title = "Доступно обновление",
                    palette = palette,
                    onDismiss = { updateDialog = false },
                    confirmButton = {
                        TextButton(onClick = {
                            if (runCatching { UpdateDownloader.enqueue(ctx, u.version, u.url) }.isSuccess) {
                                updateDialog = false
                                android.widget.Toast.makeText(ctx, "Загрузка началась", android.widget.Toast.LENGTH_SHORT).show()
                            } else android.widget.Toast.makeText(ctx, "Не удалось начать загрузку", android.widget.Toast.LENGTH_LONG).show()
                        }) { Text("Загрузить", color = palette.inkPrimary, fontWeight = FontWeight.SemiBold) }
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
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    windowInsets = WindowInsets.statusBars,
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.surfaceContainer)
                                    .border(1.dp, palette.hairline, RoundedCornerShape(9.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.logo_mark),
                                    contentDescription = "Recuro",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Text("recuro", fontWeight = FontWeight.SemiBold, color = palette.inkPrimary)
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
                        shape = RoundedCornerShape(24.dp),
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
            GlassBackdrop(palette) {
            AnimatedContent(
                targetState = tab,
                modifier = Modifier
                    .padding(pad)
                    .fillMaxSize(),
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.88f),
                        initialOffsetX = { if (forward) it / 8 else -it / 8 }
                    ) + fadeIn(tween(180))) togetherWith (slideOutHorizontally(
                        animationSpec = tween(160),
                        targetOffsetX = { if (forward) -it / 10 else it / 10 }
                    ) + fadeOut(tween(140)))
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
    modifier = modifier,
    // Preserve contrast against the selected pill in either theme.
    iconTint = if (!access.hasWarning) null else if (palette.isDark != selected)
        Color(0xFFFFAA59) else Color(0xFFB74D00),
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
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "nav_scale"
    )
    val bg = if (selected) palette.inkPrimary else Color.Transparent
    val fg = if (selected) palette.canvas else palette.inkSecondary
    val isSelected = selected

    Row(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .semantics {
                this.selected = isSelected
                if (diagnosticDescription != null) stateDescription = diagnosticDescription
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = iconTint ?: fg)
        Spacer(Modifier.width(6.dp))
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
private fun SlotMachineMoney(
    target: Double,
    currency: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color
) {
    val targetText = remember(target, currency) { money(target, currency) }
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(targetText) {
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 1000, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        )
    }
    val displayText = if (progress.value >= 0.99f) {
        targetText
    } else {
        val currentVal = target * progress.value
        val formatted = money(currentVal, currency)
        val p = progress.value
        buildString {
            formatted.forEachIndexed { idx, ch ->
                if (ch.isDigit() && p < 0.92f) {
                    val spin = ((p * 28f).toInt() + idx * 3 + ch.digitToInt()) % 10
                    val settle = (idx.toFloat() / formatted.length.coerceAtLeast(1)) * 0.65f + 0.25f
                    if (p >= settle) append(ch) else append(spin)
                } else {
                    append(ch)
                }
            }
        }
    }
    Text(displayText, style = style, color = color)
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
    val sorted = when (sortMode) {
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 16.dp)
                .animateContentSize(),
            shape = RoundedCornerShape(24.dp),
            color = palette.surfaceContainer,
            border = BorderStroke(1.dp, glassBorderBrush(palette))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "СРЕДНИЕ РАСХОДЫ В МЕСЯЦ",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkSecondary
                )
                Spacer(Modifier.height(6.dp))
                SlotMachineMoney(
                    target = perMonth,
                    currency = primary,
                    style = MaterialTheme.typography.headlineLarge,
                    color = palette.inkPrimary
                )
                if (others.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Ещё: $others", style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
                }
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = palette.hairline.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${active.size} ${subscriptionWord(active.size)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkPrimary
                    )
                    Text(
                        "≈ ${money(perMonth * 12, primary)} / год",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.inkSecondary
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Мои подписки · ${active.size}", style = MaterialTheme.typography.titleLarge, color = palette.inkPrimary)
            Box {
                TextButton(onClick = { sortMenu = true }) {
                    Icon(
                        Icons.Outlined.SwapVert,
                        contentDescription = "Сортировка",
                        modifier = Modifier.size(18.dp),
                        tint = palette.inkSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(sortMode.label, style = MaterialTheme.typography.labelMedium, color = palette.inkSecondary)
                }
                DropdownMenu(
                    expanded = sortMenu,
                    onDismissRequest = { sortMenu = false },
                    modifier = Modifier.background(palette.surfaceHigh)
                ) {
                    SortMode.entries.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    (if (m == sortMode) "✓ " else "") + m.label,
                                    fontWeight = if (m == sortMode) FontWeight.SemiBold else FontWeight.Normal,
                                    color = palette.inkPrimary
                                )
                            },
                            onClick = { onSortChange(m); sortMenu = false }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))

        if (subs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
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
        } else {
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).glassScrollbar(listState, palette),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (active.isEmpty()) {
                    item(key = "no_active") {
                        Text(
                            "Активных подписок нет.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                    }
                }
                items(sorted, key = { "a${it.id}" }) { s -> SubCard(s, palette, false) { onClick(s) } }
                if (inactive.isNotEmpty()) {
                    item(key = "inactive_header") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { showInactive = !showInactive },
                            shape = RoundedCornerShape(16.dp),
                            color = palette.surfaceLow,
                            border = BorderStroke(1.dp, glassBorderBrush(palette))
                        ) {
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
}

@Composable
private fun SubCard(s: Sub, palette: RecuroPalette, gray: Boolean, onClick: () -> Unit) {
    val date = nextDate(s)
    val days = daysLeft(date)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "sub_scale"
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = palette.surfaceContainer,
        border = BorderStroke(1.dp, glassBorderBrush(palette))
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
            .clip(RoundedCornerShape(14.dp))
            .background(palette.surfaceHigh)
            .border(1.dp, palette.hairline, RoundedCornerShape(14.dp)),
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
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 12.dp),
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

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = palette.surfaceContainer,
        unfocusedContainerColor = palette.surfaceContainer,
        focusedBorderColor = palette.inkPrimary,
        unfocusedBorderColor = palette.hairline,
        focusedLabelColor = palette.inkPrimary,
        unfocusedLabelColor = palette.inkSecondary,
        cursorColor = palette.inkPrimary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (init == null) "Новая подписка" else "Редактирование",
            style = MaterialTheme.typography.headlineSmall,
            color = palette.inkPrimary
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = palette.surfaceContainer,
            border = BorderStroke(1.dp, glassBorderBrush(palette))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showLogoMenu = true }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Logo(logo, 60, palette)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Логотип подписки", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.inkPrimary)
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
            shape = RoundedCornerShape(16.dp),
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
                shape = RoundedCornerShape(16.dp),
                colors = fieldColors
            )
            Box(modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(
                    onClick = { showCur = true },
                    modifier = Modifier.height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, glassBorderBrush(palette)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.surfaceContainer,
                        contentColor = palette.inkPrimary
                    )
                ) {
                    Text("${curOf(currency).symbol} $currency")
                    val arrowRot by animateFloatAsState(
                        targetValue = if (showCur) 180f else 0f,
                        animationSpec = tween(180),
                        label = "cur_arrow"
                    )
                    Icon(
                        Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = arrowRot }
                    )
                }
                DropdownMenu(
                    expanded = showCur,
                    onDismissRequest = { showCur = false },
                    modifier = Modifier
                        .background(palette.surfaceHigh, RoundedCornerShape(18.dp))
                        .border(1.dp, glassBorderBrush(palette), RoundedCornerShape(18.dp))
                ) {
                    CURRENCIES.forEach { c ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "${c.symbol}  ${c.code} · ${c.name}",
                                    color = if (c.code == currency) palette.inkPrimary else palette.inkSecondary,
                                    fontWeight = if (c.code == currency) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            onClick = { currency = c.code; showCur = false }
                        )
                    }
                }
            }
        }

        Text("Дата и время", style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { showDate = true },
                modifier = Modifier.weight(1.4f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, glassBorderBrush(palette)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.inkPrimary)
            ) { Text(dateText(LocalDate.ofEpochDay(day))) }
            OutlinedButton(
                onClick = { showTime = true },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, glassBorderBrush(palette)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.inkPrimary)
            ) { Text(timeText(min)) }
        }

        Row(
            modifier = Modifier.fillMaxWidth().toggleable(
                value = remindDayBefore,
                onValueChange = { remindDayBefore = it },
                role = Role.Checkbox
            ).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(
                checked = remindDayBefore,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = palette.inkPrimary,
                    checkmarkColor = palette.canvas,
                    uncheckedColor = palette.inkSecondary
                )
            )
            Text("Также напоминать за день до даты в это же время", color = palette.inkPrimary,
                style = MaterialTheme.typography.bodyMedium)
        }

        Text("Период оплаты", style = MaterialTheme.typography.labelSmall, color = palette.inkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = period == "M",
                onClick = { period = "M" },
                label = { Text("Каждый месяц") },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surfaceContainer,
                    labelColor = palette.inkSecondary,
                    selectedContainerColor = palette.inkPrimary,
                    selectedLabelColor = palette.canvas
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
                label = { Text("Каждый год") },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.surfaceContainer,
                    labelColor = palette.inkSecondary,
                    selectedContainerColor = palette.inkPrimary,
                    selectedLabelColor = palette.canvas
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = period == "Y",
                    borderColor = palette.hairline
                )
            )
        }

        if (init != null) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.surfaceContainer,
                border = BorderStroke(1.dp, glassBorderBrush(palette))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Подписка активна", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.inkPrimary)
                        Text(
                            if (active) "Напоминания включены" else "Скрыта из основного списка, без напоминаний",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.inkSecondary
                        )
                    }
                    Switch(
                        checked = active,
                        onCheckedChange = { active = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = palette.canvas,
                            checkedTrackColor = palette.inkPrimary,
                            uncheckedThumbColor = palette.inkSecondary,
                            uncheckedTrackColor = palette.surfaceHigh,
                            uncheckedBorderColor = palette.hairline
                        )
                    )
                }
            }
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
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.inkPrimary,
                contentColor = palette.canvas,
                disabledContainerColor = palette.surfaceHigh,
                disabledContentColor = palette.inkSecondary
            )
        ) { Text("Сохранить", fontWeight = FontWeight.SemiBold) }

        if (onDelete != null) {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = palette.danger)
            ) { Text("Удалить подписку") }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showLogoMenu) {
        RecuroDialog(title = "Логотип подписки", palette = palette, onDismiss = { showLogoMenu = false }) {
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
    }
    if (showLink) {
        AlertDialog(
            onDismissRequest = { if (!loading) showLink = false },
            containerColor = palette.surfaceHigh,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Логотип по ссылке", style = MaterialTheme.typography.titleLarge, color = palette.inkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = link,
                        onValueChange = { link = it; linkError = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Ссылка на изображение") },
                        singleLine = true,
                        enabled = !loading,
                        shape = RoundedCornerShape(16.dp),
                        colors = fieldColors
                    )
                    TextButton(onClick = {
                        clipboard.getText()?.text?.let { link = it.trim(); linkError = null }
                    }) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp), tint = palette.inkPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Вставить из буфера", color = palette.inkPrimary)
                    }
                    linkError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.danger) }
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.inkPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = link.isNotBlank() && !loading,
                    onClick = {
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
                ) { Text("Загрузить", color = palette.inkPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { if (!loading) showLink = false }) { Text("Отмена", color = palette.inkSecondary) }
            }
        )
    }

    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            colors = DatePickerDefaults.colors(containerColor = palette.surfaceHigh),
            shape = RoundedCornerShape(24.dp),
            confirmButton = {
                TextButton(onClick = { st.selectedDateMillis?.let { day = it / 86_400_000L }; showDate = false }) {
                    Text("Готово", color = palette.inkPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDate = false }) { Text("Отмена", color = palette.inkSecondary) }
            }
        ) { DatePicker(st) }
    }
    if (showTime) TimeDialog(min, palette, { min = it; showTime = false }) { showTime = false }
}