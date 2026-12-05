package com.example.service

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.LinePreviewApp
import com.example.data.AppSource
import com.example.data.MessageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

class MessageNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeServiceRef = WeakReference(this)
        scanActiveNotificationSounds()
    }

    override fun onListenerDisconnected() {
        if (activeServiceRef?.get() === this) {
            activeServiceRef = null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isNotificationAccessGranted(applicationContext)) {
            runCatching {
                requestRebind(ComponentName(applicationContext, MessageNotificationListenerService::class.java))
            }
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        handleNotificationPosted(sbn, null)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        handleNotificationPosted(sbn, rankingMap)
    }

    private fun handleNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn == null) return
        val app = applicationContext as? LinePreviewApp ?: return
        val source = AppSource.fromPackageName(sbn.packageName) ?: return

        val effectiveRankingMap = rankingMap ?: runCatching { currentRanking }.getOrNull()
        val capturedSoundUri = NotificationContentExtractor.extractSoundUri(sbn, effectiveRankingMap)
        if (capturedSoundUri != null) {
            serviceScope.launch {
                app.preferencesRepository.setCapturedOriginalSoundUri(source, capturedSoundUri.toString())
            }
        }

        // Handle group summary notifications separately when replacing original notifications
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
            serviceScope.launch {
                val prefs = app.preferencesRepository.preferencesFlow.first()
                val sourceEnabled = when (source) {
                    AppSource.LINE -> prefs.captureLineEnabled
                    AppSource.LINE_WORKS -> prefs.captureLineWorksEnabled
                }
                val shouldCancelOriginal = prefs.replaceOriginalNotification && !prefs.keepOriginalNotification
                if (sourceEnabled && shouldCancelOriginal && app.previewNotificationManager.hasPostNotificationPermission()) {
                    cancelSummaryIfNoChildren(sbn)
                }
            }
            return
        }

        val extracted = NotificationContentExtractor.extract(sbn) ?: return
        val conversationKey = MessageRepository.buildConversationKey(
            source = extracted.source,
            senderName = extracted.senderName,
        )

        // Store the original PendingIntent & avatar immediately so tapping goes directly to chat
        val directChatIntent = sbn.notification.contentIntent
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) sbn.notification.bubbleMetadata?.intent else null
        app.pendingIntentStore.put(conversationKey, directChatIntent)
        val avatarBitmap = NotificationContentExtractor.extractAvatarBitmap(
            context = applicationContext,
            notification = sbn.notification,
        )
        app.avatarStore.put(conversationKey, avatarBitmap)

        val wakeLock = runCatching {
            val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "linepreview:notif_dispatch")?.apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        }.getOrNull()

        serviceScope.launch {
            try {
                val prefs = app.preferencesRepository.preferencesFlow.first()
                app.messageRepository.purgeExpiredMessages(prefs.historyRetentionHours)

                val sourceEnabled = when (extracted.source) {
                    AppSource.LINE -> prefs.captureLineEnabled
                    AppSource.LINE_WORKS -> prefs.captureLineWorksEnabled
                }
                if (!sourceEnabled) return@launch

                val inserted = app.messageRepository.recordIncomingBatch(
                    conversationKey = conversationKey,
                    payloads = extracted.payloads,
                )

                // Check per-chat enhanced notification setting
                val chatEnhancedEnabled = app.messageRepository.isEnhancedNotificationEnabled(conversationKey)
                if (!chatEnhancedEnabled) {
                    return@launch
                }

                val hasUnread = inserted.isNotEmpty() ||
                    app.messageRepository.getRecentUnreadMessagesForNotification(conversationKey, limit = 1).isNotEmpty()

                if (hasUnread) {
                    var stackedPosted = false
                    if (prefs.showStackedNotificationEnabled || prefs.replaceOriginalNotification) {
                        val useQuiet = when {
                            prefs.keepOriginalNotification && prefs.replaceOriginalNotification -> true
                            prefs.replaceOriginalNotification && !prefs.keepOriginalNotification -> !prefs.replaceWithSoundEnabled
                            else -> prefs.quietPreviewEnabled
                        }
                        val alertSoundUri = if (!useQuiet) {
                            app.previewNotificationManager.resolveAlertSoundUri(extracted.source, prefs)
                        } else {
                            null
                        }
                        stackedPosted = app.previewNotificationManager.postOrUpdatePreview(
                            conversationKey = conversationKey,
                            quietPreview = useQuiet,
                            alertSoundUri = alertSoundUri,
                        )
                    }

                    // Replace LINE / LINE WORKS original notification only when not keeping original
                    if (prefs.replaceOriginalNotification && !prefs.keepOriginalNotification && stackedPosted) {
                        cancelOriginalAndOrphanSummary(sbn)
                    }

                    if (prefs.bubble.bubbleEnabled) {
                        app.floatingBubbleOverlayController.showBubbleForConversationNow(
                            conversationKey = conversationKey,
                            preloadedPrefs = prefs.bubble,
                        )
                    }
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
            }
        }
    }

    private fun cancelOriginalAndOrphanSummary(sbn: StatusBarNotification) {
        try {
            cancelNotification(sbn.key)
            val groupKey = sbn.groupKey
            if (!groupKey.isNullOrBlank()) {
                val active = activeNotifications ?: return
                val sameGroup = active.filter {
                    it.packageName == sbn.packageName &&
                        it.groupKey == groupKey &&
                        it.key != sbn.key
                }
                val hasOtherChildren = sameGroup.any {
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
                }
                if (!hasOtherChildren) {
                    sameGroup
                        .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0 }
                        .forEach { cancelNotification(it.key) }
                }
            }
        } catch (_: SecurityException) {
        }
    }

    private fun cancelSummaryIfNoChildren(summarySbn: StatusBarNotification) {
        try {
            val active = activeNotifications ?: return
            val hasChildren = active.any {
                it.packageName == summarySbn.packageName &&
                    it.groupKey == summarySbn.groupKey &&
                    it.key != summarySbn.key &&
                    (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
            }
            if (!hasChildren) {
                cancelNotification(summarySbn.key)
            }
        } catch (_: SecurityException) {
        }
    }

    override fun onDestroy() {
        if (activeServiceRef?.get() === this) {
            activeServiceRef = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    fun scanActiveNotificationSounds() {
        val app = applicationContext as? LinePreviewApp ?: return
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        val rankingMap = runCatching { currentRanking }.getOrNull()
        serviceScope.launch {
            for (sbn in active) {
                val source = AppSource.fromPackageName(sbn.packageName) ?: continue
                val soundUri = NotificationContentExtractor.extractSoundUri(sbn, rankingMap)
                if (soundUri != null) {
                    app.preferencesRepository.setCapturedOriginalSoundUri(source, soundUri.toString())
                }
            }
        }
    }

    companion object {
        @Volatile
        private var activeServiceRef: WeakReference<MessageNotificationListenerService>? = null

        fun refreshActiveNotificationSounds() {
            activeServiceRef?.get()?.scanActiveNotificationSounds()
        }

        fun findActiveContentIntent(conversationKey: String): PendingIntent? {
            val service = activeServiceRef?.get() ?: return null
            val active = try {
                service.activeNotifications ?: return null
            } catch (_: SecurityException) {
                return null
            }
            for (sbn in active) {
                val extracted = NotificationContentExtractor.extract(sbn) ?: continue
                val key = MessageRepository.buildConversationKey(extracted.source, extracted.senderName)
                if (key == conversationKey) {
                    val intent = sbn.notification.contentIntent
                        ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) sbn.notification.bubbleMetadata?.intent else null
                    if (intent != null) return intent
                }
            }
            return null
        }

        fun isNotificationAccessGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
            val target = ComponentName(context, MessageNotificationListenerService::class.java)
            return flat.split(":").any { entry ->
                ComponentName.unflattenFromString(entry) == target
            }
        }
    }
}
