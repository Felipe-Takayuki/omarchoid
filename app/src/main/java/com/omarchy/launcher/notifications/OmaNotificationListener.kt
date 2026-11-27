package com.omarchy.launcher.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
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

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    @Volatile
    private var activeService: OmaNotificationListener? = null

    fun attach(service: OmaNotificationListener) {
        activeService = service
        _isConnected.value = true
        refreshFromService()
    }

    fun detach(service: OmaNotificationListener) {
        if (activeService === service) {
            activeService = null
            _isConnected.value = false
        }
    }

    fun ensureBound(context: Context) {
        if (activeService != null) return
        if (!isAccessEnabled(context)) return
        runCatching {
            val cn = ComponentName(context, OmaNotificationListener::class.java)
            NotificationListenerService.requestRebind(cn)
        }
    }

    fun refreshFromService() {
        val service = activeService ?: return
        val active = runCatching { service.activeNotifications }.getOrNull() ?: return

        val nonForeground = active.filter { sbn ->
            val isForeground = (sbn.notification.flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
            !isForeground && sbn.packageName != service.packageName
        }

        val regular = nonForeground
            .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
            .mapNotNull { toInline(it) }

        val packagesWithRegular = regular.map { it.packageName }.toSet()

        // Some apps only keep a group summary notification active (e.g. InboxStyle/MessagingStyle)
        val summaryFallback = nonForeground
            .filter {
                (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 &&
                    it.packageName !in packagesWithRegular
            }
            .mapNotNull { toInline(it) }

        val grouped = (regular + summaryFallback)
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
        val expected = ComponentName(context, OmaNotificationListener::class.java)
        return enabled.split(':').any { token ->
            val trimmed = token.trim()
            if (trimmed.isEmpty()) false
            else ComponentName.unflattenFromString(trimmed) == expected ||
                trimmed.equals(expected.flattenToString(), ignoreCase = true) ||
                trimmed.equals(expected.flattenToShortString(), ignoreCase = true)
        }
    }

    fun openAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        runCatching { context.startActivity(intent) }
    }

    private fun toInline(sbn: StatusBarNotification): InlineNotification? {
        val extras = sbn.notification.extras ?: return null
        val (title, text) = extractTitleAndText(extras)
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

    internal fun extractTitleAndText(extras: Bundle): Pair<String, String> {
        val rawTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
        var title = rawTitle?.toString()?.trim().orEmpty()

        var text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        // Fallback for MessagingStyle notifications (WhatsApp, Messages, Telegram, Discord)
        if (text.isEmpty()) {
            val msgs = getParcelableArrayCompat(extras, Notification.EXTRA_MESSAGES)
            val lastBundle = msgs?.lastOrNull() as? Bundle
            if (lastBundle != null) {
                val msgText = lastBundle.getCharSequence("text")?.toString()?.trim().orEmpty()
                val senderName = extractSenderName(lastBundle)
                if (msgText.isNotEmpty()) {
                    text = if (senderName.isNotEmpty() && title.isNotEmpty() && !title.equals(senderName, ignoreCase = true)) {
                        "$senderName: $msgText"
                    } else {
                        msgText
                    }
                }
                if (title.isEmpty() && senderName.isNotEmpty()) {
                    title = senderName
                }
            }
        }

        // Fallback for InboxStyle notifications (EXTRA_TEXT_LINES)
        if (text.isEmpty()) {
            val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            val lastLine = lines?.lastOrNull { !it.isNullOrBlank() }?.toString()?.trim().orEmpty()
            if (lastLine.isNotEmpty()) {
                text = lastLine
            }
        }

        if (text.isEmpty()) {
            text = (extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT))?.toString()?.trim().orEmpty()
        }

        return title to text
    }

    @Suppress("DEPRECATION")
    private fun getParcelableArrayCompat(extras: Bundle, key: String): Array<Parcelable>? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(key, Parcelable::class.java)
        } else {
            extras.getParcelableArray(key)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractSenderName(msgBundle: Bundle): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                msgBundle.getParcelable("sender_person", Person::class.java)
            } else {
                msgBundle.getParcelable("sender_person") as? Person
            }
            val name = person?.name?.toString()?.trim()
            if (!name.isNullOrEmpty()) return name
        }
        return msgBundle.getCharSequence("sender")?.toString()?.trim().orEmpty()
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
