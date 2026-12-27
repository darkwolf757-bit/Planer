package com.example.shift

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.URL
import java.net.URLEncoder
import kotlin.math.*

private suspend fun json(url: String) = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(url).openConnection()
        c.connectTimeout = 6000; c.readTimeout = 6000
        JSONObject(c.getInputStream().bufferedReader().readText())
    }.getOrNull()
}

private fun icon(code: Int) = when (code) {
    0 -> "☀️"; 1, 2 -> "⛅"; 3 -> "☁️"; 45, 48 -> "🌫"
    in 51..67, in 80..82 -> "🌧"; in 71..77, 85, 86 -> "🌨"; in 95..99 -> "⛈"; else -> "☁️"
}

@Composable
private fun Card2(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, content = content)

@Composable
fun WeatherScreen(startLat: Double, startLon: Double, close: () -> Unit) {
    var lat by remember { mutableDoubleStateOf(startLat) }
    var lon by remember { mutableDoubleStateOf(startLon) }
    var place by remember { mutableStateOf("Моё место") }
    var query by remember { mutableStateOf("") }
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var answer by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(lat, lon) {
        loading = true; answer = ""
        data = json("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&timezone=auto&forecast_days=2&wind_speed_unit=ms" +
            "&current=temperature_2m,apparent_temperature,weather_code,cloud_cover,wind_speed_10m,wind_direction_10m,relative_humidity_2m,surface_pressure" +
            "&hourly=temperature_2m,precipitation,weather_code&daily=sunrise,sunset")
        loading = false
    }
    Surface(Modifier.fillMaxSize(), color = Color(0xFF1F2A4A), contentColor = Color.White) {
        Column(Modifier.background(Brush.verticalGradient(listOf(Color(0xFF3A4A6B), Color(0xFF172042))))
            .safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(close) { Text("‹ Карта", color = Color.White) }
                Text(place, fontSize = 18.sp)
            }
            Field(query, "Город или посёлок") { query = it }
            Button({
                scope.launch {
                    val r = json("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ru&name=" + URLEncoder.encode(query, "UTF-8"))
                        ?.optJSONArray("results")?.optJSONObject(0)
                    if (r == null) answer = "Место не найдено" else {
                        place = r.getString("name"); lat = r.getDouble("latitude"); lon = r.getDouble("longitude")
                    }
                }
            }, enabled = query.isNotBlank()) { Text("Найти") }

            val o = data
            if (o == null) {
                Text(if (loading) "Загружаю…" else "Нет связи с сервером погоды. Попробуйте ещё раз.")
                Text(answer)
                return@Column
            }
            val now = o.getJSONObject("current")
            val hourly = o.getJSONObject("hourly")
            val times = hourly.getJSONArray("time")
            val temps = hourly.getJSONArray("temperature_2m")
            val rain = hourly.getJSONArray("precipitation")
            val codes = hourly.getJSONArray("weather_code")
            val hour = now.getString("time").take(13)
            val next = (0 until times.length()).filter { times.getString(it).take(13) >= hour }.take(24)
            val temp = now.getDouble("temperature_2m").roundToInt()
            val feels = now.getDouble("apparent_temperature").roundToInt()
            val wind = now.getDouble("wind_speed_10m")
            val from = now.getDouble("wind_direction_10m")
            val start = next.indexOfFirst { rain.getDouble(it) > 0.05 }
            val summary = if (start < 0) "Без осадков ближайшие 24 часа" else {
                val wet = next.drop(start).takeWhile { rain.getDouble(it) > 0.05 }
                "Осадки примерно с ${times.getString(wet.first()).takeLast(5)} до ${times.getString(wet.last()).takeLast(5)}"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$temp°", fontSize = 72.sp, lineHeight = 78.sp, modifier = Modifier.weight(1f))
                Text(icon(now.getInt("weather_code")), fontSize = 60.sp, lineHeight = 66.sp)
            }
            Text("ощущается как $feels°", fontSize = 18.sp, color = Color.White.copy(alpha = 0.65f))
            Text(summary, fontSize = 20.sp, lineHeight = 24.sp)

            // Лента по часам — сразу под строкой про осадки
            val daily = o.getJSONObject("daily")
            val sun = listOf("sunrise" to "восход", "sunset" to "закат").flatMap { (key, name) ->
                val a = daily.getJSONArray(key)
                List(a.length()) { a.getString(it) to name }
            }.filter { next.isNotEmpty() && it.first >= times.getString(next.first()) && it.first <= times.getString(next.last()) }
            val ribbon = (next.map { Triple(times.getString(it), icon(codes.getInt(it)), "${temps.getDouble(it).roundToInt()}°") } +
                sun.map { Triple(it.first, if (it.second == "восход") "🌅" else "🌇", it.second) }).sortedBy { it.first }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(5.dp)) {
                ribbon.forEach { (time, sign, value) ->
                    Card2(Modifier.width(64.dp)) {
                        Text(sign, fontSize = 22.sp, lineHeight = 26.sp)
                        Text(time.takeLast(5), color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                        Text(value, fontSize = 14.sp)
                    }
                }
            }

            // Компактные карточки показателей
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Card2(Modifier.weight(1f)) {
                    Text("☁️", fontSize = 20.sp)
                    Text("${now.optInt("cloud_cover", 0)}%", fontSize = 16.sp)
                    Text("облачность", style = MaterialTheme.typography.labelSmall)
                }
                Card2(Modifier.weight(1f)) {
                    Text("💧", fontSize = 20.sp)
                    Text("${now.getInt("relative_humidity_2m")}%", fontSize = 16.sp)
                    Text("влажность", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Card2(Modifier.weight(1f)) {
                    Text("💨", fontSize = 20.sp)
                    Text("${wind.roundToInt()} м/с", fontSize = 16.sp)
                    Text(listOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")[((from + 22.5) / 45).toInt() % 8] + " · ветер",
                        style = MaterialTheme.typography.labelSmall)
                }
                Card2(Modifier.weight(1f)) {
                    Text("🧭", fontSize = 20.sp)
                    Text("${(now.optDouble("surface_pressure", 0.0) / 1.333).roundToInt()} мм", fontSize = 16.sp)
                    Text("давление", style = MaterialTheme.typography.labelSmall)
                }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                Button({
                    answer = if (next.take(12).any { rain.getDouble(it) > 0.05 })
                        "Да, в ближайшие 12 часов ожидаются осадки." else "Нет, в ближайшие 12 часов сухо."
                }) { Text("Брать ли зонт?", fontSize = 13.sp) }
                Button({
                    answer = if (feels < 5) "Да, ощущается как $feels°." else "Не обязательно, ощущается как $feels°."
                }) { Text("Нужна ли шапка?", fontSize = 13.sp) }
            }
            if (answer.isNotEmpty()) Text(answer, fontSize = 14.sp)

            val comfort = (100 - abs(feels - 21) * 2 - wind * 2 - if (start == 0) 15 else 0).roundToInt().coerceIn(0, 100)
            Card2(Modifier.fillMaxWidth()) {
                Text("Индекс комфорта", style = MaterialTheme.typography.labelMedium)
                Text("$comfort", fontSize = 26.sp)
                Text("примерная оценка по температуре, ветру и осадкам", style = MaterialTheme.typography.labelSmall)
            }

            androidx.compose.ui.viewinterop.AndroidView(modifier = Modifier.fillMaxWidth().height(200.dp)
                .clip(RoundedCornerShape(24.dp)),
                factory = { c ->
                    org.osmdroid.config.Configuration.getInstance().userAgentValue = "Renardesk/2.4"
                    org.osmdroid.views.MapView(c).apply {
                        setTileSource(org.osmdroid.tileprovider.tilesource.XYTileSource("hot", 0, 19, 256, ".png",
                            arrayOf("https://a.tile.openstreetmap.fr/hot/")))
                        setMultiTouchControls(true); clipToOutline = true; controller.setZoom(10.0)
                        setOnTouchListener { v, _ -> v.parent.requestDisallowInterceptTouchEvent(true); false }
                        onResume()
                    }
                },
                update = { view ->
                    val here = org.osmdroid.util.GeoPoint(lat, lon)
                    view.controller.setCenter(here)
                    view.overlays.clear()
                    view.overlays.add(org.osmdroid.views.overlay.MapEventsOverlay(object : org.osmdroid.events.MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: org.osmdroid.util.GeoPoint): Boolean {
                            lat = p.latitude; lon = p.longitude; place = "Точка на карте"; return true
                        }
                        override fun longPressHelper(p: org.osmdroid.util.GeoPoint) = false
                    }))
                    view.overlays.add(org.osmdroid.views.overlay.Marker(view).apply { position = here; title = place })
                    view.invalidate()
                },
                onRelease = { it.onDetach() })
            Text("Коснитесь карты, чтобы узнать погоду там · © OpenStreetMap", style = MaterialTheme.typography.labelSmall)
            Text("Данные: Open-Meteo.com", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
fun WeatherStrip() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var text by remember { mutableStateOf("Загружаю погоду…") }
    var open by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf(here(context)) }
    LaunchedEffect(Sync.v) {
        at = here(context)
        text = weather(at.first, at.second, 0)
    }
    Button({ open = true }, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { Text("⛅ $text  ›", fontSize = 17.sp) }
    if (open) androidx.compose.ui.window.Dialog({ open = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        WeatherScreen(at.first, at.second) { open = false }
    }
}
