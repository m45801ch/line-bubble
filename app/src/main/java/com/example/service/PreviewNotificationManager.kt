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

    fun ensureChannels(
        lineAlertSoundUri: Uri? = null,
        worksAlertSoundUri: Uri? = null,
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

        // Clean up stale custom alert channels so system notification settings stay tidy
        manager.notificationChannels
            .map { it.id }
            .filter { id ->
                (id.startsWith(PREFIX_LINE_ALERT_CUSTOM) && id != lineDynamicId) ||
                    (id.startsWith(PREFIX_WORKS_ALERT_CUSTOM) && id != worksDynamicId)
            }
            .forEach { oldId ->
                manager.deleteNotificationChannel(oldId)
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
        if (!quietPreview) {
            when (source) {
                AppSource.LINE -> ensureChannels(lineAlertSoundUri = alertSoundUri)
                AppSource.LINE_WORKS -> ensureChannels(worksAlertSoundUri = alertSoundUri)
            }
        } else {
            ensureChannels()
        }
        val channelId = resolveChannelId(source, quietPreview, alertSoundUri)
        val badgeDot = if (source == AppSource.LINE) "🟢" else "🔵"
        val accentColor = if (source == AppSource.LINE) COLOR_LINE_GREEN else COLOR_WORKS_BLUE
        val isGroup = recentMessages.any { it.isGroupChat || !it.subSender.isNullOrBlank() }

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

        // 發送者名稱依類型著色，與懸浮氣泡外框一致：
        // 個人 → LINE 綠 / 群組 → 亮紫 / LINE WORKS → 淺藍
        val senderNameColor = com.example.ui.components.BubbleAccentColor
            .argbForNotification(isGroup = isGroup, source = source)

        // 對話標題（通知列主要顯示的名稱位置）著色
        val conversationTitle = android.text.SpannableString(
            buildString {
                append("$badgeDot ${latest.senderName}")
                if (isGroup) append(" · 群組")
                if (recentMessages.size > 1) append(" (${recentMessages.size}則)")
            },
        )
        conversationTitle.setSpan(
            android.text.style.ForegroundColorSpan(senderNameColor),
            badgeDot.length + 1,
            badgeDot.length + 1 + latest.senderName.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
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

        val tapIntent = resolveTapIntent(conversationKey)

        val collapsedText = buildString {
            if (recentMessages.size > 1) {
                append("[共 ${recentMessages.size} 則] ")
            }
            latest.subSender?.let { append("$it：") }
            append(latest.messageText)
        }

        // 標題：圓點 + 發送者名稱（名稱著色）
        val titleText = android.text.SpannableString("$badgeDot ${latest.senderName}")
        titleText.setSpan(
            android.text.style.ForegroundColorSpan(senderNameColor),
            badgeDot.length + 1,
            titleText.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )

        // 內容：群組時把發送者名稱也著色，便於辨識誰說的
        val collapsedSpanned = android.text.SpannableString(collapsedText)
        latest.subSender?.let { sub ->
            val prefix = "[共 ${recentMessages.size} 則] "
            val start = if (recentMessages.size > 1) prefix.length else 0
            val end = start + sub.length + 1
            if (end <= collapsedSpanned.length) {
                collapsedSpanned.setSpan(
                    android.text.style.ForegroundColorSpan(senderNameColor),
                    start,
                    end,
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_preview)
            .setColor(accentColor)
            .setContentTitle(titleText)
            .setContentText(collapsedSpanned)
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
                    true
                }.getOrDefault(false)
            } else {
                false
            }
        }
    }

    fun cancelConversationPreview(conversationKey: String) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(conversationKey))
    }

    fun cancelAllPreviews() {
        NotificationManagerCompat.from(context).cancelAll()
    }

    private fun resolveTapIntent(conversationKey: String): PendingIntent {
        val captured = pendingIntentStore.get(conversationKey)
        if (captured != null) {
            return captured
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
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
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
