package com.example.shift

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

fun photoFile(c: Context, name: String) = File(File(c.filesDir, "photos"), name)
fun Place.photoList() = photos.split(",").filter { it.isNotEmpty() }

fun loadPlaces(c: Context): List<Place> {
    val a = JSONArray(c.getSharedPreferences("places", 0).getString("json", "[]"))
    return List(a.length()) { a.getJSONObject(it) }.map {
        Place(it.getString("n"), it.getDouble("a"), it.getDouble("o"),
            it.optInt("s", 5), it.optString("r"), it.optString("p"), it.optBoolean("b", false))
    }
}

fun savePlaces(c: Context, list: List<Place>) =
    c.getSharedPreferences("places", 0).edit().putString("json", JSONArray(list.map {
        JSONObject().put("n", it.name).put("a", it.lat).put("o", it.lon)
            .put("s", it.stars).put("r", it.review).put("p", it.photos).put("b", it.bookmark)
    }).toString()).apply()

private fun keep(c: Context, uri: Uri): String? = runCatching {
    val bitmap = if (android.os.Build.VERSION.SDK_INT >= 28)
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.setTargetSampleSize(maxOf(1, maxOf(info.size.width, info.size.height) / 1280))
        }
    else c.contentResolver.openInputStream(uri)!!.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 })!!
    }
    val name = "${java.util.UUID.randomUUID()}.jpg"
    photoFile(c, name).apply { parentFile!!.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    name
}.getOrNull()

@Composable
private fun Photo(name: String, modifier: Modifier, small: Boolean = true) {
    val context = LocalContext.current
    val image = remember(name) {
        BitmapFactory.decodeFile(photoFile(context, name).path,
            BitmapFactory.Options().apply { inSampleSize = if (small) 4 else 1 })?.asImageBitmap()
    }
    if (image != null) Image(image, "Фото", modifier.clip(RoundedCornerShape(16.dp)),
        contentScale = if (small) ContentScale.Crop else ContentScale.Fit)
}

fun sharePlace(c: Context, p: Place) {
    val text = "${p.name} ${"★".repeat(p.stars)}\n${p.review}\nhttps://www.openstreetmap.org/?mlat=${p.lat}&mlon=${p.lon}#map=17/${p.lat}/${p.lon}"
    val uris = ArrayList(p.photoList().map { FileProvider.getUriForFile(c, "${c.packageName}.photos", photoFile(c, it)) })
    val i = Intent(if (uris.isEmpty()) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
        .setType(if (uris.isEmpty()) "text/plain" else "image/jpeg").putExtra(Intent.EXTRA_TEXT, text)
    if (uris.isNotEmpty()) {
        i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        i.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    c.open(Intent.createChooser(i, "Поделиться отзывом"))
}

@Composable
fun ReviewEditor(start: Place, close: () -> Unit, save: (Place) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var p by remember(start) { mutableStateOf(start) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            val added = withContext(Dispatchers.IO) { uris.mapNotNull { keep(context, it) } }
            p = p.copy(photos = (p.photoList() + added).take(8).joinToString(","))
            busy = false
        }
    }
    AlertDialog(onDismissRequest = close,
        title = { Text("Место и отзыв") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Field(p.name, "Название") { p = p.copy(name = it) }
            Row { (1..5).forEach { n ->
                TextButton({ p = p.copy(stars = n) }, contentPadding = PaddingValues(4.dp)) {
                    Text(if (n <= p.stars) "★" else "☆", style = MaterialTheme.typography.headlineSmall)
                }
            } }
            OutlinedTextField(p.review, { p = p.copy(review = it) }, label = { Text("Ваш отзыв") }, minLines = 3)
            TextButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy) {
                Text(if (busy) "Добавляю…" else "📷 Добавить фото")
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                p.photoList().forEach { name ->
                    Column {
                        Photo(name, Modifier.size(90.dp).padding(3.dp))
                        TextButton({ p = p.copy(photos = (p.photoList() - name).joinToString(",")) }) { Text("✕") }
                    }
                }
            }
        } },
        confirmButton = { TextButton({ save(p) }, enabled = p.name.isNotBlank() && !busy) { Text("Сохранить") } },
        dismissButton = { TextButton(close) { Text("Отмена") } })
}

@Composable
fun Reviews(
    places: List<Place>,
    close: () -> Unit,
    edit: (Place) -> Unit,
    show: (Place) -> Unit,
    delete: (Place) -> Unit,
    toggleBookmark: (Place) -> Unit
) {
    val context = LocalContext.current
    var big by remember { mutableStateOf<String?>(null) }
    var doomed by remember { mutableStateOf<Place?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var minStars by remember { mutableIntStateOf(0) }
    var sort by remember { mutableIntStateOf(0) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
                TextButton(close) { Text("‹ Карта") }
                Text("Мои отзывы", style = MaterialTheme.typography.headlineSmall)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(tab == 0, { tab = 0 }, { Text("Все") })
                    FilterChip(tab == 1, { tab = 1 }, { Text("★ Закладки") })
                    listOf(0, 3, 4, 5).forEach { n ->
                        FilterChip(minStars == n, { minStars = n }, { Text(if (n == 0) "Любые" else "★$n+") })
                    }
                    FilterChip(sort == 1, { sort = if (sort == 1) 0 else 1 }, { Text(if (sort == 1) "По звёздам" else "По дате") })
                }
                val filtered = places
                    .filter { (tab == 0 || it.bookmark) && it.stars >= minStars }
                    .let { if (sort == 1) it.sortedByDescending { p -> p.stars } else it.reversed() }
                if (filtered.isEmpty()) Text("Пока пусто.")
                filtered.forEach { p ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text("★".repeat(p.stars) + "☆".repeat((5 - p.stars).coerceAtLeast(0)),
                                color = androidx.compose.ui.graphics.Color(0xFFE3A82B))
                            if (p.review.isNotBlank()) Text(p.review)
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                p.photoList().forEach { name ->
                                    Photo(name, Modifier.size(130.dp).padding(3.dp).clickable { big = name })
                                }
                            }
                            Row {
                                TextButton({ show(p) }) { Text("На карте") }
                                TextButton({ edit(p) }) { Text("Изменить") }
                                TextButton({ sharePlace(context, p) }) { Text("Поделиться") }
                                TextButton({ toggleBookmark(p) }) { Text(if (p.bookmark) "★" else "☆") }
                                TextButton({ doomed = p }) { Text("✕") }
                            }
                        }
                    }
                }
            }
        }
    }
    big?.let { name -> Dialog({ big = null }) { Photo(name, Modifier.fillMaxWidth().clickable { big = null }, false) } }
    doomed?.let { p ->
        AlertDialog(onDismissRequest = { doomed = null }, title = { Text("Удалить «${p.name}»?") },
            confirmButton = { TextButton({
                p.photoList().forEach { photoFile(context, it).delete() }
                delete(p); doomed = null
            }) { Text("Удалить") } },
            dismissButton = { TextButton({ doomed = null }) { Text("Отмена") } })
    }
}
