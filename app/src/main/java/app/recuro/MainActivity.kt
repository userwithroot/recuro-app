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
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4A2FF),
    onPrimary = Color(0xFF2B1A78),
    secondaryContainer = Color(0xFF3A3560),
    onSecondaryContainer = Color(0xFFE6E0FF),
    background = Color(0xFF121214),
    onBackground = Color(0xFFE6E1E9),
    surface = Color(0xFF121214),
    onSurface = Color(0xFFE6E1E9),
    surfaceVariant = Color(0xFF26252D),
    onSurfaceVariant = Color(0xFFC9C5D0)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = DarkColors) { App() } }
    }
}

private fun dateText(d: LocalDate) =
    d.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

private fun periodText(p: String) = if (p == "Y") "ежегодно" else "ежемесячно"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    val subs = remember { mutableStateListOf<Sub>().apply { addAll(Store.load(ctx)) } }
    var tab by remember { mutableStateOf(0) }          // 0 — список, 1 — форма, 2 — опции
    var editing by remember { mutableStateOf<Sub?>(null) }
    var formKey by remember { mutableStateOf(0) }
    var update by remember { mutableStateOf<Update?>(null) }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        Notifier.ensureChannel(ctx)
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        subs.forEach { Reminder.schedule(ctx, it) }
        update = withContext(Dispatchers.IO) { Updater.check(ctx) }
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

    update?.let { u ->
        AlertDialog(
            onDismissRequest = { update = null },
            title = { Text("Доступно обновление") },
            text = { Text("Вышла новая версия Recuro (${u.version}). Скачать и установить?") },
            confirmButton = {
                TextButton({
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url)))
                    update = null
                }) { Text("Скачать") }
            },
            dismissButton = { TextButton({ update = null }) { Text("Позже") } }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(title = {
                Image(painterResource(R.drawable.logo_mark), "Recuro", Modifier.size(32.dp))
            })
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { go(0) },
                    icon = { Icon(Icons.Default.List, null) }, label = { Text("Список") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { go(1) },
                    icon = { Icon(Icons.Default.Add, null) }, label = { Text("Добавить") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { go(2) },
                    icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Опции") }
                )
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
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
                    }
                )
            }
        }
    }
}

@Composable
fun ListScreen(subs: List<Sub>, onClick: (Sub) -> Unit) {
    val sorted = subs.sortedWith(compareBy({ nextDate(it) }, { it.remindMin }))
    val perMonth = subs.sumOf { if (it.period == "Y") it.amount / 12 else it.amount }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(
            "В месяц в среднем: ${money(Math.round(perMonth).toDouble())}",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(8.dp))
        if (subs.isEmpty()) Text("Пока пусто. Откройте «Добавить», чтобы создать подписку.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sorted, key = { it.id }) { s ->
                Card(
                    Modifier.fillMaxWidth().clickable { onClick(s) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Logo(s.logo, 48)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${dateText(nextDate(s))}, ${timeText(s.remindMin)} · ${periodText(s.period)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(money(s.amount), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun Logo(name: String?, size: Int) {
    val ctx = LocalContext.current
    val bmp = remember(name) {
        name?.let { BitmapFactory.decodeFile(Store.logoFile(ctx, it).path)?.asImageBitmap() }
    }
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Image, null) }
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

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            if (init == null) "Новая подписка" else "Редактирование",
            style = MaterialTheme.typography.titleLarge
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Logo(logo, 96) }
            Spacer(Modifier.width(16.dp))
            Text("Нажмите, чтобы выбрать лого из галереи")
        }
        OutlinedTextField(
            name, { name = it }, Modifier.fillMaxWidth(),
            label = { Text("Название") }, singleLine = true
        )
        OutlinedTextField(
            amount, { amount = it }, Modifier.fillMaxWidth(),
            label = { Text("Сумма, ₽") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
        Text("Когда уведомить", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ showDate = true }, Modifier.weight(2f)) { Text(dateText(LocalDate.ofEpochDay(day))) }
            OutlinedButton({ showTime = true }, Modifier.weight(1f)) { Text(timeText(min)) }
        }
        Text("Частота", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(period == "M", { period = "M" }, { Text("Ежемесячно") })
            FilterChip(period == "Y", { period = "Y" }, { Text("Ежегодно") })
        }
        Button(
            onClick = {
                onSave(
                    Sub(
                        init?.id ?: Random.nextInt(1, Int.MAX_VALUE), name.trim(),
                        amount.replace(',', '.').toDoubleOrNull() ?: 0.0, day, logo, period, min
                    )
                )
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Сохранить") }
        if (onDelete != null) TextButton(onDelete, Modifier.fillMaxWidth()) { Text("Удалить") }
    }

    if (showDate) {
        val st = rememberDatePickerState(initialSelectedDateMillis = day * 86_400_000L)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton({ st.selectedDateMillis?.let { day = it / 86_400_000L }; showDate = false }) { Text("ОК") }
            },
            dismissButton = { TextButton({ showDate = false }) { Text("Отмена") } }
        ) { DatePicker(st) }
    }
    if (showTime) TimeDialog(min, { min = it; showTime = false }) { showTime = false }
}
