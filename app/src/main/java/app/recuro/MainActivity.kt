package app.recuro

import android.Manifest
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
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
        setContent { RecuroTheme { App() } }
    }
}

private fun dateText(d: LocalDate) =
    d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

private fun periodText(p: String) = if (p == "Y") "в год" else "в мес."
private fun daysLeft(d: LocalDate): Long = ChronoUnit.DAYS.between(LocalDate.now(), d).coerceAtLeast(0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    val subs = remember { mutableStateListOf<Sub>().apply { addAll(Store.load(ctx)) } }
    var tab by remember { mutableStateOf(0) }
    var editing by remember { mutableStateOf<Sub?>(null) }
    var formKey by remember { mutableStateOf(0) }
    var update by remember { mutableStateOf<Update?>(null) }
    var updateDialog by remember { mutableStateOf(false) }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        Notifier.ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        subs.forEach { Reminder.schedule(ctx, it) }
        update = withContext(Dispatchers.IO) { Updater.check(ctx) }
        updateDialog = update != null
    }

    fun upsert(s: Sub) {
        val i = subs.indexOfFirst { it.id == s.id }
        if (i >= 0) { Reminder.cancel(ctx, subs[i]); subs[i] = s } else subs.add(s)
        Reminder.schedule(ctx, s)
        Store.save(ctx, subs.toList())
    }
    fun remove(s: Sub) {
        Reminder.cancel(ctx, s); subs.removeAll { it.id == s.id }
        Store.save(ctx, subs.toList())
    }
    fun go(t: Int) { tab = t; editing = null; formKey++ }

    BackHandler(enabled = tab != 0) { go(0) }

    if (updateDialog) {
        update?.let { u ->
            AlertDialog(
                onDismissRequest = { updateDialog = false },
                containerColor = RecuroTokens.SurfaceHigh,
                shape = RoundedCornerShape(24.dp),
                title = { Text("Доступно обновление") },
                text = { Text("Вышла версия Recuro ${u.version}. Скачать и установить?") },
                confirmButton = {
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)))
                        updateDialog = false
                    }) { Text("Скачать", color = RecuroTokens.InkPrimary) }
                },
                dismissButton = {
                    TextButton(onClick = { updateDialog = false }) {
                        Text("Позже", color = RecuroTokens.InkSecondary)
                    }
                }
            )
        }
    }

    Scaffold(
        containerColor = RecuroTokens.Canvas,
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
                                .background(RecuroTokens.SurfaceContainer)
                                .border(1.dp, RecuroTokens.Hairline, RoundedCornerShape(9.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.logo_mark),
                                contentDescription = "Recuro",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text("Recuro", fontWeight = FontWeight.SemiBold, color = RecuroTokens.InkPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = RecuroTokens.SurfaceLow
                )
            )
        },
        bottomBar = {
            // Прозрачная обёртка без тёмной полосы под жестом «Домой»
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
                    color = RecuroTokens.SurfaceContainer.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, RecuroTokens.Hairline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        NavPill(
                            selected = tab == 0,
                            label = "Список",
                            icon = Icons.Outlined.FormatListBulleted,
                            modifier = Modifier.weight(1f),
                            onClick = { go(0) }
                        )
                        NavPill(
                            selected = tab == 1,
                            label = if (editing != null) "Правка" else "Добавить",
                            icon = Icons.Outlined.Add,
                            modifier = Modifier.weight(1f),
                            onClick = { go(1) }
                        )
                        NavPill(
                            selected = tab == 2,
                            label = "Опции",
                            icon = Icons.Outlined.Tune,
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
                0 -> ListScreen(subs) { editing = it; formKey++; tab = 1 }
                1 -> key(formKey) {
                    FormScreen(
                        init = editing,
                        onSave = { upsert(it); go(0) },
                        onDelete = editing?.let { e -> { remove(e); go(0) } }
                    )
                }
                else -> OptionsScreen(
                    onExport = { Store.export(ctx, it) },
                    onRestore = {
                        subs.forEach { s -> Reminder.cancel(ctx, s) }
                        Store.restore(ctx, it)
                        subs.clear(); subs.addAll(Store.load(ctx))
                        subs.forEach { s -> Reminder.schedule(ctx, s) }
                    },
                    onUpdateCheck = {
                        val found = withContext(Dispatchers.IO) { Updater.check(ctx) }
                        update = found
                        if (found != null) updateDialog = true
                        found
                    }
                )
            }
        }
    }
}

