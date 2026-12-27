package com.example.shift

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun fmt(d: LocalDate, p: String) = d.format(DateTimeFormatter.ofPattern(p, Locale("ru")))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarView(data: AppData, zoom: Int, day: LocalDate, onZoom: (Int) -> Unit, onDay: (LocalDate) -> Unit,
                 onTap: (LocalDate) -> Unit, onLong: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val level by rememberUpdatedState(zoom)
    val change by rememberUpdatedState(onZoom)
    fun type(d: LocalDate) = data.types.find { it.id == data.days[d.toString()] }
    fun move(n: Long) = onDay(when (zoom) {
        0 -> day.plusDays(n); 1 -> day.plusWeeks(n); 2 -> day.plusMonths(n); else -> day.plusYears(n)
    })

    @Composable
    fun Cell(d: LocalDate, modifier: Modifier, label: String) {
        val t = type(d)
        val shape = RoundedCornerShape(Prefs.corner.dp)
        val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Box(modifier.padding(2.dp).press(source)
            .background(t?.let { Color(it.color) } ?: MaterialTheme.colorScheme.surfaceVariant, shape)
            .border(1.5.dp, if (d == LocalDate.now()) MaterialTheme.colorScheme.primary else if (Prefs.dark) Color.White.copy(alpha = 0.3f) else ink, shape)
            .combinedClickable(interactionSource = source, indication = null, onClick = { onDay(d); onTap(d) }, onLongClick = { onLong(d) }),
            Alignment.Center) {
            Text(label, color = if (t != null) Color.White else MaterialTheme.colorScheme.onSurface)
        }
    }

    Column(Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(false, PointerEventPass.Initial)
            var z = 1f
            var done = false
            do {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.changes.count { it.pressed } > 1) {
                    z *= e.calculateZoom()
                    e.changes.forEach { it.consume() }
                    if (!done && (z > 1.2f || z < 0.83f)) {
                        change((level + if (z > 1) -1 else 1).coerceIn(0, 3))
                        done = true
                    }
                }
            } while (e.changes.any { it.pressed })
        }
    }) {
        Choice(listOf("День", "Неделя", "Месяц", "Год"), zoom) { onZoom(it) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ move(-1) }) { Text("‹", fontSize = 28.sp) }
            Text(fmt(day, listOf("d MMMM, EEEE", "'Неделя' w, LLLL", "LLLL yyyy", "yyyy")[zoom]),
                Modifier.weight(1f), fontSize = 20.sp)
            TextButton({ move(1) }) { Text("›", fontSize = 28.sp) }
        }
        androidx.compose.animation.AnimatedContent(zoom, label = "zoom") { zoom -> Column {
        when (zoom) {
            0 -> {
                Cell(day, Modifier.fillMaxWidth().height(160.dp), type(day)?.name ?: "Нажмите, чтобы отметить")
                loadNotes(context).filter { it.date == day.toString() }.forEach { Text("• ${it.text}", Modifier.padding(6.dp)) }
                data.ops.filter { it.date == day.toString() }.forEach { Text("${it.title}: ${it.amount} ₽", Modifier.padding(6.dp)) }
            }
            1 -> (0L..6L).forEach {
                val d = day.minusDays(day.dayOfWeek.value - 1L).plusDays(it)
                Cell(d, Modifier.fillMaxWidth().height(Prefs.cell.dp), "${fmt(d, "EE, d MMM")}  ${type(d)?.name ?: ""}")
            }
            2 -> {
                Row { listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { Text(it, Modifier.weight(1f).padding(4.dp)) } }
                val m = YearMonth.from(day)
                val cells = List(m.atDay(1).dayOfWeek.value - 1) { null } + (1..m.lengthOfMonth()).map { m.atDay(it) }
                cells.chunked(7).forEach { week ->
                    Row {
                        week.forEach { if (it == null) Spacer(Modifier.weight(1f)) else Cell(it, Modifier.weight(1f).height(Prefs.cell.dp), "${it.dayOfMonth}") }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            else -> (1..12).chunked(3).forEach { row ->
                Row {
                    row.forEach { n ->
                        val m = YearMonth.of(day.year, n)
                        Card({ onDay(m.atDay(1)); onZoom(2) }, Modifier.weight(1f).padding(3.dp)) {
                            Column(Modifier.padding(3.dp)) {
                                Text(fmt(m.atDay(1), "LLL"))
                                val cells = List(m.atDay(1).dayOfWeek.value - 1) { null } + (1..m.lengthOfMonth()).map { m.atDay(it) }
                                (cells + List(42 - cells.size) { null }).chunked(7).forEach { week ->
                                    Row { week.forEach { d ->
                                        Box(Modifier.weight(1f).aspectRatio(1f).background(
                                            d?.let { type(it) }?.let { Color(it.color) } ?: Color.Transparent, RoundedCornerShape(4.dp)), Alignment.Center) {
                                            if (d != null) Text("${d.dayOfMonth}", fontSize = 8.sp, lineHeight = 9.sp,
                                                color = if (type(d) != null) Color.White else MaterialTheme.colorScheme.onSurface)
                                        }
                                    } }
                                }
                            }
                        }
                    }
                }
            }
        }
        } }
    }
}
