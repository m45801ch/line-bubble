package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppSource
import com.example.data.AvatarStore
import com.example.data.ChatControlEntity
import com.example.data.ChatSoundMode
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.ReplaceSoundMode
import com.example.data.UserPreferences
import java.util.Locale

class PreviewNotificationManager(
    private val context: Context,
    private val messageRepository: MessageRepository,
    private val pendingIntentStore: PendingIntentStore,
    private val avatarStore: AvatarStore,
) {

    /**
     * 目前顯示中的預覽通知：通知 id → 對話鍵。
     *
     * 通知被移除時（使用者滑掉），系統只會給我們通知 id，無法反推對話鍵，
     * 因此必須先記錄這層對應，才能一併移除對應的懸浮氣泡。
     */
    private val activePreviewConversations =
        java.util.concurrent.ConcurrentHashMap<Int, String>()

    /** 由本 App 主動取消的通知 id（不視為使用者滑掉）。 */
    private val selfCancelledPreviewIds =
        java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    data class PreviewAlertConfig(
        val quiet: Boolean,
        val soundUri: Uri?,
    )

    fun ensureChannels(
        lineAlertSoundUri: Uri? = null,
        worksAlertSoundUri: Uri? = null,
        preservedSoundUris: Set<Uri> = emptySet(),
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val lineDynamicId = resolveAlertChannelId(AppSource.LINE, lineAlertSoundUri)
        val worksDynamicId = resolveAlertChannelId(AppSource.LINE_WORKS, worksAlertSoundUri)
        // 保留全域自訂提示音與各對話個別自訂提示音仍在使用的動態管道，
        // 避免設定某個對話的提示音時，把其他對話正在使用的管道刪掉。
        val preservedLineIds = preservedSoundUris
            .map { resolveAlertChannelId(AppSource.LINE, it) }
            .toSet() + lineDynamicId
        val preservedWorksIds = preservedSoundUris
            .map { resolveAlertChannelId(AppSource.LINE_WORKS, it) }
            .toSet() + worksDynamicId

        // Clean up stale custom alert channels so system notification settings stay tidy.
        runCatching {
            manager.notificationChannels
                .map { it.id }
                .filter { id ->
                    (id.startsWith(PREFIX_LINE_ALERT_CUSTOM) && id !in preservedLineIds) ||
                        (id.startsWith(PREFIX_WORKS_ALERT_CUSTOM) && id !in preservedWorksIds)
                }
                .forEach { oldId ->
                    manager.deleteNotificationChannel(oldId)
                }
        }

        val channels = buildList {
            add(
                NotificationChannel(
                    CHANNEL_LINE_QUIET,
                    context.getString(R.string.channel_line_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.channel_line_desc)
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(true)
                },
            )
            add(
                NotificationChannel(
                    CHANNEL_LINE_ALERT,
                    "${context.getString(R.string.channel_line_name)}（提示音）",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.channel_line_desc)
                    setSound(defaultSoundUri, audioAttributes)
                    enableVibration(true)
                    setShowBadge(true)
                },
            )
            if (lineDynamicId != CHANNEL_LINE_ALERT && lineAlertSoundUri != null) {
                add(
                    NotificationChannel(
                        lineDynamicId,
                        "${context.getString(R.string.channel_line_name)}（自訂提示音）",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = context.getString(R.string.channel_line_desc)
                        setSound(lineAlertSoundUri, audioAttributes)
                        enableVibration(true)
                        setShowBadge(true)
                    },
                )
            }
            add(
                NotificationChannel(
                    CHANNEL_WORKS_QUIET,
                    context.getString(R.string.channel_works_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.channel_works_desc)
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(true)
                },
            )
            add(
                NotificationChannel(
                    CHANNEL_WORKS_ALERT,
                    "${context.getString(R.string.channel_works_name)}（提示音）",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = context.getString(R.string.channel_works_desc)
                    setSound(defaultSoundUri, audioAttributes)
                    enableVibration(true)
                    setShowBadge(true)
                },
            )
            if (worksDynamicId != CHANNEL_WORKS_ALERT && worksAlertSoundUri != null) {
                add(
                    NotificationChannel(
                        worksDynamicId,
                        "${context.getString(R.string.channel_works_name)}（自訂提示音）",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = context.getString(R.string.channel_works_desc)
                        setSound(worksAlertSoundUri, audioAttributes)
                        enableVibration(true)
                        setShowBadge(true)
                    },
                )
            }
        }
        manager.createNotificationChannels(channels)
    }

    /**
     * 解析某個對話實際要使用的提示音設定。
     *
     * 個別聊天提示音只在「替換原始通知」開啟且「保留 LINE 原始通知」關閉時生效；
     * 全域關閉替換提示音（baseQuiet = true）時仍維持靜音。
     */
    fun resolvePreviewAlert(
        source: AppSource,
        prefs: UserPreferences,
        baseQuiet: Boolean,
        chatControl: ChatControlEntity? = null,
    ): PreviewAlertConfig {
        val replaceOnly = prefs.replaceOriginalNotification && !prefs.keepOriginalNotification
        if (replaceOnly && chatControl != null) {
            when (chatControl.soundMode) {
                ChatSoundMode.SILENT -> return PreviewAlertConfig(quiet = true, soundUri = null)
                ChatSoundMode.CUSTOM -> {
                    val customUri = chatControl.customSoundUri
                        ?.takeIf { it.isNotBlank() }
                        ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    if (customUri != null) {
                        return if (baseQuiet) {
                            PreviewAlertConfig(quiet = true, soundUri = null)
                        } else {
                            PreviewAlertConfig(quiet = false, soundUri = customUri)
                        }
                    }
                }
                ChatSoundMode.FOLLOW_GLOBAL -> Unit
            }
        }
        return if (baseQuiet) {
            PreviewAlertConfig(quiet = true, soundUri = null)
        } else {
            PreviewAlertConfig(quiet = false, soundUri = resolveAlertSoundUri(source, prefs))
        }
    }

    /**
     * 重新建立通知管道，並保留所有對話個別自訂提示音正在使用的管道。
     */
    suspend fun refreshChannelsForPreferences(prefs: UserPreferences) {
        val preservedSoundUris = runCatching { collectCustomSoundUris() }.getOrDefault(emptySet())
        runCatching {
            ensureChannels(
                lineAlertSoundUri = resolveAlertSoundUri(AppSource.LINE, prefs),
                worksAlertSoundUri = resolveAlertSoundUri(AppSource.LINE_WORKS, prefs),
                preservedSoundUris = preservedSoundUris,
            )
        }
    }

    /** 收集所有對話個別設定的自訂提示音 URI（失敗時回傳空集合，不影響通知流程）。 */
    suspend fun collectCustomSoundUris(): Set<Uri> =
        runCatching {
            messageRepository.getAllChatControls()
                .mapNotNull { control ->
                    control.customSoundUri
                        ?.takeIf { it.isNotBlank() }
                        ?.let { runCatching { Uri.parse(it) }.getOrNull() }
                }
                .toSet()
        }.getOrDefault(emptySet())

    fun resolveAlertSoundUri(source: AppSource, prefs: UserPreferences): Uri? {
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val systemUri = prefs.customSystemSoundUri?.takeIf { it.isNotBlank() }?.let {
            runCatching { Uri.parse(it) }.getOrNull()
        }
        return when (prefs.replaceSoundMode) {
            ReplaceSoundMode.FOLLOW_ORIGINAL_APP -> {
                val captured = when (source) {
                    AppSource.LINE -> prefs.capturedLineSoundUri
                    AppSource.LINE_WORKS -> prefs.capturedWorksSoundUri
                }?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                captured ?: systemUri ?: defaultUri
            }
            ReplaceSoundMode.SYSTEM_SOUND -> systemUri ?: defaultUri
        }
    }

    suspend fun postOrUpdatePreview(
        conversationKey: String,
        quietPreview: Boolean,
        alertSoundUri: Uri? = null,
        openInApp: Boolean,
    ): Boolean {
        if (!hasPostNotificationPermission()) return false

        val recentMessages = messageRepository.getRecentUnreadMessagesForNotification(
            conversationKey = conversationKey,
            limit = MAX_SHADE_LINES,
        )
        if (recentMessages.isEmpty()) {
            cancelConversationPreview(conversationKey)
            return false
        }

        val latest = recentMessages.last()
        val source = latest.source
        // 保留各對話個別自訂提示音使用的動態管道；任何錯誤都不可影響通知張貼。
        val preservedSoundUris = collectCustomSoundUris()
        if (!quietPreview) {
            when (source) {
                AppSource.LINE -> runCatching {
                    ensureChannels(lineAlertSoundUri = alertSoundUri, preservedSoundUris = preservedSoundUris)
                }
                AppSource.LINE_WORKS -> runCatching {
                    ensureChannels(worksAlertSoundUri = alertSoundUri, preservedSoundUris = preservedSoundUris)
                }
            }
        } else {
            runCatching { ensureChannels(preservedSoundUris = preservedSoundUris) }
        }
        val requestedChannelId = resolveChannelId(source, quietPreview, alertSoundUri)
        val channelId = if (isChannelBlocked(requestedChannelId)) {
            val fallbackChannel = resolveChannelId(source, quietPreview, null)
            if (fallbackChannel != requestedChannelId && !isChannelBlocked(fallbackChannel)) {
                fallbackChannel
            } else {
                // 通知管道被系統關閉時，通知不會顯示；回傳 false 讓呼叫端保留 LINE 原始通知。
                return false
            }
        } else {
            requestedChannelId
        }
        val isGroup = recentMessages.any { it.isGroupChat || !it.subSender.isNullOrBlank() }
        // 通知列文字顏色由 Android SystemUI 統一控制，App 無法用 Spannable 改色。
        // 改用彩色圓點 emoji 直接嵌在名稱前，SystemUI 會照常顯示 emoji 顏色，
        // 與懸浮氣泡外框的規則一致：個人綠 / 群組亮紫 / LINE WORKS 淺藍。
        val badgeDot = PreviewNotificationManager.badgeDot(
            isGroup = isGroup,
            source = source,
        )
        val accentColor = when {
            isGroup -> 0xFF9B72CF.toInt()
            source == AppSource.LINE_WORKS -> COLOR_WORKS_BLUE
            else -> COLOR_LINE_GREEN
        }

        val avatar = avatarStore.get(conversationKey)
        val mePerson = Person.Builder().setName("我").build()
        val personCache = mutableMapOf<String, Person>()

        val messagingStyle = NotificationCompat.MessagingStyle(mePerson)
            .setGroupConversation(isGroup)
            .setConversationTitle(
                buildString {
                    append("$badgeDot ${latest.senderName}")
                    if (isGroup) append(" · 群組")
                    if (recentMessages.size > 1) append(" (${recentMessages.size}則)")
                },
            )

        val conversationTitle = buildString {
            append("$badgeDot ${latest.senderName}")
            if (isGroup) append(" · 群組")
            if (recentMessages.size > 1) append(" (${recentMessages.size}則)")
        }
        messagingStyle.setConversationTitle(conversationTitle)

        recentMessages.forEach { msg ->
            val personName = msg.subSender?.takeIf { it.isNotBlank() } ?: msg.senderName
            val senderPerson = personCache.getOrPut(personName) {
                val personAvatar = if (isGroup) {
                    avatarStore.get(AvatarStore.buildMemberAvatarKey(conversationKey, personName))
                        ?: avatarStore.get(MessageRepository.buildConversationKey(source, personName))
                } else {
                    avatar
                }
                Person.Builder()
                    .setName(personName)
                    .setKey("${conversationKey}:$personName")
                    .apply {
                        if (personAvatar != null && !personAvatar.isRecycled) {
                            setIcon(IconCompat.createWithBitmap(personAvatar))
                        }
                    }
                    .build()
            }
            messagingStyle.addMessage(msg.messageText, msg.timestamp, senderPerson)
        }

        val tapIntent = resolveTapIntent(
            conversationKey = conversationKey,
            openInApp = openInApp,
        )

        val collapsedText = buildString {
            if (recentMessages.size > 1) {
                append("[共 ${recentMessages.size} 則] ")
            }
            latest.subSender?.let { append("$it：") }
            append(latest.messageText)
        }

        // 標題與內容直接使用純文字 + 彩色圓點 emoji（SystemUI 不支援 Spannable 改色）
        val titleText = "$badgeDot ${latest.senderName}"

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setColor(accentColor)
            .setContentTitle(titleText)
            .setContentText(collapsedText)
            .setSubText(if (isGroup) "${source.displayName} 群組" else source.displayName)
            .setStyle(messagingStyle)
            .setWhen(latest.timestamp)
            .setShowWhen(true)
            .setOnlyAlertOnce(quietPreview)
            .setAutoCancel(true)
            .setContentIntent(tapIntent)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setGroup(GROUP_KEY_PREVIEWS)
            .setSortKey(String.format(Locale.US, "%016d", Long.MAX_VALUE - latest.timestamp))

        if (!quietPreview) {
            if (alertSoundUri != null) {
                builder.setSound(alertSoundUri)
                builder.setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            } else {
                builder.setDefaults(NotificationCompat.DEFAULT_ALL)
            }
        }

        if (avatar != null && !avatar.isRecycled) {
            builder.setLargeIcon(avatar)
        }

        val notificationId = notificationIdFor(conversationKey)
        return try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            rememberActivePreview(notificationId, conversationKey)
            true
        } catch (_: SecurityException) {
            // Fallback to default alert channel if a captured/custom URI cannot be accessed
            val fallbackChannel = resolveChannelId(source, quietPreview, null)
            if (fallbackChannel != channelId) {
                runCatching {
                    val fallbackBuilder = builder
                        .setChannelId(fallbackChannel)
                        .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                    NotificationManagerCompat.from(context).notify(notificationId, fallbackBuilder.build())
                    rememberActivePreview(notificationId, conversationKey)
                    true
                }.getOrDefault(false)
            } else {
                false
            }
        }
    }

    fun cancelConversationPreview(conversationKey: String) {
        val id = notificationIdFor(conversationKey)
        // 標記為「本 App 主動取消」，避免通知移除回呼把它誤判成使用者滑掉，
        // 進而重複觸發氣泡移除（或誤刪剛建立的氣泡）。
        markSelfCancelled(id)
        NotificationManagerCompat.from(context).cancel(id)
    }

    fun cancelAllPreviews() {
        activePreviewConversations.keys.forEach { markSelfCancelled(it) }
        NotificationManagerCompat.from(context).cancelAll()
        activePreviewConversations.clear()
    }

    /** 記錄「通知 id → 對話鍵」，供通知被移除時反查。 */
    private fun rememberActivePreview(notificationId: Int, conversationKey: String) {
        activePreviewConversations[notificationId] = conversationKey
        selfCancelledPreviewIds.remove(notificationId)
    }

    private fun markSelfCancelled(notificationId: Int) {
        selfCancelledPreviewIds.add(notificationId)
        activePreviewConversations.remove(notificationId)
    }

    /**
     * 反查某個通知 id 對應的對話鍵（僅限本 App 的預覽通知）。
     */
    fun conversationKeyForPreviewId(notificationId: Int): String? =
        activePreviewConversations[notificationId]

    /** 取出並清除「通知 id → 對話鍵」對應（通知被使用者滑掉時使用）。 */
    fun consumePreviewConversationKey(notificationId: Int): String? =
        activePreviewConversations.remove(notificationId)

    /** 指定對話目前是否有顯示中的預覽通知。 */
    fun hasActivePreview(conversationKey: String): Boolean =
        activePreviewConversations.containsValue(conversationKey)

    /**
     * 取出並清除「本 App 主動取消」標記。
     *
     * @return true 表示這個通知是本 App 自己取消的，不應視為使用者滑掉。
     */
    fun consumeSelfCancelledPreview(notificationId: Int): Boolean =
        selfCancelledPreviewIds.remove(notificationId)

    private fun resolveTapIntent(
        conversationKey: String,
        openInApp: Boolean,
    ): PendingIntent {
        if (!openInApp) {
            val captured = pendingIntentStore.get(conversationKey)
            if (captured != null) {
                return captured
            }
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_CONVERSATION_KEY, conversationKey)
        }
        return PendingIntent.getActivity(
            context,
            notificationIdFor(conversationKey),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun resolveAlertChannelId(source: AppSource, soundUri: Uri?): String {
        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (soundUri == null || soundUri == defaultUri) {
            return when (source) {
                AppSource.LINE -> CHANNEL_LINE_ALERT
                AppSource.LINE_WORKS -> CHANNEL_WORKS_ALERT
            }
        }
        val hash = (soundUri.toString().hashCode().toLong() and 0xFFFFFFFFL).toString(16)
        return when (source) {
            AppSource.LINE -> "$PREFIX_LINE_ALERT_CUSTOM$hash"
            AppSource.LINE_WORKS -> "$PREFIX_WORKS_ALERT_CUSTOM$hash"
        }
    }

    private fun resolveChannelId(source: AppSource, quiet: Boolean, alertSoundUri: Uri?): String = when {
        quiet && source == AppSource.LINE -> CHANNEL_LINE_QUIET
        quiet && source == AppSource.LINE_WORKS -> CHANNEL_WORKS_QUIET
        else -> resolveAlertChannelId(source, alertSoundUri)
    }

    fun hasPostNotificationPermission(): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun isChannelBlocked(channelId: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        val channel = manager.getNotificationChannel(channelId) ?: return false
        return channel.importance == NotificationManager.IMPORTANCE_NONE
    }

    private fun notificationIdFor(conversationKey: String): Int {
        return 10_000 + (conversationKey.hashCode() and 0x0FFFFFFF)
    }

    companion object {
        const val MAX_SHADE_LINES = 8
        const val GROUP_KEY_PREVIEWS = "com.example.linepreview.PREVIEWS"

        const val CHANNEL_LINE_QUIET = "line_preview_line_visible_quiet_v2"
        const val CHANNEL_LINE_ALERT = "line_preview_line_alert"
        const val CHANNEL_WORKS_QUIET = "line_preview_works_visible_quiet_v2"
        const val CHANNEL_WORKS_ALERT = "line_preview_works_alert"
        const val PREFIX_LINE_ALERT_CUSTOM = "line_preview_line_alert_custom_"
        const val PREFIX_WORKS_ALERT_CUSTOM = "line_preview_works_alert_custom_"

        const val COLOR_LINE_GREEN = 0xFF06C755.toInt()
        const val COLOR_WORKS_BLUE = 0xFF1677FF.toInt()

        /**
         * 通知列的來源圓點。
         *
         * Android SystemUI 統一控制通知文字顏色（深色模式為白色），
         * App 無法用 Spannable 改色；改用彩色 emoji 圓點嵌在名稱前，
         * 與懸浮氣泡外框的規則一致。
         */
        fun badgeDot(isGroup: Boolean, source: AppSource): String = when {
            isGroup -> "🟣"
            source == AppSource.LINE_WORKS -> "🔵"
            else -> "🟢"
        }

        fun resolveSoundTitle(context: Context, uriString: String?): String? {
            if (uriString.isNullOrBlank()) return null
            return runCatching {
                val uri = Uri.parse(uriString)
                val ringtone = RingtoneManager.getRingtone(context, uri)
                ringtone?.getTitle(context)?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
    }
}
