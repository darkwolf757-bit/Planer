@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.shift

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.load(this)
        if (getSharedPreferences("bg", 0).getBoolean("wake", false)) wake(this, true)
        if (getSharedPreferences("bg", 0).getBoolean("on", false)) background(this, true)
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize()) {
                    App()
                }
            }
        }
    }
}

@Composable
fun App() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var data by remember { mutableStateOf(load(context)) }
    var undo by remember { mutableStateOf<Map<String, Int>?>(null) }
    val pager = rememberPagerState(initialPage = Prefs.start) { 5 }
    val scope = rememberCoroutineScope()
    var zoom by remember { mutableIntStateOf(Prefs.zoom) }
    var day by remember { mutableStateOf(LocalDate.now()) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var brush by remember { mutableStateOf<Int?>(1) }
    var cycle by remember { mutableStateOf<Cycle?>(null) }
    var editType by remember { mutableStateOf<DayType?>(null) }
    var newCycle by remember { mutableStateOf(false) }
    var opDate by remember { mutableStateOf<LocalDate?>(null) }
    LaunchedEffect(Nav.go) { if (Nav.go >= 0) { pager.animateScrollToPage(Nav.go); Nav.go = -1 } }
    fun update(a: AppData) { data = a; save(context, a) }
    LaunchedEffect(Sync.v) { data = load(context) }

    fun tap(date: LocalDate) {
        if (Erase.on) { Erase.pick(date); return }
        undo = data.days
        val days = data.days.toMutableMap()
        val c = cycle
        val b = brush
        if (c != null) {
            val end = YearMonth.from(date).plusMonths(2).atEndOfMonth()
            var d: LocalDate = date
            var i = 0
            while (!d.isAfter(end)) {
                days[d.toString()] = c.ids[i++ % c.ids.size]
                d = d.plusDays(1)
            }
        } else if (b != null) {
            if (days[date.toString()] == b) days.remove(date.toString()) else days[date.toString()] = b
        }
        update(data.copy(days = days))
    }

    val glass = androidx.compose.ui.graphics.rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().drawWithContent {
        if (pager.currentPage == 2 || pager.currentPageOffsetFraction != 0f && pager.targetPage == 2) drawContent()
        else { glass.record { this@drawWithContent.drawContent() }; drawLayer(glass) }
    }) {
    Backdrop()
    Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp)) {
        HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = Prefs.swipe && pager.currentPage != 2, verticalAlignment = Alignment.Top) { tab ->
        Column(Modifier.fillMaxSize().graphicsLayer {
            val off = kotlin.math.abs(pager.currentPage - tab + pager.currentPageOffsetFraction).coerceAtMost(1f)
            alpha = 1f - off * 0.6f
            if (Prefs.style == 1) {
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                rotationY = -70f * off
                cameraDistance = 16f * density
            } else { scaleX = 1f - off * 0.08f; scaleY = scaleX }
        }.then(if (tab == 2) Modifier else Modifier.verticalScroll(rememberScrollState()))) {
            if (tab == 2) Box(Modifier.weight(1f).padding(bottom = 100.dp)) { MapScreen() }
            else if (tab == 0) {
                WeatherStrip()
                Zone { CalendarView(data, zoom, day, { zoom = it }, { day = it }, { tap(it) }, { opDate = it }) }
                Eraser(data, zoom, day) { update(it) }
                Zone {
                Text("Тип дня (удерживайте, чтобы изменить)", Modifier.padding(top = 12.dp))
                Chips {
                    data.types.forEach { t ->
                        Chip(t.name, Color(t.color), cycle == null && brush == t.id, { brush = t.id; cycle = null }) { editType = t }
                    }
                    Chip("+ Тип", Color.Gray, false, { editType = DayType(0, "", 0xFFF97316, 0) })
                }
                Text("График: выберите и нажмите на первый день")
                Chips {
                    data.cycles.forEach { c ->
                        Chip(c.name, Color.Gray, cycle == c, { cycle = if (cycle == c) null else c }) {
                            cycle = null
                            update(data.copy(cycles = data.cycles - c))
                        }
                    }
                    Chip("+ График", Color.Gray, false, { newCycle = true })
                }
                }
                Section("⏰ Будильник и таймер") { Alarms() }
                undo?.let { old -> TextButton({ update(data.copy(days = old)); undo = null }) { Text("Отменить последнее действие") } }
            } else if (tab == 1) {
                Money(data, { opDate = it }, { update(data.copy(ops = data.ops - it)) })
            } else if (tab == 3) {
                SettingsTab()
            } else if (tab == 4) {
                FoxAgent(data)
            }
            if (tab != 2) Spacer(Modifier.height(150.dp))
        }
        }
    }
    }
    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp)) {
        FoxBar(pager.currentPage, glass) { scope.launch { pager.animateScrollToPage(it) } }
    }
    }

    editType?.let { t -> TypeDialog(t, { editType = null },
        onDelete = {
            update(data.copy(types = data.types.filter { it.id != t.id },
                days = data.days.filterValues { it != t.id },
                cycles = data.cycles.filter { t.id !in it.ids }))
            undo = null; cycle = null; editType = null
        },
        onSave = { n ->
            val item = if (n.id == 0) n.copy(id = (data.types.maxOfOrNull { it.id } ?: 0) + 1) else n
            update(data.copy(types = if (n.id == 0) data.types + item else data.types.map { if (it.id == n.id) item else it }))
            editType = null
        })
    }
    if (newCycle) CycleDialog(data.types, { newCycle = false }) { update(data.copy(cycles = data.cycles + it)); newCycle = false }
    opDate?.let { d -> OpDialog(d, { opDate = null }) { update(data.copy(ops = data.ops + it)); opDate = null } }
}

