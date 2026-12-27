@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.example.shift

import android.content.Intent
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.IconFactory
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.annotations.PolylineOptions
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.offline.*
import org.osmdroid.util.GeoPoint
import java.io.File

data class Place(
    val name: String, val lat: Double, val lon: Double,
    val stars: Int = 5, val review: String = "",
    val photos: String = "", val bookmark: Boolean = false
)

object MapState {
    var route by mutableStateOf<List<GeoPoint>>(emptyList())
    var info by mutableStateOf("")
    var selected by mutableStateOf<Place?>(null)
    var start: GeoPoint? = null
}

private fun styleUrl(i: Int) = "https://tiles.openfreemap.org/styles/" + listOf("liberty", "bright", "positron").getOrElse(i) { "liberty" }

@Composable
private fun Round(sign: String, onClick: () -> Unit) =
    FilledTonalButton(onClick, Modifier.size(52.dp), shape = CircleShape, contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.filledTonalButtonColors(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.onSurface),
        elevation = ButtonDefaults.filledTonalButtonElevation(6.dp)) { Text(sign, fontSize = 24.sp) }

@Composable
fun MapScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { context.getSharedPreferences("places", 0) }
    var places by remember {
        val a = JSONArray(store.getString("json", "[]"))
        mutableStateOf(List(a.length()) { a.getJSONObject(it) }.map {
            Place(it.getString("n"), it.getDouble("a"), it.getDouble("o"), it.optInt("s", 5),
                it.optString("r"), it.optString("p"), it.optBoolean("b", false))
        })
    }
    fun update(list: List<Place>) {
        places = list
        store.edit().putString("json", JSONArray(list.map {
            JSONObject().put("n", it.name).put("a", it.lat).put("o", it.lon)
                .put("s", it.stars).put("r", it.review).put("p", it.photos).put("b", it.bookmark)
        }).toString()).apply()
    }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var me by remember { mutableStateOf<GeoPoint?>(null) }
    var found by remember { mutableStateOf<List<Place>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var layers by remember { mutableStateOf(false) }
    var reviews by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Place?>(null) }
    var sky by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var degrees by remember { mutableStateOf("…") }

    var sheet by remember { mutableStateOf(false) }
    var sheetInfo by remember { mutableStateOf<PlaceInfo?>(null) }
    var loadingPoi by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun showHere(lat: Double, lon: Double) {
        scope.launch {
            loadingPoi = true
            val info = runCatching { placeHere(lat, lon) }.getOrNull()
            if (info != null) {
                sheetInfo = info
                sheet = true
            }
            loadingPoi = false
        }
    }

    LaunchedEffect(Nav.review) {
        Nav.review?.let {
            editing = it
            MapState.selected = it
            Nav.review = null
        }
    }

    fun go(lat: Double, lon: Double, zoom: Double = 16.0) {
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), zoom - 1), 800)
    }
    fun search(text: String) {
        MapState.info = "Ищу…"
        scope.launch {
            val at = map?.cameraPosition?.target?.let { it.latitude to it.longitude } ?: locate(context)
            runCatching { findPlaces(text, at.first, at.second) }.onSuccess { list ->
                found = list
                MapState.info = "Найдено: ${list.size}"
                list.firstOrNull()?.let { MapState.selected = it; go(it.lat, it.lon, 15.0) }
            }.onFailure { MapState.info = "Поиск не ответил, проверьте интернет" }
        }
    }
    fun locateMe() {
        MapState.info = "Определяю место…"
        scope.launch {
            val at = locate(context)
            savePlace(context, at.first, at.second)
            me = GeoPoint(at.first, at.second)
            go(at.first, at.second)
            MapState.info = ""
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) locateMe()
    }
    fun download() {
        val m = map ?: return
        val zoom = m.cameraPosition.zoom
        if (zoom < 11) { MapState.info = "Приблизьте карту до города или района"; return }
        MapState.info = "Начинаю загрузку…"
        val definition = OfflineTilePyramidRegionDefinition(styleUrl(store.getInt("layer", 0)),
            m.projection.visibleRegion.latLngBounds, zoom - 1, 14.0, context.resources.displayMetrics.density)
        OfflineManager.getInstance(context).createOfflineRegion(definition, "area".toByteArray(), object : OfflineManager.CreateOfflineRegionCallback {
            override fun onCreate(offlineRegion: OfflineRegion) {
                offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) {
                        val mb = status.completedResourceSize / 1_000_000
                        if (status.isComplete) MapState.info = "Район сохранён, $mb МБ"
                        else if (mb >= 50 || status.requiredResourceCount > 3000) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            MapState.info = "Слишком большой участок, приблизьте карту"
                        } else MapState.info = "Скачиваю, $mb МБ"
                    }
                    override fun onError(error: OfflineRegionError) { MapState.info = "Ошибка загрузки" }
                    override fun mapboxTileCountLimitExceeded(limit: Long) { MapState.info = "Превышен лимит участка" }
                })
                offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
            }
            override fun onError(error: String) { MapState.info = "Не удалось начать загрузку" }
        })
    }
    fun routeTo(p: Place) {
        val gps = context.getSystemService(LocationManager::class.java)
        val last = runCatching { gps.getProviders(true).firstNotNullOfOrNull { gps.getLastKnownLocation(it) } }.getOrNull()
        val from = MapState.start ?: me ?: last?.let { GeoPoint(it.latitude, it.longitude) }
        if (from == null) { MapState.info = "Нет GPS. Выберите старт долгим нажатием → «Отсюда»"; return }
        MapState.info = "Строю маршрут…"
        scope.launch {
            runCatching {
                val path = "/route/v1/driving/${from.longitude},${from.latitude};${p.lon},${p.lat}?overview=full&geometries=geojson"
                val text = runCatching { web("https://router.project-osrm.org$path") }
                    .getOrElse { web("https://routing.openstreetmap.de/routed-car$path") }
                JSONObject(text).getJSONArray("routes").getJSONObject(0)
            }.onSuccess { r ->
                val a = r.getJSONObject("geometry").getJSONArray("coordinates")
                MapState.route = List(a.length()) { GeoPoint(a.getJSONArray(it).getDouble(1), a.getJSONArray(it).getDouble(0)) }
                MapState.info = "На машине %.1f км, около %d мин".format(r.getDouble("distance") / 1000, (r.getDouble("duration") / 60).toInt())
            }.onFailure {
                MapState.info = "Открываю навигатор"
                context.open(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}")))
            }
        }
    }
    LaunchedEffect(Unit) {
        val at = here(context)
        savePlace(context, at.first, at.second)
        degrees = Regex("-?\\d+").find(weather(at.first, at.second, 0))?.value ?: "?"
    }

    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp))) {
        AndroidView(modifier = Modifier.fillMaxSize(),
            factory = { c ->
                MapLibre.getInstance(c)
                MapView(c, MapLibreMapOptions.createFromAttributes(c).textureMode(true)).apply {
                    onCreate(null); onStart(); onResume()
                    getMapAsync { m ->
                        m.setStyle(styleUrl(store.getInt("layer", 0)))
                        val saved = here(c)
                        m.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(store.getFloat("y", saved.first.toFloat()).toDouble(),
                            store.getFloat("x", saved.second.toFloat()).toDouble()), store.getFloat("z", 13f).toDouble()))
                        m.addOnMapClickListener { at -> showHere(at.latitude, at.longitude); true }
                        m.addOnMapLongClickListener { at -> MapState.selected = Place("Точка на карте", at.latitude, at.longitude, 0); true }
                        me = GeoPoint(saved.first, saved.second)
                        map = m
                    }
                }
            },
            onRelease = {
                map?.cameraPosition?.let { at ->
                    at.target?.let { t -> store.edit().putFloat("y", t.latitude.toFloat()).putFloat("x", t.longitude.toFloat())
                        .putFloat("z", at.zoom.toFloat()).apply() }
                }
                map = null
                it.onPause(); it.onStop(); it.onDestroy()
            })

        LaunchedEffect(map, places, found, MapState.selected, MapState.route, me) {
            val m = map ?: return@LaunchedEffect
            m.clear()
            if (MapState.route.isNotEmpty()) m.addPolyline(PolylineOptions()
                .addAll(MapState.route.map { LatLng(it.latitude, it.longitude) }).color(0xFF2E9E5B.toInt()).width(6f))
            val all = (places + found + listOfNotNull(MapState.selected)).distinctBy { it.lat to it.lon }
            all.forEach { m.addMarker(MarkerOptions().position(LatLng(it.lat, it.lon))) }
            me?.let {
                val icon = android.graphics.Bitmap.createBitmap(130, 130, android.graphics.Bitmap.Config.ARGB_8888)
                context.getDrawable(R.drawable.fox)!!.apply { setBounds(0, 0, 130, 130); draw(android.graphics.Canvas(icon)) }
                m.addMarker(MarkerOptions().position(LatLng(it.latitude, it.longitude)).icon(IconFactory.getInstance(context).fromBitmap(icon)))
            }
            m.setOnMarkerClickListener { marker ->
                all.firstOrNull { it.lat == marker.position.latitude && it.lon == marker.position.longitude }?.let { MapState.selected = it }
                true
            }
        }

        Column(Modifier.align(Alignment.TopCenter).padding(8.dp)) {
            Surface(shape = RoundedCornerShape(18.dp), shadowElevation = 6.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextField(query, { query = it }, Modifier.weight(1f), placeholder = { Text("Поиск: место или адрес") }, singleLine = true,
                        colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface))
                    TextButton({ search(query) }, enabled = query.isNotBlank()) { Text("🔍", fontSize = 20.sp) }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
                listOf("Кафе", "Аптека", "Магазин", "АЗС", "Банкомат").forEach { kind -> ElevatedAssistChip({ search(kind) }, { Text(kind) }) }
            }
            if (MapState.info.isNotEmpty()) Surface(shape = RoundedCornerShape(12.dp)) { Text(MapState.info, Modifier.padding(8.dp)) }
        }

        Column(Modifier.align(Alignment.CenterEnd).padding(8.dp), Arrangement.spacedBy(10.dp)) {
            Round("☰") { layers = true }
            Round("+") { map?.animateCamera(CameraUpdateFactory.zoomIn()) }
            Round("−") { map?.animateCamera(CameraUpdateFactory.zoomOut()) }
            Round("➤") { permission.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            ElevatedButton({ scope.launch { val at = here(context); sky = at } }, Modifier.padding(8.dp)) { Text("⛅ $degrees°", fontSize = 18.sp) }
            Text("© OpenStreetMap · OpenFreeMap", Modifier.padding(horizontal = 8.dp), fontSize = 10.sp, color = androidx.compose.ui.graphics.Color.DarkGray)
            MapState.selected?.let { p ->
                val saved = places.firstOrNull { it.lat == p.lat && it.lon == p.lon }
                val shown = saved ?: p
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), shadowElevation = 12.dp) {
                    Column(Modifier.padding(14.dp)) {
                        Row {
                            Text(shown.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton({ MapState.selected = null; MapState.route = emptyList(); MapState.start = null }) { Text("✕") }
                        }
                        if (shown.stars > 0) Text("★".repeat(shown.stars), color = androidx.compose.ui.graphics.Color(0xFFE3A82B))
                        if (shown.review.isNotBlank()) Text(shown.review, maxLines = 2)
                        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                            Button({ routeTo(shown) }) { Text("Маршрут сюда") }
                            FilledTonalButton({ MapState.start = GeoPoint(p.lat, p.lon); MapState.info = "Старт выбран, выберите конец"; MapState.selected = null }) { Text("Отсюда") }
                            FilledTonalButton({ editing = saved ?: p.copy(stars = 5, review = "") }) { Text(if (saved == null) "Сохранить" else "Отзыв") }
                            FilledTonalButton({ sharePlace(context, shown) }) { Text("Поделиться") }
                        }
                    }
                }
            }
        }
    }

    if (sheet) {
        ModalBottomSheet(onDismissRequest = { sheet = false }, sheetState = sheetState) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
                val info = sheetInfo
                if (info != null) {
                    Text(info.title, style = MaterialTheme.typography.titleLarge)
                    if (info.postcode.isNotBlank()) Text("Индекс: ${info.postcode}", style = MaterialTheme.typography.labelMedium)
                    if (info.subtitle.isNotBlank()) Text(info.subtitle, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(8.dp))
                    if (info.pois.isEmpty()) {
                        Text("В этом здании объектов не отмечено.")
                    } else {
                        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                            info.pois.forEach { p ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(p.icon, fontSize = 24.sp, modifier = Modifier.padding(end = 8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                                        val sub = listOf(p.category, p.address, p.hours).filter { it.isNotBlank() }.joinToString(" · ")
                                        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Column {
                                        TextButton({
                                            sheet = false
                                            MapState.selected = Place(p.name, p.lat, p.lon, 5, p.category)
                                        }) { Text("Маршрут") }
                                        TextButton({
                                            sheet = false
                                            val target = Place(p.name, p.lat, p.lon, 5, p.category)
                                            MapState.selected = target
                                            editing = target
                                        }) { Text("Карточка") }
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }

    if (layers) AlertDialog(onDismissRequest = { layers = false }, title = { Text("Карта") },
        text = { Column {
            listOf("Подробная", "Яркая", "Светлая").forEachIndexed { i, n ->
                TextButton({ store.edit().putInt("layer", i).apply(); map?.setStyle(styleUrl(i)); layers = false }) { Text(n) }
            }
            TextButton({ layers = false; download() }) { Text("⬇ Скачать этот район") }
            TextButton({ layers = false; reviews = true }) { Text("⭐ Отзывы") }
        } },
        confirmButton = { TextButton({ layers = false }) { Text("Закрыть") } })
    if (reviews) Reviews(
        places,
        { reviews = false },
        { editing = it },
        { reviews = false; MapState.selected = it; go(it.lat, it.lon) },
        { update(places - it); MapState.selected = null },
        { p -> update(places.map { if (it == p) it.copy(bookmark = !it.bookmark) else it }) }
    )
    editing?.let { start ->
        ReviewEditor(start, { editing = null }) { p ->
            update(if (start in places) places.map { if (it == start) p else it } else places + p)
            MapState.selected = p; editing = null
        }
    }
    sky?.let { at ->
        Dialog({ sky = null }, DialogProperties(usePlatformDefaultWidth = false)) { WeatherScreen(at.first, at.second) { sky = null } }
    }
}
