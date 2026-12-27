package com.example.shift

import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.provider.AlarmClock
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.resume

object Sync { var v by mutableIntStateOf(0) }
object Nav {
    var go by mutableIntStateOf(-1)
    var review by mutableStateOf<Place?>(null)
}

@Suppress("DEPRECATION")
suspend fun locate(c: Context): Pair<Double, Double> = withContext(Dispatchers.Main) {
    val m = c.getSystemService(LocationManager::class.java)
    val fix = withTimeoutOrNull(6000) {
        suspendCancellableCoroutine<android.location.Location?> { cont ->
            runCatching {
                val provider = if (m.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) LocationManager.NETWORK_PROVIDER else LocationManager.GPS_PROVIDER
                val listener = object : android.location.LocationListener {
                    override fun onLocationChanged(l: android.location.Location) { if (cont.isActive) cont.resume(l) }
                    override fun onProviderDisabled(p: String) {}
                    override fun onProviderEnabled(p: String) {}
                    override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                }
                m.requestSingleUpdate(provider, listener, android.os.Looper.getMainLooper())
                cont.invokeOnCancellation { m.removeUpdates(listener) }
            }.onFailure { cont.resume(null) }
        }
    }
    if (fix != null) { savePlace(c, fix.latitude, fix.longitude); fix.latitude to fix.longitude } else here(c)
}

fun savePlace(c: Context, lat: Double, lon: Double) =
    c.getSharedPreferences("me", 0).edit().putFloat("y", lat.toFloat()).putFloat("x", lon.toFloat()).apply()

suspend fun web(url: String): String = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection()
    c.connectTimeout = 8000; c.readTimeout = 10000
    c.setRequestProperty("User-Agent", "Renardesk/2.6 (+https://github.com/darkwolf757-bit/Planer)")
    c.getInputStream().bufferedReader().readText()
}

suspend fun findPlaces(query: String, lat: Double, lon: Double): List<Place> {
    val base = "https://nominatim.openstreetmap.org/search?format=json&limit=15&accept-language=ru&q=" +
        URLEncoder.encode(query, "UTF-8") + "&viewbox=${lon - 0.06},${lat + 0.04},${lon + 0.06},${lat - 0.04}"
    var a = JSONArray(web("$base&bounded=1"))
    if (a.length() == 0) { delay(1100); a = JSONArray(web(base)) }
    return List(a.length()) { a.getJSONObject(it) }.map {
        val full = it.getString("display_name")
        Place(it.optString("name").ifBlank { full.substringBefore(",") }, it.getDouble("lat"), it.getDouble("lon"), 0, full)
    }
}

private val numbers = ("ноль:0 один:1 одна:1 одну:1 два:2 две:2 три:3 четыре:4 пять:5 шесть:6 семь:7 восемь:8 девять:9 десять:10 " +
    "одиннадцать:11 двенадцать:12 тринадцать:13 четырнадцать:14 пятнадцать:15 шестнадцать:16 семнадцать:17 восемнадцать:18 " +
    "девятнадцать:19 двадцать:20 тридцать:30 сорок:40 пятьдесят:50 шестьдесят:60 семьдесят:70 восемьдесят:80 девяносто:90 " +
    "сто:100 двести:200 триста:300 четыреста:400 пятьсот:500 шестьсот:600 семьсот:700 восемьсот:800 девятьсот:900")
    .split(" ").associate { it.substringBefore(":") to it.substringAfter(":").toLong() }

fun digits(text: String): String {
    val out = mutableListOf<String>()
    var total = 0L; var cur = 0L; var room = 0L; var open = false
    fun flush() { if (open) out += (total + cur).toString(); total = 0; cur = 0; open = false }
    for (w in text.split(" ")) {
        val n = numbers[w]
        if (n != null) {
            if (open && n >= room) flush()
            cur += n; open = true
            room = if (n >= 100) 100 else if (n >= 20) 10 else 0
        } else if (w.startsWith("тысяч")) {
            total += maxOf(cur, 1) * 1000; cur = 0; open = true; room = 1000
        } else { flush(); out += w }
    }
    flush()
    return out.joinToString(" ")
}

