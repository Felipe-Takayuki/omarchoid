package com.omarchy.launcher.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class InlineNotification(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val contentIntent: PendingIntent?,
    val isOngoing: Boolean
)

object NotificationStore {
    private val _byPackage = MutableStateFlow<Map<String, List<InlineNotification>>>(emptyMap())
    val byPackage: StateFlow<Map<String, List<InlineNotification>>> = _byPackage.asStateFlow()

    @Volatile
    private var activeService: OmaNotificationListener? = null

    fun attach(service: OmaNotificationListener) {
        activeService = service
        refreshFromService()
    }

    fun detach(service: OmaNotificationListener) {
        if (activeService === service) {
            activeService = null
        }
    }

    fun refreshFromService() {
        val service = activeService ?: return
        val active = runCatching { service.activeNotifications }.getOrNull() ?: return
        val grouped = active
            .asSequence()
            .filter { sbn ->
                val notif = sbn.notification
                val isSummary = (notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                val isForeground = (notif.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
                !isSummary && !isForeground && sbn.packageName != service.packageName
            }
            .mapNotNull { sbn -> toInline(sbn) }
            .sortedByDescending { it.postTime }
            .groupBy { it.packageName }
        _byPackage.value = grouped
    }

    fun launch(notification: InlineNotification): Boolean {
        return try {
            notification.contentIntent?.send()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun dismiss(key: String) {
        runCatching { activeService?.cancelNotification(key) }
    }

    fun isAccessEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val cn = ComponentName(context, OmaNotificationListener::class.java).flattenToString()
        return enabled.split(':').any { it.equals(cn, ignoreCase = true) }
    }

    fun openAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    private fun toInline(sbn: StatusBarNotification): InlineNotification? {
        val extras = sbn.notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return null
        return InlineNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            title = title,
            text = text,
            postTime = sbn.postTime,
            contentIntent = sbn.notification.contentIntent,
            isOngoing = (sbn.notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        )
    }
}

class OmaNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationStore.attach(this)
    }

    override fun onListenerDisconnected() {
        NotificationStore.detach(this)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        NotificationStore.refreshFromService()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        NotificationStore.refreshFromService()
    }
}
