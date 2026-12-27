package com.example.shift

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

val palette = listOf(0xFFE0784A, 0xFF5F9E86, 0xFF5B86D6, 0xFF9575CD, 0xFFD39B35)
val backgrounds = listOf(
    listOf(0xFF0B1F14, 0xFF1E3B2A),
    listOf(0xFF0E1A33, 0xFF2B3F6E),
    listOf(0xFF2A1E14, 0xFF4A3220),
    listOf(0xFF14211F, 0xFF1F3A36)
)

object Prefs {
    var accent by mutableIntStateOf(-1)
    var bg by mutableIntStateOf(0)
    var style by mutableIntStateOf(0)
    var mode by mutableIntStateOf(1)
    var skin by mutableIntStateOf(0)
    var dark by mutableStateOf(true)
    var corner by mutableIntStateOf(14)
    var cell by mutableIntStateOf(52)
    var font by mutableIntStateOf(100)
    var start by mutableIntStateOf(0)
    var zoom by mutableIntStateOf(2)
    var swipe by mutableStateOf(true)
    var haptic by mutableStateOf(false)
    var fox by mutableStateOf(true)
    var foxSize by mutableIntStateOf(90)
    private fun p(c: Context) = c.getSharedPreferences("ui", 0)
    fun load(c: Context) = p(c).let {
        accent = it.getInt("ac", -1); bg = it.getInt("bg", 0); style = it.getInt("s", 0)
        mode = it.getInt("md", if (style == 0) 1 else 0); skin = it.getInt("sk", 0)
        dark = mode == 1; corner = it.getInt("r", 14)
        cell = it.getInt("h", 52); font = it.getInt("f", 100)
        start = it.getInt("st", 0); zoom = it.getInt("z", 2); swipe = it.getBoolean("sw", true)
        haptic = false; fox = it.getBoolean("fx", true); foxSize = it.getInt("fs", 90)
    }
    fun save(c: Context) = p(c).edit().putInt("ac", accent).putInt("bg", bg).putInt("s", style)
        .putInt("md", mode).putInt("sk", skin).putInt("r", corner)
        .putInt("h", cell).putInt("f", font)
        .putInt("st", start).putInt("z", zoom).putBoolean("sw", swipe)
        .putBoolean("hp", false).putBoolean("fx", fox).putInt("fs", foxSize).apply()
}

class Skin(val light: List<Long>, val dark: List<Long>, val accentLight: Long, val accentDark: Long, val radius: Int)

val skins = listOf(
    Skin(listOf(0xFFDDF1FF, 0xFFFFF1F6), listOf(0xFF06140F, 0xFF17402A), 0, 0, 28),
    Skin(listOf(0xFFFEF7FF, 0xFFFEF7FF), listOf(0xFF141218, 0xFF141218), 0xFF6750A4, 0xFFD0BCFF, 16),
    Skin(listOf(0xFFECEFF4, 0xFFE5E9F0), listOf(0xFF2E3440, 0xFF3B4252), 0xFF5E81AC, 0xFF88C0D0, 14),
    Skin(listOf(0xFFF8F1E3, 0xFFEFE2CA), listOf(0xFF2A241C, 0xFF1C1712), 0xFFA8653A, 0xFFE0A877, 10))

@Suppress("DEPRECATION")
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    var hour by remember { mutableIntStateOf(java.time.LocalTime.now().hour) }
    LaunchedEffect(Unit) { while (true) { hour = java.time.LocalTime.now().hour; kotlinx.coroutines.delay(30_000) } }
    val accentIndex = Prefs.accent
    val modeIndex = Prefs.mode
    val skinIndex = Prefs.skin
    val dark = modeIndex == 1 || modeIndex == 2 && (hour < 7 || hour >= 19)
    SideEffect { Prefs.dark = dark }
    val k by animateFloatAsState(if (dark) 1f else 0f, tween(1500), label = "theme")
    val skin = skins[skinIndex]
    fun mix(a: Long, b: Long) = lerp(Color(a), Color(b), k)
    val accent = if (accentIndex >= 0) Color(palette[accentIndex])
    else if (skinIndex == 0) Color(palette[0])
    else mix(skin.accentLight, skin.accentDark)
    val text = mix(0xFF201C1A, 0xFFF1EDE8)
    val background = mix(skin.light[0], skin.dark[0])
    val card = mix(0xCCFFFFFF, 0x55606878)
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = accent, background = background, surface = background, surfaceVariant = card,
        surfaceContainerHighest = card, onSurface = text, onBackground = text, onSurfaceVariant = text)
    val view = LocalView.current
    SideEffect { view.systemUiVisibility = if (dark) 0 else 0x2000 }
    val assets = LocalContext.current.assets
    val font = remember {
        runCatching { androidx.compose.ui.text.font.FontFamily(android.graphics.Typeface.createFromAsset(assets, "font.ttf")) }
            .getOrDefault(androidx.compose.ui.text.font.FontFamily.SansSerif)
    }
    val family = font
    val type = Typography().run { copy(
        bodyLarge = bodyLarge.copy(fontFamily = family), bodyMedium = bodyMedium.copy(fontFamily = family),
        bodySmall = bodySmall.copy(fontFamily = family), labelLarge = labelLarge.copy(fontFamily = family),
        labelSmall = labelSmall.copy(fontFamily = family), titleMedium = titleMedium.copy(fontFamily = family),
        headlineSmall = headlineSmall.copy(fontFamily = family)) }
    val round = androidx.compose.foundation.shape.RoundedCornerShape(skin.radius.dp)
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale * (Prefs.font - 10) / 100f)) {
        MaterialTheme(colors, Shapes(extraSmall = round, small = round, medium = round), type, content)
    }
}

