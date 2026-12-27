package com.example.shift

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import kotlin.math.*

/** Мягкое лисье «фырк-фырк»: два коротких приглушённых выдоха. */
fun chuff() {
    runCatching {
        val rate = 22050
        val random = java.util.Random(3)
        val sound = ShortArray(rate * 38 / 100)
        var smooth = 0.0
        fun puff(start: Double, length: Double, pitch: Double) {
            val first = (start * rate).toInt()
            val count = (length * rate).toInt()
            for (i in 0 until count) {
                val x = i.toDouble() / count
                smooth += 0.22 * (random.nextDouble() * 2 - 1 - smooth)
                val tone = sin(2 * PI * pitch * (1 - 0.35 * x) * i / rate)
                val shape = sin(PI * x).pow(2) * (1 - 0.4 * x)
                sound[first + i] = ((smooth * 1.3 + tone * 0.25) * shape * 11000).toInt().coerceIn(-32000, 32000).toShort()
            }
        }
        puff(0.0, 0.11, 420.0)
        puff(0.17, 0.17, 340.0)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(sound.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        track.write(sound, 0, sound.size)
        track.play()
        Handler(Looper.getMainLooper()).postDelayed({ track.release() }, 900)
    }
}

/** Кнопка «Лис» в шторке быстрых настроек. */
class FoxTile : TileService() {
    @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        val i = Intent(this, VoiceActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (android.os.Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_IMMUTABLE))
        else startActivityAndCollapse(i)
    }
}
