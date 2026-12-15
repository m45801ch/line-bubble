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
    /**
     * 由本 App 主動取消的來源通知 key。
     *
     * 「替換原始通知」模式會主動取消 LINE 的通知，這同樣會觸發
     * [onNotificationRemoved]；用這個集合區分「我們自己取消的」與
     * 「使用者點擊／清除的」，避免誤刪剛建立好的預覽通知。
     */
    private val selfCancelledNotificationKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * 取消來源 App 的通知，並記錄為「本 App 主動取消」。
     */
    private fun cancelSourceNotification(key: String) {
        selfCancelledNotificationKeys.add(key)
        runCatching { cancelNotification(key) }
    }

    override fun onCreate() {
        super.onCreate()
        // 保存 Application context，讓 companion 的靜態方法能在服務未連線時要求重新綁定。
        appContextRef = WeakReference(applicationContext)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeServiceRef = WeakReference(this)
        appContextRef = WeakReference(applicationContext)
        scanActiveNotificationSounds()
        // 服務重新綁定後，若目前是「替換原始通知」模式，
        // 需清除通知列中殘留的原版通知，避免同時看到兩份。
        val app = applicationContext as? LinePreviewApp
        if (app != null) {
            serviceScope.launch {
                val prefs = app.preferencesRepository.preferencesFlow.first()
                if (prefs.replaceOriginalNotification && !prefs.keepOriginalNotification) {
                    AppSource.entries.forEach { cancelOriginalNotificationsForSource(it) }
                }
            }
        }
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
        val key = sbn?.key
        if (key != null) {
            val app = applicationContext as? LinePreviewApp
            val signature = activeNotificationSignatures.remove(key)
            val wasSelfCancelled = selfCancelledNotificationKeys.remove(key)

            // 情況一：本 App 自己的預覽通知被移除（使用者在通知欄滑掉我們的預覽）。
            // 此時 activeNotificationSignatures 查不到（那裡只追蹤來源 App 通知），
            // 必須改用「通知 id → 對話鍵」的對應表反查，才能一併移除氣泡。
            if (sbn.packageName == packageName && app != null) {
                val previewManager = app.previewNotificationManager
                val previewConversationKey =
                    previewManager.conversationKeyForPreviewId(sbn.id)
                val selfCancelledPreview =
                    previewManager.consumeSelfCancelledPreview(sbn.id)
                if (!selfCancelledPreview && previewConversationKey != null) {
                    serviceScope.launch {
                        val dismissBubble = runCatching {
                            app.preferencesRepository.preferencesFlow.first()
                                .bubble.dismissBubbleWhenNotificationRemoved
                        }.getOrDefault(true)
                        if (dismissBubble) {
                            runCatching {
                                app.floatingBubbleOverlayController
                                    .dismissBubble(previewConversationKey)
                            }
                        }
                    }
                }
            }

            // 情況二：來源 App（LINE／LINE WORKS）的通知被移除
            //（使用者點擊進入 LINE／LINE WORKS，或手動滑掉）時，
            // 一併移除本 App 對應對話的預覽通知，避免通知列留下已讀取過的殘影。
            // 排除「本 App 主動取消」的情況（替換原始通知模式），否則會誤刪剛建立的預覽。
            if (PreviewNotificationCleanupPolicy.shouldClearPreview(
                    removedPackageName = sbn.packageName,
                    signatureConversationKey = signature?.conversationKey,
                    wasSelfCancelled = wasSelfCancelled,
                )
            ) {
                val conversationKey = signature!!.conversationKey
                runCatching {
                    app?.previewNotificationManager?.cancelConversationPreview(conversationKey)
                }
                // 依使用者設定，決定是否一併移除懸浮氣泡。
                // 通知被滑掉代表使用者已不想再看這則訊息，氣泡通常也該消失。
                if (app != null) {
                    serviceScope.launch {
                        val dismissBubble = runCatching {
                            app.preferencesRepository.preferencesFlow.first()
                                .bubble.dismissBubbleWhenNotificationRemoved
                        }.getOrDefault(true)
                        if (dismissBubble) {
                            runCatching {
                                app.floatingBubbleOverlayController.dismissBubble(conversationKey)
                            }
                        }
                    }
                }
            }
        }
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

            // 擷取通知內嵌的「直接回覆」動作，讓預覽畫面可送出回覆而不必切回來源 App。
            val replyAction = NotificationContentExtractor.extractReplyAction(
                context = applicationContext,
                notification = sbn.notification,
                sourcePackage = sbn.packageName,
            )
            app.replyActionStore.put(conversationKey, replyAction)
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

                // 注意：這裡「不要」因為本次通知沒帶某成員的頭像就刪除既有資料。
                // LINE 的群組通知並非每次都附帶成員頭像，若逐次清除，
                // 先前成功抓到的頭像會被下一則通知洗掉，造成「之前抓得到、後來變成首字」。
                // 舊版本曾把群組圖誤存為成員頭像，該批資料已由先前的清除邏輯處理完畢。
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
                // 重複通知（內容未變）：替換模式下仍須確保原版通知已被移除。
                if (prefs.replaceOriginalNotification && !prefs.keepOriginalNotification) {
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
                val inserted = app.messageRepository.recordIncomingBatch(
                    conversationKey = conversationKey,
                    payloads = extracted.payloads,
                )

                // 套用此對話的保留規則（對話專屬優先；時間優先，不限時間才看則數）
                app.messageRepository.applyRetentionRulesToConversation(
                    conversationKey = conversationKey,
                    personalHours = prefs.effectivePersonalRetentionHours,
                    groupHours = prefs.effectiveGroupRetentionHours,
                    worksHours = prefs.effectiveWorksRetentionHours,
                    personalMax = prefs.effectivePersonalMaxMessages,
                    groupMax = prefs.effectiveGroupMaxMessages,
                    worksMax = prefs.effectiveWorksMaxMessages,
                )

                val chatEnhancedEnabled = app.messageRepository.isEnhancedNotificationEnabled(conversationKey)
                // 「替換原始通知」模式下，即使此對話關閉了增強通知，
                // 仍須移除來源 App 的原版通知，否則使用者會同時看到兩份通知。
                val shouldReplaceOriginal =
                    prefs.replaceOriginalNotification && !prefs.keepOriginalNotification

                if (!chatEnhancedEnabled) {
                    if (shouldReplaceOriginal) {
                        cancelOriginalAndOrphanSummary(sbn)
                    }
                    return@launch
                }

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
                            openInApp = prefs.openPreviewNotificationInApp,
                        )
                    }

                    // 替換模式下必須移除原版通知；預覽通知是否成功張貼都應取消，
                    // 避免預覽失敗時反而同時留下兩份通知。
                    if (shouldReplaceOriginal) {
                        cancelOriginalAndOrphanSummary(sbn)
                    }

                    if (prefs.bubble.bubbleEnabled) {
                        app.floatingBubbleOverlayController.showBubbleForConversationNow(
                            conversationKey = conversationKey,
                            preloadedPrefs = prefs.bubble,
                        )
                    }
                } else if (shouldReplaceOriginal) {
                    // 沒有新訊息時（例如重複通知），仍需確保原版通知已被移除。
                    cancelOriginalAndOrphanSummary(sbn)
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
            cancelSourceNotification(sbn.key)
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
                        .forEach { cancelSourceNotification(it.key) }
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
                cancelSourceNotification(summarySbn.key)
            }
        } catch (_: SecurityException) {
        }
    }

    /**
     * 取消指定來源 App（LINE / LINE WORKS）目前留在通知列的所有原版通知。
     *
     * 使用者在設定頁切換「保留／替換 LINE 原始通知」後，原本已經顯示在通知列的
     * 原版通知不會自動消失；必須主動清除，才能讓「替換」模式立即生效。
     */
    private fun cancelOriginalNotificationsForSource(source: AppSource) {
        try {
            val active = activeNotifications ?: return
            val targetPackages = source.supportedPackageNames
            active.filter { sbn ->
                sbn.packageName in targetPackages &&
                    (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
            }.forEach { sbn ->
                runCatching { cancelSourceNotification(sbn.key) }
            }
            // 群組摘要通知沒有子項目時也要一併移除，避免通知列留下空的群組卡片。
            active.filter { sbn ->
                sbn.packageName in targetPackages &&
                    (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
            }.forEach { summary ->
                val hasChildren = active.any { child ->
                    child.packageName == summary.packageName &&
                        child.groupKey == summary.groupKey &&
                        child.key != summary.key &&
                        (child.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0
                }
                if (!hasChildren) {
                    runCatching { cancelSourceNotification(summary.key) }
                }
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

        /** 供靜態方法取得 Application context（用於 requestRebind）。 */
        @Volatile
        private var appContextRef: WeakReference<Context>? = null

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

        /**
         * 要求系統重新綁定通知監聽服務。
         *
         * 當使用者切換「保留／替換原始通知」時，若服務尚未連線，
         * 系統並不會主動啟動它，必須明確要求重新綁定，
         * 才能在 onListenerConnected 時套用「替換」政策並移除殘留的原版通知。
         */
        private fun requestRebindIfPossible() {
            val context = appContextRef?.get() ?: return
            if (!isNotificationAccessGranted(context)) return
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            runCatching {
                requestRebind(ComponentName(context, MessageNotificationListenerService::class.java))
            }
        }

        /**
         * 立即移除指定來源 App 目前殘留在通知列的原版通知。
         *
         * 當使用者把「保留 LINE 原始通知」關閉並改用「替換 LINE 原始通知」時，
         * 已經顯示在通知列的原版通知不會自己消失，必須主動取消，
         * 否則使用者仍會同時看到原版與本 App 的預覽通知。
         *
         * 取消其他 App 的通知屬於 NotificationListenerService 的專有權限，
         * 因此服務必須處於已連線狀態；若尚未連線，會先要求系統重新綁定。
         */
        fun cancelOriginalNotifications(source: AppSource) {
            val service = activeServiceRef?.get()
            if (service == null) {
                // 服務尚未連線（例如 App 剛啟動、還沒收到任何通知），
                // 先要求系統重新綁定，之後 onListenerConnected 會套用目前的政策。
                requestRebindIfPossible()
                return
            }
            service.cancelOriginalNotificationsForSource(source)
        }

        /**
         * 依目前的「保留／替換」設定，決定是否需要清除來源 App 的原版通知。
         */
        fun applyOriginalNotificationPolicy(
            keepOriginal: Boolean,
            replaceOriginal: Boolean,
        ) {
            if (keepOriginal || !replaceOriginal) return
            AppSource.entries.forEach { cancelOriginalNotifications(it) }
        }
    }
}