data class Note(val id: Long, val date: String, val text: String, val color: Int, val task: Boolean, val done: Boolean)

fun loadNotes(c: Context): List<Note> {
    val a = JSONArray(c.getSharedPreferences("notes", 0).getString("json", "[]"))
    return List(a.length()) { a.getJSONObject(it) }.map {
        Note(it.getLong("id"), it.getString("d"), it.getString("t"), it.getInt("c"), it.getBoolean("k"), it.getBoolean("x"))
    }
}

fun saveNotes(c: Context, n: List<Note>) = c.getSharedPreferences("notes", 0).edit().putString("json",
    JSONArray(n.map { JSONObject().put("id", it.id).put("d", it.date).put("t", it.text).put("c", it.color).put("k", it.task).put("x", it.done) }).toString()
).apply()

fun Context.open(i: Intent) = try { startActivity(i) } catch (e: Exception) {
    Toast.makeText(this, "Нет подходящего приложения", Toast.LENGTH_LONG).show()
}

@Composable
fun Choice(names: List<String>, selected: Int, onPick: (Int) -> Unit) = Chips {
    names.forEachIndexed { i, n -> Chip(n, MaterialTheme.colorScheme.primary, i == selected, { onPick(i) }) }
}

@Composable
fun Colors(selected: Int, any: Boolean, onPick: (Int) -> Unit) = Chips {
    if (any) Chip("Все цвета", Color.Gray, selected < 0, { onPick(-1) })
    palette.forEachIndexed { i, c -> Chip(if (i == selected) "✓" else "   ", Color(c), true, { onPick(i) }) }
}

@Composable
fun Alarms() {
    val context = LocalContext.current
    var minutes by remember { mutableStateOf("10") }
    var time by remember { mutableStateOf("07:00") }
    var label by remember { mutableStateOf("") }
    Text("Таймер и будильник", style = MaterialTheme.typography.titleMedium)
    Field(label, "Подпись напоминания") { label = it }
    Field(minutes, "Таймер, минут", true) { minutes = it }
    Button({
        val m = minutes.toIntOrNull()
        if (m != null && m in 1..1440) context.open(Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, m * 60).putExtra(AlarmClock.EXTRA_MESSAGE, label))
    }) { Text("Запустить таймер") }
    Field(time, "Будильник, ЧЧ:ММ") { time = it }
    Button({
        val t = runCatching { java.time.LocalTime.parse(time) }.getOrNull()
        if (t == null) Toast.makeText(context, "Формат: 07:30", Toast.LENGTH_SHORT).show()
        else context.open(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, t.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, t.minute).putExtra(AlarmClock.EXTRA_MESSAGE, label))
    }) { Text("Поставить будильник") }
}

