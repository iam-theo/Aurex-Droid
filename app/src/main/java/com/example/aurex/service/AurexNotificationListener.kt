package com.example.aurex.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class AurexNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        val pack = sbn?.packageName ?: return
        val extras = sbn.notification.extras
        val title = extras?.getString("android.title") ?: ""
        val text = extras?.getCharSequence("android.text")?.toString() ?: ""
        
        Log.d("AurexNotification", "New Notification from $pack: Title: $title, Text: $text")
        
        synchronized(notificationLock) {
            recentNotifications = listOf(NotificationData(pack, title, text)) + recentNotifications.take(19)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d("AurexNotification", "Notification Listener connected")
        instance = this
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instance = null
    }

    companion object {
        @Volatile
        private var instance: AurexNotificationListener? = null
        private val notificationLock = Any()
        
        @Volatile
        var recentNotifications = emptyList<NotificationData>()
            private set

        fun getInstance(): AurexNotificationListener? = instance

        fun isEnabled(): Boolean = instance != null

        fun clearNotifications() {
            synchronized(notificationLock) {
                recentNotifications = emptyList()
            }
        }
    }
}

data class NotificationData(
    val packageName: String,
    val title: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)
