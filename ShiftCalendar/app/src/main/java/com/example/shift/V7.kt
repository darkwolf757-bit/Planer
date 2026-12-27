package com.example.shift

import android.speech.tts.TextToSpeech
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.*

@Composable
fun Zone(content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val base = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    when (Prefs.skin) {
        1 -> Card(base, shape = RoundedCornerShape(10.dp)) { Column(Modifier.padding(8.dp), content = content) }
        2 -> Row(base.height(IntrinsicSize.Min).background(c.surfaceVariant)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(c.primary))
            Column(Modifier.weight(1f).padding(5.dp), content = content)
        }
        3 -> Column(base) {
            Box(Modifier.width(40.dp).height(5.dp).background(c.primary.copy(alpha = 0.5f)))
            ElevatedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(2.dp)) { Column(Modifier.padding(6.dp), content = content) }
        }
        else -> {
            val shape = RoundedCornerShape(10.dp)
            Column(base.background(Color.White.copy(alpha = if (Prefs.dark) 0.08f else 0.45f), shape)
                .border(1.dp, Color.White.copy(alpha = 0.25f), shape).padding(5.dp), content = content)
        }
    }
}

@Composable
fun Money(data: AppData, onAdd: (LocalDate) -> Unit, onDelete: (Op) -> Unit) {
    var period by remember { mutableIntStateOf(2) }
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var kind by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val from = when (period) { 0 -> anchor; 1 -> anchor.minusDays(anchor.dayOfWeek.value - 1L)
        2 -> anchor.withDayOfMonth(1); else -> anchor.withDayOfYear(1) }
    val to = when (period) { 0 -> anchor; 1 -> from.plusDays(6)
        2 -> YearMonth.from(anchor).atEndOfMonth(); else -> from.plusYears(1).minusDays(1) }
    fun inside(d: String) = d >= from.toString() && d <= to.toString()
    fun move(n: Long) { anchor = when (period) { 0 -> anchor.plusDays(n); 1 -> anchor.plusWeeks(n)
        2 -> anchor.plusMonths(n); else -> anchor.plusYears(n) } }
    val ops = data.ops.filter { inside(it.date) }
    val shifts = data.types.map { t -> t.name to t.pay * data.days.count { inside(it.key) && it.value == t.id } }.filter { it.second > 0 }
    fun group(list: List<Op>) = list.groupBy { it.title }.map { e -> e.key to abs(e.value.sumOf { it.amount }) }
    val income = shifts + group(ops.filter { it.amount > 0 })
    val expense = group(ops.filter { it.amount < 0 })
    val i = income.sumOf { it.second }
    val e = expense.sumOf { it.second }
    Text("NEW-ZONE", color = Color.Red)
    Zone {
        Choice(listOf("День", "Неделя", "Месяц", "Год"), period) { period = it }
        Row { TextButton({ move(-1) }) { Text("‹") }; Text("$from — $to", Modifier.weight(1f)); TextButton({ move(1) }) { Text("›") } }
        Choice(listOf("Всё", "Доходы", "Расходы"), kind) { kind = it }
        Field(query, "Поиск по статье") { query = it }
    }
    Zone {
        Text("Итог: ${i - e} ₽", fontSize = 18.sp)
        Text("Доход $i ₽ · расход $e ₽", fontSize = 13.sp)
        Button({ onAdd(if (LocalDate.now() in from..to) LocalDate.now() else from) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text("+ Доход / расход", fontSize = 12.sp) }
    }
    Zone { AllDonut((if (kind != 2) income.map { Triple(it.first, it.second, true) } else emptyList()) +
        (if (kind != 1) expense.map { Triple(it.first, it.second, false) } else emptyList())) }
    Zone {
        ops.filter { (kind == 0 || (kind == 1) == (it.amount > 0)) && it.title.contains(query, true) }.sortedBy { it.date }.forEach { op ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${op.date.drop(5)} ${op.title}: ${op.amount} ₽", Modifier.weight(1f), fontSize = 13.sp)
                TextButton({ onDelete(op) }, contentPadding = PaddingValues(2.dp)) { Text("✕", fontSize = 14.sp) }
            }
        }
    }
}

