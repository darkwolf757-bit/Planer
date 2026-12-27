package com.example.shift

import android.app.*
import android.content.Context
import android.content.Intent

class KeepService : Service() {
    override fun onBind(i: Intent?): android.os.IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("bg", "Работа в фоне", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val ask = PendingIntent.getActivity(this, 1, Intent(this, VoiceActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, "bg").setSmallIcon(R.drawable.fox).setLargeIcon(android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher))
            .setContentTitle("Renardesk работает").setContentIntent(open)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, "🎤 Спросить лиса", ask).build()).build())
        return START_STICKY
    }
}

fun background(c: Context, on: Boolean) {
    val i = Intent(c, KeepService::class.java)
    runCatching { if (on) c.startForegroundService(i) else c.stopService(i) }
}