@Composable
fun NotesTab(data: AppData) {
    val context = LocalContext.current
    var notes by remember { mutableStateOf(loadNotes(context)) }
    var places by remember { mutableStateOf(loadPlaces(context)) }
    var period by remember { mutableIntStateOf(0) }
    var anchor by remember { mutableStateOf(LocalDate.now()) }
    var kind by remember { mutableIntStateOf(0) }
    var color by remember { mutableIntStateOf(-1) }
    var query by remember { mutableStateOf("") }
    var edit by remember { mutableStateOf<Note?>(null) }
    var reviewEdit by remember { mutableStateOf<Place?>(null) }
    fun update(n: List<Note>) { notes = n; saveNotes(context, n) }

    val monday = anchor.minusDays(anchor.dayOfWeek.value - 1L)
    val (from, to) = when (period) {
        1 -> anchor to anchor
        2 -> monday to monday.plusDays(6)
        3 -> anchor.withDayOfMonth(1) to anchor.withDayOfMonth(anchor.lengthOfMonth())
        4 -> anchor.withDayOfYear(1) to anchor.withDayOfYear(anchor.lengthOfYear())
        else -> LocalDate.of(2000, 1, 1) to LocalDate.of(2100, 1, 1)
    }
    fun inside(date: String) = date >= from.toString() && date <= to.toString()
    fun step(n: Long) {
        anchor = when (period) {
            1 -> anchor.plusDays(n)
            2 -> anchor.plusWeeks(n)
            3 -> anchor.plusMonths(n)
            else -> anchor.plusYears(n)
        }
    }

    Zone {
    Choice(listOf("Всё", "День", "Неделя", "Месяц", "Год"), period) { period = it }
    if (period > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ step(-1) }) { Text("‹") }
            Text("$from — $to", Modifier.weight(1f))
            TextButton({ step(1) }) { Text("›") }
        }
        data.types.forEach { t ->
            val n = data.days.count { inside(it.key) && it.value == t.id }
            if (n > 0) Text("● ${t.name}: $n", color = Color(t.color))
        }
    }
    Choice(listOf("Все", "Заметки", "Задачи", "Активные", "Готовые", "Отзывы"), kind) { kind = it }
    if (kind < 5) {
        Colors(color, true) { color = it }
        Field(query, "Поиск") { query = it }
    }
    }

    if (kind == 5) {
        Button({ reviewEdit = Place("", 0.0, 0.0, 5, "", "") }) { Text("+ Отзыв") }
        Reviews(places, {}, { reviewEdit = it }, { p -> /* на карте */ },
            { p -> places = places - p; savePlaces(context, places) },
            { p -> places = places.map { if (it == p) it.copy(bookmark = !it.bookmark) else it }; savePlaces(context, places) })
    } else {
        Button({ edit = Note(0, (if (period == 0) LocalDate.now() else anchor).toString(), "", 0, false, false) }) { Text("+ Заметка") }

        notes.filter {
            inside(it.date) && (color < 0 || it.color == color) && it.text.contains(query, true) && when (kind) {
                1 -> !it.task
                2 -> it.task
                3 -> it.task && !it.done
                4 -> it.task && it.done
                else -> true
            }
        }.sortedBy { it.date }.forEach { n ->
            Card({ edit = n }, Modifier.fillMaxWidth().padding(vertical = 2.dp),
                colors = CardDefaults.cardColors(Color(palette[n.color]).copy(alpha = 0.22f))) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (n.task) Checkbox(n.done, { v -> update(notes.map { if (it.id == n.id) it.copy(done = v) else it }) })
                    Column {
                        Text(n.text, textDecoration = if (n.done) TextDecoration.LineThrough else null)
                        Text(n.date, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    edit?.let { start ->
        var n by remember { mutableStateOf(start) }
        val date = LocalDate.parse(n.date)
        AlertDialog(onDismissRequest = { edit = null },
            title = { Text("Заметка") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(n.text, { n = n.copy(text = it) }, label = { Text("Текст") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ n = n.copy(date = date.minusDays(1).toString()) }) { Text("‹") }
                    Text(n.date)
                    TextButton({ n = n.copy(date = date.plusDays(1).toString()) }) { Text("›") }
                }
                Colors(n.color, false) { n = n.copy(color = it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(n.task, { n = n.copy(task = it, done = false) }); Text("Это задача")
                }
                TextButton({
                    val time = date.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    context.open(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                        .putExtra(CalendarContract.Events.TITLE, n.text)
                        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, time))
                }) { Text("🔔 Напоминание в календаре") }
            } },
            confirmButton = { TextButton({
                if (n.text.isNotBlank()) {
                    update(if (n.id == 0L) notes + n.copy(id = System.currentTimeMillis()) else notes.map { if (it.id == n.id) n else it })
                    edit = null
                }
            }) { Text("Сохранить") } },
            dismissButton = { TextButton({ update(notes.filter { it.id != n.id }); edit = null }) { Text("Удалить") } })
    }
    reviewEdit?.let { start ->
        ReviewEditor(start, { reviewEdit = null }) { p ->
            places = if (start.name.isNotEmpty() && places.any { it.name == start.name }) places.map { if (it.name == start.name) p else it } else places + p
            savePlaces(context, places)
            reviewEdit = null
        }
    }
}

@Composable
fun Section(title: String, start: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(start) }
    Zone {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 4.dp, vertical = 1.dp)) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(if (open) "▲" else "▼", style = MaterialTheme.typography.labelSmall)
        }
        if (open) Column(Modifier.padding(horizontal = 4.dp), content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pick(title: String, names: List<String>, selected: Int, onPick: (Int) -> Unit) {
    Text(title, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.labelSmall)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        names.forEachIndexed { i, n ->
            FilterChip(
                selected = i == selected,
                onClick = { onPick(i) },
                label = { Text(n, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.height(26.dp)
            )
        }
    }
}

@Composable
private fun Toggle(title: String, hint: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 6.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            if (hint.isNotEmpty()) Text(hint, style = MaterialTheme.typography.labelSmall, maxLines = 2)
        }
        Switch(checked = on, onCheckedChange = change, modifier = Modifier.scale(0.75f))
    }
}

