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
import com.example.data.AvatarStore
import com.example.data.MessageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

class MessageNotificationListenerService : NotificationListenerService() {

    private data class ActiveNotificationSignature(
        val conversationKey: String,
        val messageCount: Int,
        val signatureHash: Int,
    )

    private data class GroupShortcutBinding(
        val conversationKey: String,
        val senderName: String,
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeNotificationSignatures = ConcurrentHashMap<String, ActiveNotificationSignature>()
    private val groupShortcutBindings = ConcurrentHashMap<String, GroupShortcutBinding>()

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

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.key?.let { activeNotificationSignatures.remove(it) }
        super.onNotificationRemoved(sbn)
    }

    private fun handleNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn == null) return
        val app = applicationContext as? LinePreviewApp ?: return
        val source = AppSource.fromPackageName(sbn.packageName) ?: return
        val effectiveRankingMap = rankingMap ?: runCatching { currentRanking }.getOrNull()

        serviceScope.launch {
            val prefs = app.preferencesRepository.preferencesFlow.first()
            if (!prefs.masterEnabled) return@launch

            val capturedSoundUri = NotificationContentExtractor.extractSoundUri(sbn, effectiveRankingMap)
            if (capturedSoundUri != null) {
                app.preferencesRepository.setCapturedOriginalSoundUri(source, capturedSoundUri.toString())
            }

            // Handle group summary notifications separately when replacing original notifications
            if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) {
                val sourceEnabled = when (source) {
                    AppSource.LINE -> prefs.captureLineEnabled
                    AppSource.LINE_WORKS -> prefs.captureLineWorksEnabled
                }
                val shouldCancelOriginal = prefs.replaceOriginalNotification && !prefs.keepOriginalNotification
                if (sourceEnabled && shouldCancelOriginal && app.previewNotificationManager.hasPostNotificationPermission()) {
                    cancelSummaryIfNoChildren(sbn)
                }
                return@launch
            }

            val rawExtracted = NotificationContentExtractor.extract(sbn) ?: return@launch
            val shortcutMapKey = rawExtracted.shortcutId?.let { "${rawExtracted.source.name}:$it" }
            val knownShortcutGroup = shortcutMapKey?.let { groupShortcutBindings[it] }

            val isGroupResolved = rawExtracted.isGroupChat || knownShortcutGroup != null
            val sourceEnabled = when (rawExtracted.source) {
                AppSource.LINE -> prefs.captureLineEnabled
                AppSource.LINE_WORKS -> prefs.captureLineWorksEnabled
            }
            if (!sourceEnabled) return@launch
            if (isGroupResolved && !prefs.captureGroupsEnabled) return@launch

            val (conversationKey, canonicalSenderName) = if (knownShortcutGroup != null) {
                knownShortcutGroup.conversationKey to knownShortcutGroup.senderName
            } else {
                app.messageRepository.resolveCanonicalConversation(
                    source = rawExtracted.source,
                    senderName = rawExtracted.senderName,
                    isGroupChat = isGroupResolved,
                )
            }

            if (isGroupResolved && shortcutMapKey != null) {
                groupShortcutBindings.putIfAbsent(
                    shortcutMapKey,
                    GroupShortcutBinding(
                        conversationKey = conversationKey,
                        senderName = canonicalSenderName,
                    ),
                )
            }

            val resolvedPayloads = if (canonicalSenderName != rawExtracted.senderName || isGroupResolved != rawExtracted.isGroupChat) {
                val fallbackMember = rawExtracted.senderName
                    .takeIf { it.isNotBlank() && it != canonicalSenderName }
                rawExtracted.payloads.map { payload ->
                    payload.copy(
                        senderName = canonicalSenderName,
                        subSender = payload.subSender ?: fallbackMember,
                        isGroupChat = isGroupResolved || payload.isGroupChat,
                    )
                }
            } else {
                rawExtracted.payloads
            }
            val extracted = rawExtracted.copy(
                senderName = canonicalSenderName,
                isGroupChat = isGroupResolved,
                payloads = resolvedPayloads,
            )

            // Store the original PendingIntent & avatar immediately so tapping goes directly to chat
            val directChatIntent = sbn.notification.contentIntent
                ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) sbn.notification.bubbleMetadata?.intent else null
            app.pendingIntentStore.put(conversationKey, directChatIntent)
            val avatarBitmap = NotificationContentExtractor.extractConversationAvatarBitmap(
                context = applicationContext,
                notification = sbn.notification,
                isGroupChat = isGroupResolved,
            )
            if (avatarBitmap != null) {
                app.avatarStore.put(conversationKey, avatarBitmap)
            }
            if (isGroupResolved) {
                val singleFallbackMember = extracted.payloads
                    .mapNotNull { it.subSender?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    .distinct()
                    .singleOrNull()
                val memberAvatars = NotificationContentExtractor.extractMemberAvatarBitmaps(
                    context = applicationContext,
                    notification = sbn.notification,
                    groupName = canonicalSenderName,
                    rawGroupName = rawExtracted.senderName,
                    fallbackMemberName = singleFallbackMember,
                )
                memberAvatars.forEach { (memberName, bmp) ->
                    app.avatarStore.put(
                        AvatarStore.buildMemberAvatarKey(conversationKey, memberName),
                        bmp,
                    )
                }
            }

            val sigHash = extracted.payloads.joinToString("\u0001") {
                "${it.subSender?.trim().orEmpty()}\u0002${it.messageText.trim()}"
            }.hashCode()
            val newSig = ActiveNotificationSignature(
                conversationKey = conversationKey,
                messageCount = extracted.payloads.size,
                signatureHash = sigHash,
            )
            val prevSig = activeNotificationSignatures.put(sbn.key, newSig)
            if (prevSig == newSig) {
                if (prefs.replaceOriginalNotification &&
                    !prefs.keepOriginalNotification &&
                    app.previewNotificationManager.hasPostNotificationPermission()
                ) {
                    cancelOriginalAndOrphanSummary(sbn)
                }
                return@launch
            }

            val wakeLock = runCatching {
                val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "linepreview:notif_dispatch")?.apply {
                    setReferenceCounted(false)
                    acquire(10_000L)
                }
            }.getOrNull()

            try {
                app.messageRepository.purgeExpiredMessages(prefs.historyRetentionHours)

                val inserted = app.messageRepository.recordIncomingBatch(
                    conversationKey = conversationKey,
                    payloads = extracted.payloads,
                )

                val chatEnhancedEnabled = app.messageRepository.isEnhancedNotificationEnabled(conversationKey)
                if (!chatEnhancedEnabled) return@launch

                if (inserted.isNotEmpty()) {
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
            val prefs = app.preferencesRepository.preferencesFlow.first()
            if (!prefs.masterEnabled) return@launch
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
                val normalizedMatch = if (extracted.isGroupChat) {
                    val targetSuffix = conversationKey.substringAfter(':', "")
                    conversationKey.startsWith("${extracted.source.name}:") &&
                        MessageRepository.normalizeGroupNameForMatching(extracted.senderName)
                            .equals(MessageRepository.normalizeGroupNameForMatching(targetSuffix), ignoreCase = true)
                } else {
                    false
                }
                if (key == conversationKey || normalizedMatch) {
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
