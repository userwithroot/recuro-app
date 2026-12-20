package app.recuro

import android.Manifest
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

private val RecuroColors = darkColorScheme(
    primary = Color(0xFFB7A4FF),
    onPrimary = Color(0xFF24145E),
    primaryContainer = Color(0xFF392B69),
    onPrimaryContainer = Color(0xFFE9E1FF),
    secondary = Color(0xFF9EDBCB),
    onSecondary = Color(0xFF00382D),
    secondaryContainer = Color(0xFF174E42),
    onSecondaryContainer = Color(0xFFB9F2E2),
    background = Color(0xFF101116),
    onBackground = Color(0xFFF0EFF7),
    surface = Color(0xFF171820),
    onSurface = Color(0xFFF0EFF7),
    surfaceVariant = Color(0xFF242631),
    onSurfaceVariant = Color(0xFFC5C5D2),
    outline = Color(0xFF454653)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = RecuroColors) { App() } }
    }
}

private fun dateText(d: LocalDate) =
    d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

private fun periodText(p: String) = if (p == "Y") "ежегодно" else "ежемесячно"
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
                title = { Text("Доступно обновление") },
                text = { Text("Вышла новая версия Recuro (${u.version}). Скачать и установить?") },
                confirmButton = {
                    TextButton({
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)))
                        updateDialog = false
                    }) { Text("Скачать") }
                },
                dismissButton = { TextButton({ updateDialog = false }) { Text("Позже") } }
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(painterResource(R.drawable.logo_mark), "Recuro", Modifier.size(30.dp))
                        Text("Recuro", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(selected = tab == 0, onClick = { go(0) },
                    icon = { Icon(Icons.Default.List, null) }, label = { Text("Список") })
                NavigationBarItem(selected = tab == 1, onClick = { go(1) },
                    icon = { Icon(Icons.Default.Add, null) }, label = { Text("Добавить") })
                NavigationBarItem(selected = tab == 2, onClick = { go(2) },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Опции") })
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> ListScreen(subs) { editing = it; formKey++; tab = 1 }
                1 -> key(formKey) {
                    FormScreen(init = editing, onSave = { upsert(it); go(0) },
                        onDelete = editing?.let { e -> { remove(e); go(0) } })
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
fun ListScreen(subs: List<Sub>, onClick: (Sub) -> Unit) {
    val sorted = subs.sortedWith(compareBy({ nextDate(it) }, { it.remindMin }))
    val perMonth = subs.sumOf { if (it.period == "Y") it.amount / 12.0 else it.amount }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp).animateContentSize(),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                Text("СРЕДНИЕ РАСХОДЫ В МЕСЯЦ", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .78f))
                Spacer(Modifier.height(6.dp))
                Text(money(perMonth), style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .12f),
                        shape = CircleShape) {
                        Text("${subs.size} ${subscriptionWord(subs.size)}",
                            Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("Все расходы под контролем", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = .72f))
                }
            }
        }
        Text("Мои подписки", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        if (subs.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.List, null, Modifier.size(42.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Text("Пока ничего нет", style = MaterialTheme.typography.titleMedium)
                    Text("Добавьте первую подписку — расходы появятся здесь.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(sorted, key = { it.id }) { s ->
                    val date = nextDate(s)
                    val days = daysLeft(date)
                    Card(
                        Modifier.fillMaxWidth().animateContentSize().clickable { onClick(s) },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Logo(s.logo, 52)
                            Spacer(Modifier.width(13.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(3.dp))
                                Text(dateText(date), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    when (days) { 0L -> "Сегодня"; 1L -> "Остался 1 день"; else -> "Осталось $days дн." },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (days <= 3) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(s.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(periodText(s.period), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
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
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Image, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (init == null) "Новая подписка" else "Редактирование",
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(18.dp)).clickable {
                    pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Logo(logo, 68) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Логотип подписки", fontWeight = FontWeight.SemiBold)
                    Text("Нажмите, чтобы выбрать изображение",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(),
            label = { Text("Название") }, singleLine = true, shape = RoundedCornerShape(16.dp))
        OutlinedTextField(amount, { amount = it }, Modifier.fillMaxWidth(),
            label = { Text("Стоимость, ₽") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(16.dp))
        Text("Дата и напоминание", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton({ showDate = true }, Modifier.weight(1.5f), shape = RoundedCornerShape(14.dp)) {
                Text(dateText(LocalDate.ofEpochDay(day)))
            }
            OutlinedButton({ showTime = true }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) {
                Text(timeText(min))
            }
        }
        Text("Период оплаты", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = period == "M", onClick = { period = "M" }, label = { Text("Каждый месяц") })
            FilterChip(selected = period == "Y", onClick = { period = "Y" }, label = { Text("Каждый год") })
        }
        Text("Год отдельно вводить не нужно — выберите дату в календаре.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Button(onClick = {
            onSave(Sub(init?.id ?: Random.nextInt(1, Int.MAX_VALUE), name.trim(),
                amount.replace(',', '.').toDoubleOrNull() ?: 0.0, day, logo, period, min))
        }, enabled = name.isNotBlank() && (amount.replace(',', '.').toDoubleOrNull() ?: 0.0) > 0.0,
            modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(17.dp)) {
            Text("Сохранить подписку", fontWeight = FontWeight.SemiBold)
        }
        if (onDelete != null) TextButton(onDelete, Modifier.fillMaxWidth()) { Text("Удалить подписку") }
    }

    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(onDismissRequest = { showDate = false },
            confirmButton = { TextButton({ st.selectedDateMillis?.let { day = it / 86_400_000L }; showDate = false }) { Text("Готово") } },
            dismissButton = { TextButton({ showDate = false }) { Text("Отмена") } }) { DatePicker(st) }
    }
    if (showTime) TimeDialog(min, { min = it; showTime = false }) { showTime = false }
}