@Composable
private fun NavPill(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "nav_scale"
    )
    val bg = if (selected) RecuroTokens.SurfaceHigh else Color.Transparent
    val fg = if (selected) RecuroTokens.InkPrimary else RecuroTokens.InkSecondary

    Row(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = fg)
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1)
    }
}

@Composable
fun ListScreen(subs: List<Sub>, onClick: (Sub) -> Unit) {
    val sorted = subs.sortedWith(compareBy({ nextDate(it) }, { it.remindMin }))
    val perMonth = subs.sumOf { if (it.period == "Y") it.amount / 12.0 else it.amount }
    val perYear = perMonth * 12.0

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
            color = RecuroTokens.SurfaceContainer,
            border = BorderStroke(1.dp, RecuroTokens.Hairline)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    "СРЕДНИЕ РАСХОДЫ В МЕСЯЦ",
                    style = MaterialTheme.typography.labelSmall,
                    color = RecuroTokens.InkSecondary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    money(perMonth),
                    style = MaterialTheme.typography.headlineLarge,
                    color = RecuroTokens.InkPrimary
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 1.dp, color = RecuroTokens.Hairline.copy(alpha = 0.7f))
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${subs.size} ${subscriptionWord(subs.size)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = RecuroTokens.InkPrimary
                    )
                    Text(
                        "≈ ${money(perYear)} / год",
                        style = MaterialTheme.typography.labelMedium,
                        color = RecuroTokens.InkSecondary
                    )
                }
            }
        }

        Text(
            "Мои подписки",
            style = MaterialTheme.typography.titleLarge,
            color = RecuroTokens.InkPrimary
        )
        Spacer(Modifier.height(10.dp))

        if (subs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        shape = CircleShape,
                        color = RecuroTokens.SurfaceContainer,
                        border = BorderStroke(1.dp, RecuroTokens.Hairline)
                    ) {
                        Icon(
                            Icons.Outlined.FormatListBulleted,
                            contentDescription = null,
                            modifier = Modifier.padding(16.dp).size(26.dp),
                            tint = RecuroTokens.InkSecondary
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Пока ничего нет", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Добавьте первую подписку во вкладке «Добавить».",
                        style = MaterialTheme.typography.bodySmall,
                        color = RecuroTokens.InkSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(sorted, key = { it.id }) { s ->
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
                            .animateContentSize()
                            .clickable(
                                interactionSource = interaction,
                                indication = LocalIndication.current,
                                onClick = { onClick(s) }
                            ),
                        shape = RoundedCornerShape(20.dp),
                        color = RecuroTokens.SurfaceContainer,
                        border = BorderStroke(1.dp, RecuroTokens.Hairline)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Logo(s.logo, 48)
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    s.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RecuroTokens.InkPrimary
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    dateText(date),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RecuroTokens.InkSecondary
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    when (days) {
                                        0L -> "Сегодня"
                                        1L -> "Завтра"
                                        else -> "Через $days дн."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (days <= 3) RecuroTokens.Positive else RecuroTokens.InkSecondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    money(s.amount),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RecuroTokens.InkPrimary
                                )
                                Text(
                                    periodText(s.period),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RecuroTokens.InkSecondary
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = RecuroTokens.InkSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun subscriptionWord(n: Int) = when {
    n % 10 == 1 && n % 100 != 11 -> "подписка"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "подписки"
    else -> "подписок"
}

@Composable
fun Logo(name: String?, size: Int) {
    val ctx = LocalContext.current
    val bmp = remember(name) { name?.let { BitmapFactory.decodeFile(Store.logoFile(ctx, it).path)?.asImageBitmap() } }
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(RecuroTokens.SurfaceHigh)
            .border(1.dp, RecuroTokens.Hairline, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(bmp, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Outlined.Image, contentDescription = null, tint = RecuroTokens.InkSecondary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormScreen(init: Sub?, onSave: (Sub) -> Unit, onDelete: (() -> Unit)?) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(init?.name ?: "") }
    var amount by remember {
        mutableStateOf(init?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "")
    }
    var day by remember { mutableStateOf(init?.remindDay ?: LocalDate.now().plusDays(1).toEpochDay()) }
    var min by remember { mutableStateOf(init?.remindMin ?: Prefs.defaultMin(ctx)) }
    var period by remember { mutableStateOf(init?.period ?: "M") }
    var logo by remember { mutableStateOf(init?.logo) }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Store.saveLogo(ctx, uri)?.let { logo = it }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = RecuroTokens.SurfaceContainer,
        unfocusedContainerColor = RecuroTokens.SurfaceContainer,
        focusedBorderColor = RecuroTokens.InkPrimary,
        unfocusedBorderColor = RecuroTokens.Hairline,
        focusedLabelColor = RecuroTokens.InkPrimary,
        unfocusedLabelColor = RecuroTokens.InkSecondary,
        cursorColor = RecuroTokens.InkPrimary
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (init == null) "Новая подписка" else "Редактирование",
            style = MaterialTheme.typography.headlineSmall
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = RecuroTokens.SurfaceContainer,
            border = BorderStroke(1.dp, RecuroTokens.Hairline)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Logo(logo, 60)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Логотип подписки", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Нажмите, чтобы выбрать изображение",
                        style = MaterialTheme.typography.bodySmall,
                        color = RecuroTokens.InkSecondary
                    )
                }
                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = RecuroTokens.InkSecondary)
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
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Стоимость, ₽") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors
        )

        Text("Дата и время", style = MaterialTheme.typography.labelSmall, color = RecuroTokens.InkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { showDate = true },
                modifier = Modifier.weight(1.4f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RecuroTokens.Hairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RecuroTokens.InkPrimary)
            ) { Text(dateText(LocalDate.ofEpochDay(day))) }
            OutlinedButton(
                onClick = { showTime = true },
                modifier = Modifier.weight(1f).height(48.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RecuroTokens.Hairline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RecuroTokens.InkPrimary)
            ) { Text(timeText(min)) }
        }

        Text("Период оплаты", style = MaterialTheme.typography.labelSmall, color = RecuroTokens.InkSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = period == "M",
                onClick = { period = "M" },
                label = { Text("Каждый месяц") },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = RecuroTokens.SurfaceContainer,
                    labelColor = RecuroTokens.InkSecondary,
                    selectedContainerColor = RecuroTokens.InkPrimary,
                    selectedLabelColor = RecuroTokens.Canvas
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = period == "M",
                    borderColor = RecuroTokens.Hairline
                )
            )
            FilterChip(
                selected = period == "Y",
                onClick = { period = "Y" },
                label = { Text("Каждый год") },
                shape = RoundedCornerShape(12.dp),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = RecuroTokens.SurfaceContainer,
                    labelColor = RecuroTokens.InkSecondary,
                    selectedContainerColor = RecuroTokens.InkPrimary,
                    selectedLabelColor = RecuroTokens.Canvas
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = period == "Y",
                    borderColor = RecuroTokens.Hairline
                )
            )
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
                        min
                    )
                )
            },
            enabled = name.isNotBlank() && (amount.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = RecuroTokens.InkPrimary,
                contentColor = RecuroTokens.Canvas,
                disabledContainerColor = RecuroTokens.SurfaceHigh,
                disabledContentColor = RecuroTokens.InkSecondary
            )
        ) { Text("Сохранить", fontWeight = FontWeight.SemiBold) }

        if (onDelete != null) {
            TextButton(
                onClick = onDelete,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.textButtonColors(contentColor = RecuroTokens.Danger)
            ) { Text("Удалить подписку") }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            colors = DatePickerDefaults.colors(containerColor = RecuroTokens.SurfaceHigh),
            shape = RoundedCornerShape(24.dp),
            confirmButton = {
                TextButton(onClick = { st.selectedDateMillis?.let { day = it / 86_400_000L }; showDate = false }) {
                    Text("Готово", color = RecuroTokens.InkPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDate = false }) { Text("Отмена", color = RecuroTokens.InkSecondary) }
            }
        ) { DatePicker(st) }
    }
    if (showTime) TimeDialog(min, { min = it; showTime = false }) { showTime = false }
}
