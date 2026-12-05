package com.example.service

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.example.data.AppSource
import com.example.data.IncomingMessagePayload

data class ExtractedNotificationResult(
    val source: AppSource,
    val senderName: String,
    val isGroupChat: Boolean,
    val payloads: List<IncomingMessagePayload>,
)

object NotificationContentExtractor {

    private val ignoredSystemPhrases = listOf(
        "正在檢查新訊息",
        "Checking for new messages",
        "正在執行",
        "is running",
        "通話中",
        "Ongoing call",
        "語音通話",
        "視訊通話",
        "正在同步",
        "Syncing",
    )

    fun extract(sbn: StatusBarNotification): ExtractedNotificationResult? {
        val source = AppSource.fromPackageName(sbn.packageName) ?: return null
        val notification = sbn.notification ?: return null

        if (sbn.isOngoing) return null
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null

        return extractFromNotification(
            notification = notification,
            packageName = sbn.packageName,
            source = source,
            postTime = if (sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis(),
        )
    }

    fun extractFromNotification(
        notification: Notification,
        packageName: String,
        source: AppSource,
        postTime: Long,
    ): ExtractedNotificationResult? {
        val extras = notification.extras ?: return null

        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim()
        val normalTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
        val rawTitle = (conversationTitle?.takeIf { it.isNotEmpty() } ?: normalTitle).orEmpty()
        if (rawTitle.isEmpty()) return null

        val titleDerivedSubSender = if (!conversationTitle.isNullOrEmpty() && !normalTitle.isNullOrEmpty() && conversationTitle != normalTitle) {
            normalTitle
        } else {
            null
        }

        // 1. Try MessagingStyle first (preserves each message & group sub-sender)
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val resolvedTitle = messagingStyle.conversationTitle?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() } ?: rawTitle

            val isGroup = messagingStyle.isGroupConversation ||
                titleDerivedSubSender != null ||
                messagingStyle.messages.any {
                    val personName = it.person?.name?.toString()?.trim()
                    !personName.isNullOrEmpty() && personName != resolvedTitle
                }

            val payloads = messagingStyle.messages.mapNotNull { msg ->
                val text = msg.text?.toString()?.trim().orEmpty()
                if (text.isEmpty() || isIgnoredText(text)) return@mapNotNull null
                val rawPersonName = msg.person?.name?.toString()?.trim()
                val sub = rawPersonName
                    ?.takeIf { it.isNotEmpty() && it != resolvedTitle }
                    ?: titleDerivedSubSender
                IncomingMessagePayload(
                    source = source,
                    senderName = resolvedTitle,
                    subSender = sub,
                    messageText = text,
                    packageName = packageName,
                    timestamp = if (msg.timestamp > 0L) msg.timestamp else postTime,
                    isGroupChat = isGroup || sub != null,
                    fromMultiLineStyle = true,
                )
            }
            if (payloads.isNotEmpty()) {
                return ExtractedNotificationResult(
                    source = source,
                    senderName = resolvedTitle,
                    isGroupChat = isGroup || payloads.any { it.isGroupChat },
                    payloads = payloads,
                )
            }
        }

        // 2. Try InboxStyle / EXTRA_TEXT_LINES
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (!textLines.isNullOrEmpty()) {
            val baseTime = postTime - textLines.size
            val payloads = textLines.mapIndexedNotNull { idx, line ->
                val clean = line?.toString()?.trim().orEmpty()
                if (clean.isEmpty() || isIgnoredText(clean)) return@mapIndexedNotNull null
                val (parsedSub, body) = splitSubSenderIfPresent(clean, rawTitle)
                val sub = parsedSub ?: titleDerivedSubSender
                IncomingMessagePayload(
                    source = source,
                    senderName = rawTitle,
                    subSender = sub,
                    messageText = body,
                    packageName = packageName,
                    timestamp = baseTime + idx,
                    isGroupChat = sub != null,
                    fromMultiLineStyle = true,
                )
            }
            if (payloads.isNotEmpty()) {
                val isGroup = titleDerivedSubSender != null || payloads.any { it.isGroupChat }
                return ExtractedNotificationResult(
                    source = source,
                    senderName = rawTitle,
                    isGroupChat = isGroup,
                    payloads = payloads,
                )
            }
        }

