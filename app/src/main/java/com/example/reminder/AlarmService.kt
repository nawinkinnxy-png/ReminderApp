
package com.example.reminder

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.*
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import java.util.Locale

class AlarmService : Service(), TextToSpeech.OnInitListener {
    companion object {
        const val RING = "ring"
        const val STOP = "stop"
        const val SNOOZE = "snooze"
        const val CH = "alarm"
        const val NID = 1
    }

    private val active = mutableListOf<Reminder>()
    private var tts: TextToSpeech? = null
    private var ready = false
    private var tone: ToneGenerator? = null
    private var wl: PowerManager.WakeLock? = null
    private val h = Handler(Looper.getMainLooper())
    private var count = 0

    private val loop = object : Runnable {
        override fun run() {
            if (active.isEmpty()) return
            if (++count > 30) {
                end(true)
                return
            }
            tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 700)
            (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)
                .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400), -1))
            h.postDelayed({ speak() }, 900)
            h.postDelayed(this, 9000)
        }
    }

    private fun speak() {
        if (!ready || active.isEmpty()) return
        val text = "ถึงเวลาแล้ว " + active.joinToString(" และ ") { it.msg }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "r")
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            RING -> {
                val r = Store.load(this).firstOrNull { it.id == i.getLongExtra("id", 0L) }
                if (r != null && active.none { it.id == r.id }) active.add(r)
                startFg()
                if (active.isEmpty()) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (wl == null) {
                    wl = (getSystemService(POWER_SERVICE) as PowerManager)
                        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reminder:ring")
                        .apply { acquire(6 * 60 * 1000L) }
                }
                if (tts == null) {
                    tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
                    tts = TextToSpeech(this, this)
                } else if (ready) {
                    count = 0
                    h.removeCallbacks(loop)
                    h.post(loop)
                }
            }
            STOP -> end(false)
            SNOOZE -> end(true)
        }
        return START_NOT_STICKY
    }

    override fun onInit(status: Int) {
        val engine = tts ?: return
        if (status == TextToSpeech.SUCCESS) {
            val result = engine.setLanguage(Locale("th", "TH"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.getDefault())
            }
            engine.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            ready = true
        }
        count = 0
        h.removeCallbacks(loop)
        h.post(loop)
    }

    private fun end(snooze: Boolean) {
        h.removeCallbacksAndMessages(null)
        tts?.stop()
        val all = Store.load(this)
        active.forEach { alarm ->
            val r = all.firstOrNull { it.id == alarm.id } ?: return@forEach
            if (snooze) {
                r.at = System.currentTimeMillis() + 5 * 60_000L
                Store.schedule(this, r)
            } else if (r.rep) {
                while (r.at <= System.currentTimeMillis()) r.at += 86_400_000L
                Store.schedule(this, r)
            } else {
                all.remove(r)
            }
        }
        Store.save(this, all)
        active.clear()
        if (wl?.isHeld == true) wl?.release()
        wl = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startFg() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH, "การแจ้งเตือน", NotificationManager.IMPORTANCE_HIGH)
                .apply {
                    setSound(null, null)
                    enableVibration(false)
                }
        )
        fun act(action: String, code: Int) = PendingIntent.getService(
            this, code, Intent(this, AlarmService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = if (active.isEmpty()) "ถึงเวลาแล้ว" else active.joinToString(" และ ") { it.msg }
        val n = NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("ถึงเวลาแล้ว")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .addAction(0, "รับทราบ", act(STOP, 1))
            .addAction(0, "เลื่อน 5 นาที", act(SNOOZE, 2))
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NID, n)
        }
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        tts?.shutdown()
        tone?.release()
        if (wl?.isHeld == true) wl?.release()
        super.onDestroy()
    }

    override fun onBind(i: Intent?): IBinder? = null
}
