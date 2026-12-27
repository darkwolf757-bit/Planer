package com.example.shift

import android.app.*
import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.*
import org.json.JSONObject
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

class WakeService : Service() {
    companion object { var running: WakeService? = null }
    private var ears: SpeechService? = null
    private var voice: TextToSpeech? = null
    private val scope = MainScope()
    private var waiting = 0L
    override fun onBind(i: Intent?): android.os.IBinder? = null
    fun pause(on: Boolean) { ears?.setPause(on); if (!on) ears?.reset() }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (ears != null) return START_NOT_STICKY
        val ok = runCatching {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel("wake", "Голосовая активация", NotificationManager.IMPORTANCE_LOW))
            startForeground(2, notice("Скажите «Эй, лис…»"))
        }.isSuccess
        if (!ok) { stopSelf(); return START_NOT_STICKY }
        running = this
        voice = TextToSpeech(this) {}
        scope.launch {
            runCatching {
                val model = voskModel(this@WakeService)
                ears = SpeechService(Recognizer(model, 16000f), 16000f).also { it.startListening(listener) }
            }.onFailure { stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun notice(title: String) = Notification.Builder(this, "wake")
        .setSmallIcon(android.R.drawable.ic_btn_speak_now)
        .setContentTitle(title)
        .setOnlyAlertOnce(true)
        .setVisibility(
            if (getSystemService(KeyguardManager::class.java).isKeyguardLocked)
                Notification.VISIBILITY_SECRET
            else Notification.VISIBILITY_PRIVATE
        )
        .build()

    private val listener = object : RecognitionListener {
        override fun onResult(hypothesis: String?) {
            val text = runCatching { JSONObject(hypothesis!!).getString("text") }.getOrDefault("").trim()
            if (text.isEmpty()) return
            getSystemService(NotificationManager::class.java).notify(2, notice("Слышу: $text"))
            val lower = text.lowercase()
            val wake = Regex("(^|\\s)(эй|э|ей|окей|слушай)?\\s*(лис[ауь]?|элис|лиз[аы]?|лист|лес|рыжий)(?=\\s|$|[,.!?])")
                .find(lower)
            val command = when {
                wake != null -> text.substring(wake.range.last + 1).trim()
                System.currentTimeMillis() < waiting -> text
                else -> return
            }
            if (command.isEmpty()) { waiting = System.currentTimeMillis() + 8000; say("Слушаю"); return }
            waiting = 0
            scope.launch { say(answer(this@WakeService, command)) }
        }
        override fun onPartialResult(hypothesis: String?) {}
        override fun onFinalResult(hypothesis: String?) {}
        override fun onError(exception: Exception?) { stopSelf() }
        override fun onTimeout() {}
    }

    private fun say(text: String) {
        pause(true)
        voice?.language = java.util.Locale("ru")
        voice?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "w")
        scope.launch { delay(600); while (voice?.isSpeaking == true) delay(300); pause(false) }
    }

    override fun onDestroy() {
        running = null; scope.cancel(); ears?.stop(); ears?.shutdown(); ears = null; voice?.shutdown()
        super.onDestroy()
    }
}

fun wake(c: Context, on: Boolean) {
    val i = Intent(c, WakeService::class.java)
    runCatching { if (on) c.startForegroundService(i) else c.stopService(i) }
}