        // 3. Fallback to EXTRA_BIG_TEXT or EXTRA_TEXT
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val bodyText = bigText?.takeIf { it.isNotEmpty() } ?: normalText.orEmpty()
        if (bodyText.isEmpty() || isIgnoredText(bodyText)) return null

        val (parsedSub, cleanBody) = splitSubSenderIfPresent(bodyText, rawTitle)
        val sub = parsedSub ?: titleDerivedSubSender
        val groupHintFromSubText = !subText.isNullOrEmpty() &&
            subText != source.displayName &&
            !subText.contains("則") &&
            !subText.contains("message", ignoreCase = true)
        val isGroup = sub != null || groupHintFromSubText

        return ExtractedNotificationResult(
            source = source,
            senderName = rawTitle,
            isGroupChat = isGroup,
            payloads = listOf(
                IncomingMessagePayload(
                    source = source,
                    senderName = rawTitle,
                    subSender = sub,
                    messageText = cleanBody,
                    packageName = packageName,
                    timestamp = postTime,
                    isGroupChat = isGroup,
                    fromMultiLineStyle = false,
                ),
            ),
        )
    }

    private fun splitSubSenderIfPresent(text: String, title: String): Pair<String?, String> {
        val colonIndex = text.indexOf(": ").takeIf { it in 1..24 }
            ?: text.indexOf("：").takeIf { it in 1..24 }
        if (colonIndex != null) {
            val candidateSender = text.substring(0, colonIndex).trim()
            val remainder = text.substring(colonIndex + if (text[colonIndex] == ':') 2 else 1).trim()
            if (candidateSender.isNotEmpty() && candidateSender != title && remainder.isNotEmpty() && !candidateSender.contains("http")) {
                return candidateSender to remainder
            }
        }
        return null to text
    }

    private fun isIgnoredText(text: String): Boolean {
        val lower = text.lowercase()
        return ignoredSystemPhrases.any { phrase ->
            val p = phrase.lowercase()
            lower == p || (text.length < 24 && lower.contains(p))
        }
    }

    fun extractAvatarBitmap(
        context: Context,
        notification: Notification,
    ): Bitmap? {
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val personIcon = messagingStyle?.messages?.lastOrNull()?.person?.icon
        if (personIcon != null) {
            val drawable = personIcon.loadDrawable(context)
            val bmp = drawableToScaledBitmap(drawable)
            if (bmp != null) return bmp
        }

        val largeIcon = notification.getLargeIcon()
        if (largeIcon != null) {
            val drawable = largeIcon.loadDrawable(context)
            val bmp = drawableToScaledBitmap(drawable)
            if (bmp != null) return bmp
        }

        @Suppress("DEPRECATION")
        val legacyBitmap = notification.extras?.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
        if (legacyBitmap != null && !legacyBitmap.isRecycled) {
            return scaleBitmap(legacyBitmap, 144)
        }
        return null
    }

    private fun drawableToScaledBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        val targetSize = 144
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetSize
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetSize
        val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(raw)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return scaleBitmap(raw, targetSize)
    }

    private fun scaleBitmap(source: Bitmap, maxSize: Int): Bitmap {
        if (source.width <= maxSize && source.height <= maxSize) return source
        val ratio = minOf(maxSize.toFloat() / source.width, maxSize.toFloat() / source.height)
        val w = (source.width * ratio).toInt().coerceAtLeast(1)
        val h = (source.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    fun extractSoundUri(
        sbn: StatusBarNotification,
        rankingMap: NotificationListenerService.RankingMap?,
    ): Uri? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && rankingMap != null) {
            val ranking = NotificationListenerService.Ranking()
            if (rankingMap.getRanking(sbn.key, ranking)) {
                val channelSound = ranking.channel?.sound
                if (channelSound != null) {
                    return channelSound
                }
            }
        }
        @Suppress("DEPRECATION")
        return sbn.notification?.sound
    }
}