private fun calc(expression: String): Double? = runCatching {
    val t = Regex("\\d+(\\.\\d+)?|[-+*/()]").findAll(expression).map { it.value }.toList()
    var i = 0
    lateinit var sum: () -> Double
    fun atom(): Double = when (val s = t[i++]) { "(" -> sum().also { i++ }; "-" -> -atom(); else -> s.toDouble() }
    fun product(): Double {
        var v = atom()
        while (i < t.size && (t[i] == "*" || t[i] == "/")) v = if (t[i++] == "*") v * atom() else v / atom()
        return v
    }
    sum = {
        var v = product()
        while (i < t.size && (t[i] == "+" || t[i] == "-")) v = if (t[i++] == "+") v + product() else v - product()
        v
    }
    sum().takeIf { i == t.size && it.isFinite() }
}.getOrNull()

suspend fun command(c: Context, raw: String): String? {
    val q = digits(raw.lowercase().replace("ё", "е").trim(' ', '.', '?', '!'))
    val date = if ("послезавтра" in q) LocalDate.now().plusDays(2) else if ("завтра" in q) LocalDate.now().plusDays(1) else LocalDate.now()
    fun clean(s: String) = s.replace(Regex("\\b(на )?(сегодня|завтра|послезавтра)\\b"), "").trim()
    val data = load(c)

    Regex("^(добавь |запиши )?(расход|потратил[а]?|доход|заработал[а]?|получил[а]?) (\\d+)(.*)").find(q)?.let { m ->
        val spent = m.groupValues[2].startsWith("расход") || m.groupValues[2].startsWith("потрат")
        val sum = m.groupValues[3].toLong()
        val title = clean(m.groupValues[4].replace(Regex("\\bрубл\\S*"), "")).removePrefix("на ").ifBlank { if (spent) "Расход" else "Доход" }
        save(c, data.copy(ops = data.ops + Op(System.currentTimeMillis(), date.toString(), title, if (spent) -sum else sum)))
        Sync.v++
        return "Записал ${if (spent) "расход" else "доход"} $sum рублей: $title, $date."
    }
    Regex("^(добавь |запиши |создай )?(заметк[ау]|задач[ау]|напомни)\\b(.*)").find(q)?.let { m ->
        val text = clean(m.groupValues[3]).removePrefix("мне ")
        if (text.isBlank()) return "Скажи, что записать."
        val task = !m.groupValues[2].startsWith("заметк")
        saveNotes(c, loadNotes(c) + Note(System.currentTimeMillis(), date.toString(), text, 0, task, false))
        Sync.v++
        return "${if (task) "Задача" else "Заметка"} на $date: $text."
    }
    if (q.startsWith("отметь") || q.startsWith("поставь")) data.types.firstOrNull { it.name.lowercase().replace("ё", "е").take(4) in q }?.let { type ->
        save(c, data.copy(days = data.days + (date.toString() to type.id))); Sync.v++
        return "Отметил $date как «${type.name}»."
    }
    val found = Regex("\\d+").findAll(q).map { it.value.toInt() }.toList()
    if (("таймер" in q || "будильник" in q) && found.isNotEmpty()) {
        val timer = "таймер" in q
        val i = if (timer) Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, found[0] * if ("час" in q) 3600 else if ("секунд" in q) 1 else 60)
            else Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, found[0]).putExtra(AlarmClock.EXTRA_MINUTES, found.getOrElse(1) { 0 })
        val ok = runCatching { c.startActivity(i.putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        return if (ok) "Передал в часы. Проверь, что ${if (timer) "таймер идет" else "будильник стоит"}." else "Часы не открылись."
    }
    if ("сколько" in q && ("заработал" in q || "потратил" in q || "доход" in q || "расход" in q)) {
        val (income, expense) = total(data, YearMonth.now())
        return "В этом месяце доход $income, расход $expense, остаток ${income - expense} рублей."
    }
    if ("мои задачи" in q || "какие задачи" in q || "что по задачам" in q) {
        val open = loadNotes(c).filter { it.task && !it.done }.sortedBy { it.date }
        return if (open.isEmpty()) "Открытых задач нет." else open.take(5).joinToString(". ") { "${it.date}: ${it.text}" }
    }
    if ("где я" in q || "мой адрес" in q || "я где" in q) {
        val (lat, lon) = locate(c)
        val a = reverseAddress(lat, lon)
        return if (a == null) "Не смог определить адрес. Проверь интернет."
        else "Ты сейчас: ${a.full}. Координаты ${"%.5f".format(lat)}, ${"%.5f".format(lon)}."
    }
    val math = q.replace("умножить на", "*").replace("разделить на", "/").replace("поделить на", "/").replace("плюс", "+")
        .replace("минус", "-").replace(Regex("(\\d+) процент\\S* от"), "$1/100*").replace(",", ".")
        .replace(Regex("^(сколько будет|посчитай|вычисли)"), "").trim()
    if (Regex("\\d").containsMatchIn(math) && Regex("[-+*/]").containsMatchIn(math) && Regex("[\\d\\s.+*/()-]+").matches(math))
        calc(math)?.let { return "Получается ${if (it % 1 == 0.0) it.toLong().toString() else "%.2f".format(it)}." }
    Regex("^(найди|где|поищи) (ближайш\\S+ )?(.+)").find(q)?.let { m ->
        val (lat, lon) = locate(c)
        return runCatching {
            val list = findPlaces(m.groupValues[3], lat, lon)
            if (list.isEmpty()) "Ничего не нашел." else list.take(3).joinToString("\n") {
                val d = FloatArray(1)
                android.location.Location.distanceBetween(lat, lon, it.lat, it.lon, d)
                "${it.name}, ${d[0].toInt()} метров"
            }
        }.getOrDefault("Поиск не ответил, проверь интернет.")
    }
    Regex("^(что такое|кто такой|кто такая|расскажи про) (.+)").find(q)?.let { m ->
        return runCatching {
            val s = JSONObject(web("https://ru.wikipedia.org/w/api.php?action=query&format=json&prop=extracts&exintro&explaintext&exsentences=3" +
                "&generator=search&gsrlimit=1&gsrsearch=" + URLEncoder.encode(m.groupValues[2], "UTF-8")))
                .getJSONObject("query").getJSONObject("pages")
            s.getJSONObject(s.keys().next()).getString("extract") + " (Википедия)"
        }.getOrDefault("Не нашел. Проверь интернет.")
    }
    Regex("^(построй |проложи |маршрут )?(от (.+?))? ?(до|к) (.+)").find(q)?.let { m ->
        val fromText = m.groupValues[3].trim()
        val toText = m.groupValues[5].trim()
        val to = geocodePlace(toText) ?: run {
            val (lat, lon) = locate(c)
            findPlaces(toText, lat, lon).firstOrNull()?.let { it.lat to it.lon }
        }
        if (to == null) return "Не нашел «$toText». Уточни адрес или название."
        val start = if (fromText.isNotBlank()) geocodePlace(fromText) ?: locate(c) else locate(c)
        MapState.start = org.osmdroid.util.GeoPoint(start.first, start.second)
        Nav.go = 2
        routeToFrom(c, start, Place(toText, to.first, to.second, 0))
        return "Строю маршрут: ${fromText.ifBlank { "от тебя" }} → $toText."
    }
    Regex("^(напиши |оставь )?отзыв (на |о )?(.+)").find(q)?.let { m ->
        val target = m.groupValues[3].trim()
        val (lat, lon) = locate(c)
        val found = findPlaces(target, lat, lon).firstOrNull()
        if (found == null) return "Не нашел «$target» для отзыва."
        Nav.review = Place(found.name, found.lat, found.lon, 5, "", "", false)
        Nav.go = 2
        return "Открываю карточку для отзыва: ${found.name}."
    }
    return null
}

suspend fun routeToFrom(c: Context, from: Pair<Double, Double>, dest: Place) {
    runCatching {
        val path = "/route/v1/driving/${from.second},${from.first};${dest.lon},${dest.lat}?overview=full&geometries=geojson"
        val text = runCatching { web("https://router.project-osrm.org$path") }
            .getOrElse { web("https://routing.openstreetmap.de/routed-car$path") }
        val r = JSONObject(text).getJSONArray("routes").getJSONObject(0)
        val a = r.getJSONObject("geometry").getJSONArray("coordinates")
        MapState.route = List(a.length()) { org.osmdroid.util.GeoPoint(a.getJSONArray(it).getDouble(1), a.getJSONArray(it).getDouble(0)) }
    }
}