fun total(data: AppData, m: YearMonth): Pair<Long, Long> {
    val shifts = data.days.filterKeys { it.startsWith(m.toString()) }.values
        .sumOf { id -> data.types.find { it.id == id }?.pay ?: 0L }
    val ops = data.ops.filter { it.date.startsWith(m.toString()) }
    return shifts + ops.filter { it.amount > 0 }.sumOf { it.amount } to -ops.filter { it.amount < 0 }.sumOf { it.amount }
}

@Composable
fun Chips(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), content = content)

@Composable
fun Chip(text: String, color: Color, selected: Boolean, onClick: () -> Unit, onLong: (() -> Unit)? = null) {
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Text(text, Modifier.padding(end = 8.dp).press(source).bubble(color, selected)
        .combinedClickable(interactionSource = source, indication = null, onClick = onClick, onLongClick = onLong)
        .padding(horizontal = 16.dp, vertical = 10.dp))
}

@Composable
fun Field(value: String, label: String, number: Boolean = false, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text))

@Composable
fun TypeDialog(t: DayType, close: () -> Unit, onDelete: () -> Unit, onSave: (DayType) -> Unit) {
    var name by remember { mutableStateOf(t.name) }
    var pay by remember { mutableStateOf(t.pay.toString()) }
    var color by remember { mutableLongStateOf(t.color) }
    AlertDialog(onDismissRequest = close,
        title = { Text("Тип дня") },
        text = { Column {
            Field(name, "Название") { name = it }
            Field(pay, "Оплата за день, ₽", true) { pay = it }
            Chips { listOf(0xFF3B82F6, 0xFF22C55E, 0xFF8B5CF6, 0xFFF97316, 0xFFEF4444, 0xFF14B8A6).forEach { c ->
                Chip(if (color == c) "✓" else "  ", Color(c), true, { color = c })
            } }
        } },
        confirmButton = { TextButton({ if (name.isNotBlank()) onSave(DayType(t.id, name, color, pay.toLongOrNull() ?: 0)) }) { Text("Сохранить") } },
        dismissButton = { if (t.id != 0) TextButton(onDelete) { Text("Удалить") } })
}

@Composable
fun CycleDialog(types: List<DayType>, close: () -> Unit, onSave: (Cycle) -> Unit) {
    var name by remember { mutableStateOf("") }
    var ids by remember { mutableStateOf(listOf<Int>()) }
    AlertDialog(onDismissRequest = close,
        title = { Text("Новый график") },
        text = { Column {
            Field(name, "Название") { name = it }
            Text("Нажимайте типы дней по порядку:")
            Chips { types.forEach { t -> Chip(t.name, Color(t.color), false, { ids = ids + t.id }) } }
            Text(ids.joinToString(" → ") { id -> types.first { it.id == id }.name })
            TextButton({ ids = ids.dropLast(1) }) { Text("Стереть последний") }
        } },
        confirmButton = { TextButton({ if (name.isNotBlank() && ids.isNotEmpty()) onSave(Cycle(name, ids)) }) { Text("Сохранить") } })
}

@Composable
fun OpDialog(date: LocalDate, close: () -> Unit, onSave: (List<Op>) -> Unit) {
    var inTitle by remember { mutableStateOf("") }
    var inSum by remember { mutableStateOf("") }
    var outTitle by remember { mutableStateOf("") }
    var outSum by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = close,
        title = { Text("$date") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Field(inTitle, "Доход: статья") { inTitle = it }
            Field(inSum, "Доход, ₽", true) { inSum = it }
            Field(outTitle, "Расход: статья") { outTitle = it }
            Field(outSum, "Расход, ₽", true) { outSum = it }
        } },
        confirmButton = { TextButton({
            val now = System.currentTimeMillis()
            val list = listOfNotNull(
                inSum.toLongOrNull()?.let { Op(now, date.toString(), inTitle.ifBlank { "Доход" }, kotlin.math.abs(it)) },
                outSum.toLongOrNull()?.let { Op(now + 1, date.toString(), outTitle.ifBlank { "Расход" }, -kotlin.math.abs(it)) })
            if (list.isNotEmpty()) onSave(list)
        }) { Text("Сохранить") } })
}