@Composable
fun SettingsTab() {
    val context = LocalContext.current
    val store = remember { context.getSharedPreferences("bg", 0) }
    var keep by remember { mutableStateOf(store.getBoolean("on", false)) }
    var hot by remember { mutableStateOf(store.getBoolean("wake", false)) }
    fun set(change: () -> Unit) { change(); Prefs.save(context) }
    fun hotword(on: Boolean) { hot = on; store.edit().putBoolean("wake", on).apply(); wake(context, on) }
    val mic = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { if (it) hotword(true) }
    val notify = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { background(context, keep) }

    Section("🎨 Оформление", true) {
        Pick("Тема", listOf("Лис-стекло", "Material 3", "Графит", "Бумага"), Prefs.skin) { set { Prefs.skin = it } }
        Pick("Режим", listOf("Светлый", "Тёмный", "По времени"), Prefs.mode) { set { Prefs.mode = it } }
        Pick("Цвет акцента", listOf("Из темы", "Лисий", "Шалфей", "Синий", "Лаванда", "Мёд"), Prefs.accent + 1) { set { Prefs.accent = it - 1 } }
        Pick("Фон", listOf("Стандарт", "Лес", "Ночь", "Тёплый", "Болото"), Prefs.bg) { set { Prefs.bg = it } }
        Pick("Размер текста", listOf("Мелкий", "Обычный", "Крупный"), listOf(90, 100, 115).indexOf(Prefs.font)) { set { Prefs.font = listOf(90, 100, 115)[it] } }
    }
    Section("📅 Календарь") {
        Pick("Вид при запуске", listOf("День", "Неделя", "Месяц", "Год"), Prefs.zoom) { set { Prefs.zoom = it } }
        Pick("Форма дней", listOf("Квадрат", "Мягкие", "Круглые"), listOf(4, 14, 26).indexOf(Prefs.corner)) { set { Prefs.corner = listOf(4, 14, 26)[it] } }
        Pick("Высота дней", listOf("Низкие", "Обычные", "Высокие"), listOf(44, 52, 68).indexOf(Prefs.cell)) { set { Prefs.cell = listOf(44, 52, 68)[it] } }
    }
    Section("🦊 Лис") {
        val sizes = listOf(64, 90, 120)
        Toggle("Прыгающая лисичка", "", Prefs.fox) { set { Prefs.fox = it } }
        if (Prefs.fox) Pick("Размер", listOf("Маленькая", "Средняя", "Большая"), sizes.indexOf(Prefs.foxSize)) { set { Prefs.foxSize = sizes[it] } }
        Toggle("Отклик на «Эй, лис»", "Микрофон включён постоянно и тратит батарею. Без этого зовите лиса долгим нажатием на кнопку.", hot) {
            if (it && context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != 0)
                mic.launch(android.Manifest.permission.RECORD_AUDIO)
            else hotword(it)
        }
    }
    Section("⚙️ Управление") {
        Pick("Открывать при запуске", listOf("График", "Деньги", "Карты", "Лис", "Ещё"), Prefs.start) { set { Prefs.start = it } }
        Pick("Переход страниц", listOf("Плавный", "Перелистывание"), Prefs.style) { set { Prefs.style = it } }
        Toggle("Свайп между страницами", "", Prefs.swipe) { set { Prefs.swipe = it } }
        Toggle("Работа в фоне", "Значок и кнопка лиса в шторке", keep) {
            keep = it
            store.edit().putBoolean("on", it).apply()
            if (it && android.os.Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0)
                notify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else background(context, it)
        }
    }
}
