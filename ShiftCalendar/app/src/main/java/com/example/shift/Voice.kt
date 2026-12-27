package com.example.shift

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.net.URL
import java.time.LocalTime
import java.util.Locale

fun here(c: Context): Pair<Double, Double> {
    val m = c.getSystemService(android.location.LocationManager::class.java)
    val l = runCatching { m.getProviders(true).mapNotNull { m.getLastKnownLocation(it) }.maxByOrNull { it.time } }.getOrNull()
    val p = c.getSharedPreferences(if (c.getSharedPreferences("me", 0).contains("y")) "me" else "places", 0)
    if (l != null) savePlace(c, l.latitude, l.longitude)
    return if (l != null) l.latitude to l.longitude else p.getFloat("y", 55.75f).toDouble() to p.getFloat("x", 37.62f).toDouble()
}

private fun sky(code: Int) = when (code) {
    0 -> "ясно"; 1, 2 -> "переменная облачность"; 3 -> "пасмурно"; 45, 48 -> "туман"
    in 51..67, in 80..82 -> "дождь"; in 71..77, 85, 86 -> "снег"; in 95..99 -> "гроза"; else -> "облачно"
}

suspend fun weather(lat: Double, lon: Double, period: Int): String = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL("https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto").openConnection()
        c.connectTimeout = 8000; c.readTimeout = 8000
        val o = JSONObject(c.getInputStream().bufferedReader().readText())
        val d = o.getJSONObject("daily")
        fun day(i: Int) = "${sky(d.getJSONArray("weather_code").getInt(i))}, от ${d.getJSONArray("temperature_2m_min").getInt(i)} " +
            "до ${d.getJSONArray("temperature_2m_max").getInt(i)} градусов"
        when (period) {
            0 -> o.getJSONObject("current").let { "Сейчас ${it.getInt("temperature_2m")} градусов, ${sky(it.getInt("weather_code"))}." }
            1 -> "Сегодня ${day(0)}."
            2 -> "Завтра ${day(1)}."
            else -> (0..6).joinToString("\n") { "${d.getJSONArray("time").getString(it).takeLast(2)} числа: ${day(it)}." }
        }
    }.getOrDefault("Не получилось узнать погоду. Проверь интернет.")
}

suspend fun answer(c: Context, question: String): String {
    val q = question.lowercase().trim()
    val (lat, lon) = if ("погод" in q) locate(c) else here(c)
    val locked = c.getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
    val public = "погод" in q || "сколько врем" in q || "который час" in q || "какое число" in q || "какой сегодня день" in q
    if (locked && (q.startsWith("запомни") || !public))
        return "Телефон заблокирован. Здесь я говорю только время, дату и погоду."
    if (!locked) command(c, question)?.let { return it }
    return when {
        q.startsWith("запомни") -> {
            val fact = question.trim().drop(7).trim(' ', ',', ':')
            if (fact.isEmpty()) "Скажи, что запомнить." else { Brain.save(c, Brain.memory(c) + fact); "Запомнил: $fact" }
        }
        "погод" in q -> weather(lat, lon, if ("недел" in q) 3 else if ("завтра" in q) 2 else if ("сегодня" in q) 1 else 0)
        "сколько врем" in q || "который час" in q -> LocalTime.now().let { "Сейчас %d:%02d.".format(it.hour, it.minute) }
        "какое число" in q || "какой сегодня день" in q -> "Сегодня " + java.time.LocalDate.now()
            .format(java.time.format.DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale("ru"))) + "."
        else -> withContext(Dispatchers.Default) { Brain.ask(c, question) }
    }
}

private val unpacking = kotlinx.coroutines.sync.Mutex()

suspend fun voskModel(c: Context): Model = unpacking.withLock { unpack(c) }

private suspend fun unpack(c: Context): Model = withContext(Dispatchers.IO) {
    val dir = File(c.filesDir, "vosk")
    if (!File(dir, "ready").exists()) {
        dir.deleteRecursively(); dir.mkdirs()
        java.util.zip.ZipInputStream(c.assets.open("vosk.zip")).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val f = File(dir, e.name)
                check(f.canonicalPath.startsWith(dir.canonicalPath + File.separator))
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { zip.copyTo(it) } }
            }
        }
        File(dir, "ready").createNewFile()
    }
    Model(File(dir, "vosk-model-small-ru-0.22").absolutePath)
}

/** Короткий мягкий сигнал-«фырканье» перед прослушиванием. */
fun foxSniff() {
    runCatching {
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 45)
        tone.startTone(ToneGenerator.TONE_PROP_ACK, 90)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ tone.release() }, 160)
    }
}

