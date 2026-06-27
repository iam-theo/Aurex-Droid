package com.example.aurex.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.aurex.engine.WakeWordEngine

class AurexVoiceService : Service() {

    private var wakeWordEngine: WakeWordEngine? = null

    companion object {
        private const val CHANNEL_ID = "aurex_voice_channel"
        private const val NOTIFICATION_ID = 8818

        @Volatile
        private var isRunning = false
        fun isServiceRunning(): Boolean = isRunning

        @Volatile
        var onWakeDetectedCallback: (() -> Unit)? = null

        @Volatile
        var onStatusChangedCallback: ((String) -> Unit)? = null

        @Volatile
        var activeInstance: AurexVoiceService? = null
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        activeInstance = this
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d("AurexVoiceService", "Service started")
        
        // Build foreground notification
        val notification = buildNotification("Aurex Voice Wake Engine is Active", "Always listening for 'Hello Aurex'...")
        
        // On Android 14+ (SDK 34+), we must specify microphone foregroundServiceType
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        startWakeWordEngine()

        return START_STICKY
    }

    private fun startWakeWordEngine() {
        try {
            wakeWordEngine?.destroy()
            wakeWordEngine = WakeWordEngine(
                context = this,
                onWake = {
                    handleWakeWord()
                },
                onStatusUpdate = { status ->
                    Log.d("AurexVoiceService", "Engine Status: $status")
                    onStatusChangedCallback?.invoke(status)
                }
            )
            wakeWordEngine?.start()
        } catch (e: Exception) {
            Log.e("AurexVoiceService", "Error starting wake word engine", e)
            onStatusChangedCallback?.invoke("Error: ${e.localizedMessage}")
        }
    }

    private fun handleWakeWord() {
        Log.d("AurexVoiceService", "Wake word detected inside background service!")
        
        // Stop/pause wake-word engine so we don't double trigger
        wakeWordEngine?.stop()

        // 1. Notify active ViewModel if any
        val callback = onWakeDetectedCallback
        if (callback != null) {
            callback.invoke()
        } else {
            // 2. If no active ViewModel, bring MainActivity to foreground so the user can interact
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra("voice_assist_trigger", true)
            }
            startActivity(intent)
        }
    }

    fun resumeWakeWord() {
        Log.d("AurexVoiceService", "Resuming wake word engine")
        wakeWordEngine?.start()
    }

    fun pauseWakeWord() {
        Log.d("AurexVoiceService", "Pausing wake word engine")
        wakeWordEngine?.stop()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        activeInstance = null
        wakeWordEngine?.stop()
        wakeWordEngine?.destroy()
        wakeWordEngine = null
        Log.d("AurexVoiceService", "Service destroyed")
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Aurex System Service"
            val descriptionText = "Always-on audio monitor for 'Hello Aurex' voice triggers"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val pendingIntent = Intent(this, MainActivity::class.java).let { notificationIntent ->
            PendingIntent.getActivity(
                this, 
                0, 
                notificationIntent, 
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
    }
}