@Composable
fun AllDonut(items: List<Triple<String, Long, Boolean>>) {
    val colors = listOf(0xFF2E9E5B, 0xFF1E88E5, 0xFF00A3A3, 0xFF7CB342, 0xFF5C6BC0)
    val spent = listOf(0xFFE53935, 0xFFFB8C00, 0xFFD81B60, 0xFF8E24AA, 0xFFF4B400)
    val paint = items.mapIndexed { n, it -> Color((if (it.third) colors else spent)[n % 5]) }
    val total = items.sumOf { it.second }.coerceAtLeast(1)
    var picked by remember { mutableIntStateOf(-1) }
    Text("Все позиции · нажмите на сектор", fontSize = 12.sp)
    Box(Modifier.fillMaxWidth().padding(4.dp), androidx.compose.ui.Alignment.Center) {
        Canvas(Modifier.size(110.dp).pointerInput(items) {
            detectTapGestures { p ->
                val angle = (Math.toDegrees(atan2(p.y - size.height / 2.0, p.x - size.width / 2.0)) + 450) % 360
                var end = 0.0
                picked = items.indexOfFirst { end += 360.0 * it.second / total; angle < end }
            }
        }) {
            drawCircle(Color.Gray.copy(alpha = 0.25f), style = Stroke(30f))
            var start = -90f
            items.forEachIndexed { n, item ->
                val sweep = 360f * item.second / total
                drawArc(paint[n], start, sweep, false, style = Stroke(if (n == picked) 42f else 30f))
                start += sweep
            }
        }
        val item = items.getOrNull(picked)
        Text(if (item == null) "${items.size} поз." else "${item.first}\n${if (item.third) "+" else "−"}${item.second} ₽\n${item.second * 100 / total}%",
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontSize = 11.sp)
    }
    items.forEachIndexed { n, it ->
        Text("● ${it.first}: ${if (it.third) "+" else "−"}${it.second} ₽",
            Modifier.fillMaxWidth().clickable { picked = n }.padding(1.dp), color = paint[n], fontSize = 12.sp)
    }
}

@Composable
fun FoxAgent(data: AppData) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    val voice = remember { TextToSpeech(context) { ready = it == TextToSpeech.SUCCESS } }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }
    val month = YearMonth.now()
    val (income, expense) = total(data, month)
    val (_, before) = total(data, month.minusMonths(1))
    val days = data.days.filterKeys { it.startsWith(month.toString()) }
    val work = days.count { d -> data.types.any { it.id == d.value && it.pay > 0 } }
    val top = data.ops.filter { it.date.startsWith(month.toString()) && it.amount < 0 }.groupBy { it.title }
        .map { e -> e.key to -e.value.sumOf { it.amount } }.maxByOrNull { it.second }
    val tasks = loadNotes(context).count { it.task && !it.done }
    val tips = buildList {
        add("В этом месяце доход $income рублей, расход $expense.")
        if (income == 0L && expense == 0L) add("Пока мало данных. Отметь смены и расходы, и я подскажу больше.")
        else if (expense > income) add("Расходы выше дохода. Давай отложим необязательные покупки.")
        else add("Ты в плюсе. Попробуй отложить ${(income - expense) / 5} рублей в копилку.")
        if (before > 0 && expense > before) add("Трат уже на ${expense - before} рублей больше, чем в прошлом месяце.")
        top?.let { add("Больше всего уходит на «${it.first}»: ${it.second} рублей. Попробуй поставить на это лимит.") }
        if (work > 20) add("Рабочих дней уже $work. Не забудь про отдых!")
        if (tasks > 0) add("Открытых задач: $tasks. Начни с самой маленькой.")
    }
    Zone {
        Fox(false, 0f, Modifier.size(100.dp, 72.dp))
        Text("Лис-аналитик", fontSize = 18.sp)
    }
    Button({ context.startActivity(android.content.Intent(context, VoiceActivity::class.java)) }) { Text("🎤 Спросить голосом") }
    Chat()
    tips.forEach { Zone { Text(it, fontSize = 13.sp) } }
    Button({
        voice.language = Locale("ru")
        voice.setPitch(1.45f)
        voice.speak(tips.joinToString(" "), TextToSpeech.QUEUE_FLUSH, null, "fox")
    }, enabled = ready) { Text("🔊 Послушать лиса") }
}