@Composable
fun Listener(active: Boolean, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "ear").animateFloat(0f, 1f, infiniteRepeatable(tween(1400)), label = "wave")
    Canvas(modifier.size(190.dp)) {
        val k = size.width / 100
        if (active) repeat(3) {
            val p = (t + it / 3f) % 1f
            drawCircle(Color(0xFFF28A3E).copy(alpha = (1 - p) * 0.45f), (30 + 20 * p) * k)
        }
        fun shape(color: Color, vararg v: Float) = drawPath(Path().apply {
            moveTo(v[0] * k, v[1] * k)
            for (i in 2 until v.size step 2) lineTo(v[i] * k, v[i + 1] * k)
            close()
        }, color)
        val ear = if (active && t > 0.8f) 4f else 0f
        val orange = Color(0xFFF07F32)
        shape(orange, 20f, 48f, 22f - ear, 10f, 46f, 32f)
        shape(orange, 80f, 48f, 78f + ear, 10f, 54f, 32f)
        shape(Color(0xFF4A2A1C), 25f, 36f, 26f - ear, 19f, 37f, 31f)
        shape(Color(0xFF4A2A1C), 75f, 36f, 74f + ear, 19f, 63f, 31f)
        shape(orange, 16f, 54f, 30f, 30f, 50f, 26f, 70f, 30f, 84f, 54f, 50f, 84f)
        shape(Color.White, 16f, 54f, 38f, 56f, 50f, 70f, 50f, 84f)
        shape(Color.White, 84f, 54f, 62f, 56f, 50f, 70f, 50f, 84f)
        drawOval(Color(0xFF2B1A12), Offset(33 * k, 46 * k), Size(8 * k, 10 * k))
        drawOval(Color(0xFF2B1A12), Offset(59 * k, 46 * k), Size(8 * k, 10 * k))
        drawCircle(Color.White, 1.5f * k, Offset(36 * k, 49 * k))
        drawCircle(Color.White, 1.5f * k, Offset(62 * k, 49 * k))
        drawOval(Color(0xFF2B1A12), Offset(45 * k, 69 * k), Size(10 * k, 7 * k))
    }
}

class VoiceActivity : ComponentActivity() {
    private var heard by mutableStateOf("Нажмите на лиса и спросите")
    private var reply by mutableStateOf("")
    private var active by mutableStateOf(false)
    private var voice: TextToSpeech? = null
    private var model: Model? = null
    private var ears: SpeechService? = null
    private val scope = MainScope()
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (allowed()) listen() else heard = "Без микрофона я не слышу. Разрешите его в настройках."
    }
    private fun allowed() = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        Prefs.load(this)
        voice = TextToSpeech(this) {}
        setContent {
            AppTheme {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { finish() }, Alignment.BottomCenter) {
                    Surface(Modifier.fillMaxWidth().clickable {}, RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)) {
                        Column(Modifier.navigationBarsPadding().imePadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.clickable { listen() }) { Listener(active) }
                            Text(heard, fontSize = 20.sp)
                            if (reply.isNotEmpty()) Text(reply, Modifier.padding(top = 8.dp))
                            var typed by remember { mutableStateOf("") }
                            Field(typed, "Или напишите") { typed = it }
                            TextButton({ handle(typed); typed = "" }, enabled = typed.isNotBlank()) { Text("Отправить") }
                        }
                    }
                }
            }
        }
        if (allowed()) listen() else permissions.launch(arrayOf(android.Manifest.permission.RECORD_AUDIO,
            android.Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun stop() { ears?.stop(); ears?.shutdown(); ears = null; active = false }

    private fun handle(text: String) {
        stop()
        heard = text; reply = "Думаю…"
        scope.coroutineContext.cancelChildren()
        scope.launch {
            reply = answer(this@VoiceActivity, text)
            voice?.language = Locale("ru")
            voice?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "a")
        }
    }

    private fun listen() {
        if (!allowed()) return
        stop(); voice?.stop(); reply = ""; heard = "Готовлю уши…"
        foxSniff()
        scope.coroutineContext.cancelChildren()
        scope.launch {
            runCatching {
                val m = model ?: voskModel(this@VoiceActivity).also { model = it }
                ears = SpeechService(Recognizer(m, 16000f), 16000f).also { service ->
                    service.startListening(object : RecognitionListener {
                        fun part(json: String?, key: String) = runCatching { JSONObject(json!!).optString(key) }.getOrDefault("")
                        override fun onPartialResult(hypothesis: String?) { part(hypothesis, "partial").let { if (it.isNotBlank()) heard = it } }
                        override fun onResult(hypothesis: String?) { part(hypothesis, "text").let { if (it.isNotBlank()) handle(it) } }
                        override fun onFinalResult(hypothesis: String?) {}
                        override fun onError(exception: Exception?) { stop(); heard = "Микрофон занят. Нажмите на лиса ещё раз." }
                        override fun onTimeout() { stop(); heard = "Я ничего не услышал. Нажмите на лиса." }
                    }, 10000)
                }
                active = true; heard = "Слушаю…"
            }.onFailure { if (it is CancellationException) throw it; heard = "Не удалось запустить распознавание. Напишите вопрос." }
        }
    }

    override fun onStart() { super.onStart(); WakeService.running?.pause(true) }

    override fun onStop() {
        WakeService.running?.pause(false)
        stop(); voice?.stop(); scope.coroutineContext.cancelChildren()
        heard = "Нажмите на лиса и спросите"; reply = ""
        super.onStop()
    }

    override fun onDestroy() {
        voice?.shutdown(); scope.cancel()
        super.onDestroy()
    }
}
