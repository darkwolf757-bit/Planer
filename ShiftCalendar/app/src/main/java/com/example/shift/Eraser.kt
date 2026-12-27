package com.example.shift

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.YearMonth

object Erase {
    var on by mutableStateOf(false)
    var from by mutableStateOf<LocalDate?>(null)
    var to by mutableStateOf<LocalDate?>(null)
    fun pick(d: LocalDate) { if (from == null) from = d else to = d }
    fun reset() { on = false; from = null; to = null }
}

@Composable
fun Eraser(data: AppData, zoom: Int, day: LocalDate, apply: (AppData) -> Unit) {
    val context = LocalContext.current
    if (!Erase.on) { TextButton({ Erase.on = true }) { Text("🧹 Очистить отметки и задачи") }; return }
    Text(if (Erase.from == null) "Нажмите первый день диапазона" else "С ${Erase.from}: нажмите последний день")
    TextButton({
        Erase.from = when (zoom) { 0 -> day; 1 -> day.minusDays(day.dayOfWeek.value - 1L); 2 -> day.withDayOfMonth(1); else -> day.withDayOfYear(1) }
        Erase.to = when (zoom) { 0 -> day; 1 -> Erase.from!!.plusDays(6); 2 -> YearMonth.from(day).atEndOfMonth(); else -> Erase.from!!.plusYears(1).minusDays(1) }
    }) { Text("Весь показанный период") }
    TextButton({ Erase.reset() }) { Text("Отмена") }
    val a = Erase.from ?: return
    val b = Erase.to ?: return
    val first = minOf(a, b).toString()
    val last = maxOf(a, b).toString()
    val marks = data.days.keys.filter { it in first..last }
    val notes = loadNotes(context)
    val tasks = notes.filter { it.task && it.date in first..last }
    AlertDialog(onDismissRequest = { Erase.reset() },
        title = { Text("Удалить?") },
        text = { Text("С $first по $last: отметок ${marks.size}, задач ${tasks.size}. Заметки и деньги останутся.") },
        confirmButton = { TextButton({
            saveNotes(context, notes - tasks.toSet())
            apply(data.copy(days = data.days - marks.toSet()))
            Erase.reset()
        }) { Text("Подтвердить") } },
        dismissButton = { TextButton({ Erase.reset() }) { Text("Отмена") } })
}
