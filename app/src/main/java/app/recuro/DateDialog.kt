package app.recuro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

private val displayDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale("ru"))
private val displayMonth = DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))
private val inputDate = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale("ru")).withResolverStyle(ResolverStyle.STRICT)

/** Width-adaptive seven-column calendar, in the same modal used by all other screens. */
@Composable
fun RecuroDateDialog(initialDay: Long, palette: RecuroPalette, visible: Boolean, onOk: (Long) -> Unit, onDismiss: () -> Unit) {
    var selectedDay by rememberSaveable { mutableStateOf(initialDay) }
    var monthDay by rememberSaveable { mutableStateOf(LocalDate.ofEpochDay(initialDay).withDayOfMonth(1).toEpochDay()) }
    var inputMode by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf(inputDate.format(LocalDate.ofEpochDay(initialDay))) }
    val parsed = remember(input) { runCatching { LocalDate.parse(input, inputDate) }.getOrNull()?.takeIf { it.year in 1900..9999 } }
    val chosen = LocalDate.ofEpochDay(selectedDay)
    val month = YearMonth.from(LocalDate.ofEpochDay(monthDay))
    val today = LocalDate.now()
    RecuroDialog("Дата оплаты", palette, onDismiss, visible = visible, wide = true,
        confirmButton = { RecuroDialogAction("Готово", palette, {
            if (inputMode) parsed?.let { onOk(it.toEpochDay()) } else onOk(selectedDay)
        }, enabled = !inputMode || parsed != null) },
        dismissButton = { RecuroDialogAction("Отмена", palette, onDismiss, primary = false) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(displayDate.format(if (inputMode) parsed ?: chosen else chosen),
                style = MaterialTheme.typography.headlineSmall, color = palette.inkPrimary, modifier = Modifier.weight(1f))
            IconButton(onClick = {
                if (inputMode) parsed?.let { selectedDay = it.toEpochDay(); monthDay = it.withDayOfMonth(1).toEpochDay() }
                else input = inputDate.format(chosen)
                inputMode = !inputMode
            }) { Icon(if (inputMode) Icons.Outlined.CalendarMonth else Icons.Outlined.Edit,
                contentDescription = if (inputMode) "Календарь" else "Ввести дату", tint = palette.accent) }
        }
        if (inputMode) {
            OutlinedTextField(value = input, onValueChange = { input = it.take(10) },
                label = { Text("Дата") }, placeholder = { Text("ДД.ММ.ГГГГ") },
                isError = input.isNotEmpty() && parsed == null, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RecuroDesign.Control, colors = recuroFieldColors(palette))
            if (input.isNotEmpty() && parsed == null) Text("Введите дату в формате ДД.ММ.ГГГГ", color = palette.danger,
                style = MaterialTheme.typography.bodySmall)
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { monthDay = month.minusMonths(1).atDay(1).toEpochDay() }) {
                    Icon(Icons.Outlined.ChevronLeft, "Предыдущий месяц", tint = palette.inkSecondary)
                }
                Text(displayMonth.format(month.atDay(1)).replaceFirstChar { it.titlecase(Locale("ru")) },
                    modifier = Modifier.weight(1f), color = palette.inkPrimary,
                    style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { monthDay = month.plusMonths(1).atDay(1).toEpochDay() }) {
                    Icon(Icons.Outlined.ChevronRight, "Следующий месяц", tint = palette.inkSecondary)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { label ->
                    Text(label, Modifier.weight(1f).padding(vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium, color = palette.inkSecondary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            val offset = month.atDay(1).dayOfWeek.value - 1
            val weeks = (offset + month.lengthOfMonth() + 6) / 7
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(weeks) { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(7) { weekday ->
                            val number = week * 7 + weekday - offset + 1
                            if (number !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).height(42.dp))
                            else {
                                val date = month.atDay(number)
                                val isSelected = date == chosen
                                Surface(onClick = { selectedDay = date.toEpochDay() },
                                    modifier = Modifier.weight(1f).height(42.dp).testTag("date_cell_${date.toEpochDay()}")
                                        .semantics { selected = isSelected; contentDescription = displayDate.format(date) },
                                    shape = RecuroDesign.Small, color = if (isSelected) palette.accent else androidx.compose.ui.graphics.Color.Transparent,
                                    border = if (!isSelected && date == today) BorderStroke(1.dp, palette.accent) else null) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(number.toString(), style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isSelected || date == today) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) palette.onAccent else if (date == today) palette.accent else palette.inkPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
