package app.recuro

import android.Manifest
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

private fun dateText(day: Long) =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru")))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val ctx = LocalContext.current
    val subs = remember { mutableStateListOf<Sub>().apply { addAll(Store.load(ctx)) } }
    var editing by remember { mutableStateOf<Sub?>(null) }
    var creating by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) {
        if (it != null) Store.export(ctx, it)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) {
            subs.forEach { s -> Reminder.cancel(ctx, s) }
            Store.restore(ctx, it)
            subs.clear(); subs.addAll(Store.load(ctx))
            subs.forEach { s -> Reminder.schedule(ctx, s) }
        }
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

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Recuro") }, actions = {
                IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Меню") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Сохранить бэкап") }, onClick = {
                        menu = false; export.launch("recuro-backup.zip")
                    })
                    DropdownMenuItem(text = { Text("Загрузить бэкап") }, onClick = {
                        menu = false; restore.launch(arrayOf("*/*"))
                    })
                }
            })
        },
        floatingActionButton = {
            FloatingActionButton({ creating = true }) { Icon(Icons.Default.Add, "Добавить") }
        }
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            Text("Всего: ${money(subs.sumOf { it.amount })}", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            if (subs.isEmpty()) Text("Пока пусто. Нажмите «+», чтобы добавить подписку.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subs.sortedBy { it.remindDay }, key = { it.id }) { s ->
                    Card(Modifier.fillMaxWidth().clickable { editing = s }) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Logo(s.logo, 48)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleMedium)
                                Text("Напомнить: ${dateText(s.remindDay)}", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(money(s.amount), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }

    if (creating) EditDialog(null, { upsert(it); creating = false }, null) { creating = false }
    editing?.let { s ->
        EditDialog(s, { upsert(it); editing = null }, { remove(s); editing = null }) { editing = null }
    }
}

@Composable
fun Logo(name: String?, size: Int) {
    val ctx = LocalContext.current
    val bmp = remember(name) {
        name?.let { BitmapFactory.decodeFile(Store.logoFile(ctx, it).path)?.asImageBitmap() }
    }
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.Image, null) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDialog(init: Sub?, onSave: (Sub) -> Unit, onDelete: (() -> Unit)?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(init?.name ?: "") }
    var amount by remember {
        mutableStateOf(init?.amount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "")
    }
    var day by remember { mutableStateOf(init?.remindDay ?: LocalDate.now().plusDays(1).toEpochDay()) }
    var logo by remember { mutableStateOf(init?.logo) }
    var showDate by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Store.saveLogo(ctx, uri)?.let { logo = it }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (init == null) "Новая подписка" else "Редактировать") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable {
                        pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Logo(logo, 64) }
                    Spacer(Modifier.width(12.dp))
                    Text("Нажмите, чтобы выбрать лого из галереи")
                }
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                OutlinedTextField(amount, { amount = it }, label = { Text("Сумма, ₽" ) }, singleLine = true)
                OutlinedButton({ showDate = true }) { Text("Напомнить: ${dateText(day)}") }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(
                    Sub(
                        init?.id ?: Random.nextInt(1, Int.MAX_VALUE), name.trim(),
                        amount.replace(',', '.').toDoubleOrNull() ?: 0.0, day, logo
                    )
                )
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onDelete) { Text("Удалить") }
                TextButton(onDismiss) { Text("Отмена") }
            }
        }
    )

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
}
