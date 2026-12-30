package com.example.service

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.os.BundleCompat
import com.example.data.AppSource
import com.example.data.AttachmentKind
import com.example.data.IncomingAttachment
import com.example.data.IncomingMessagePayload
import com.example.data.MessageRepository

data class ExtractedNotificationResult(
    val source: AppSource,
    val senderName: String,
    val isGroupChat: Boolean,
    val payloads: List<IncomingMessagePayload>,
    val shortcutId: String? = null,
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

    private val notificationCountSuffixRegex = Regex(
        """\s*(?:[\(\（]\s*\d+\s*(?:則(?:新)?訊息|則未讀|條(?:新)?訊息|new\s+messages?|messages?|unread)\s*[\)\）]|\[\s*\d+\s*\])\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val genericSubTextCountRegex = Regex(
        """^\d+\s*(?:則(?:新)?訊息|則未讀|條(?:新)?訊息|new\s+messages?|messages?|unread)$""",
        RegexOption.IGNORE_CASE,
    )
    private val photoPlaceholderRegex = Regex(
        """^(照片|圖片|相片|影像|photo|image|picture|sent a photo|sent a picture|傳送了照片|傳送了一張照片|已傳送照片)$""",
        RegexOption.IGNORE_CASE,
    )
    private val stickerPlaceholderRegex = Regex(
        """^(貼圖|表情貼|sticker|sent a sticker|傳送了貼圖|已傳送貼圖)$""",
        RegexOption.IGNORE_CASE,
    )

    fun extract(
        sbn: StatusBarNotification,
        allowGroupSummary: Boolean = false,
    ): ExtractedNotificationResult? {
        val source = AppSource.fromPackageName(sbn.packageName) ?: return null
        val notification = sbn.notification ?: return null

        if (sbn.isOngoing) return null
        if (!allowGroupSummary && (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null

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

        val shortcutId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.shortcutId?.trim()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim()?.let(::stripNotificationCountSuffix)?.takeIf { it.isNotEmpty() }
        val normalTitle = extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()?.trim()?.let(::stripNotificationCountSuffix)?.takeIf { it.isNotEmpty() }
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)
            ?.toString()?.trim()?.let(::stripNotificationCountSuffix)?.takeIf { it.isNotEmpty() }
        val isExplicitGroupExtra = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val nonGenericSubText = subText?.takeIf { isNonGenericGroupLabel(it, source) }

        // 1. Try MessagingStyle first (preserves each message & group sub-sender)
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (messagingStyle != null && messagingStyle.messages.isNotEmpty()) {
            val styleConvTitle = messagingStyle.conversationTitle
                ?.toString()?.trim()?.let(::stripNotificationCountSuffix)?.takeIf { it.isNotEmpty() }
            val explicitStyleTitle = styleConvTitle ?: conversationTitle
            val styleGroupHint = messagingStyle.isGroupConversation || isExplicitGroupExtra

            val (resolvedTitle, titleDerivedSubSender, headerIsGroup) = resolveGroupHeader(
                source = source,
                conversationTitle = explicitStyleTitle,
                normalTitle = normalTitle,
                nonGenericSubText = nonGenericSubText,
                isGroupHint = styleGroupHint,
            )

            if (resolvedTitle.isNotEmpty()) {
                val isGroup = headerIsGroup ||
                    styleGroupHint ||
                    titleDerivedSubSender != null ||
                    messagingStyle.messages.any {
                        val personName = it.person?.name?.toString()?.trim()
                        !personName.isNullOrEmpty() && personName != resolvedTitle
                    }

                val payloads = messagingStyle.messages.mapNotNull { msg ->
                    val rawMsgText = msg.text?.toString()?.trim().orEmpty()
                    val attachment = extractMessageAttachment(msg.dataUri, msg.dataMimeType, rawMsgText)
                    if (rawMsgText.isEmpty() && attachment == null) return@mapNotNull null
                    if (rawMsgText.isNotEmpty() && isIgnoredText(rawMsgText)) return@mapNotNull null
                    val rawPersonName = msg.person?.name?.toString()?.trim()
                        ?.takeIf { it.isNotEmpty() && it != resolvedTitle }
                    var sub = rawPersonName ?: titleDerivedSubSender
                    var cleanText = rawMsgText
                    if (sub == null && isGroup) {
                        val (parsedSub, parsedBody) = splitSubSenderIfPresent(rawMsgText, resolvedTitle)
                        if (parsedSub != null) {
                            sub = parsedSub
                            cleanText = parsedBody
                        }
                    }
                    if (cleanText.isEmpty() && attachment != null) {
                        cleanText = if (attachment.kind == AttachmentKind.STICKER) "貼圖" else "照片"
                    }
                    IncomingMessagePayload(
                        source = source,
                        senderName = resolvedTitle,
                        subSender = sub,
                        messageText = cleanText,
                        packageName = packageName,
                        timestamp = if (msg.timestamp > 0L) msg.timestamp else postTime,
                        isGroupChat = isGroup || sub != null,
                        fromMultiLineStyle = true,
                        stableMessageTimestamp = msg.timestamp > 0L,
                        attachment = attachment,
                    )
                }
                if (payloads.isNotEmpty()) {
                    val completed = completeWithBigText(extras, payloads, resolvedTitle)
                    val withPicture = attachNotificationPicture(notification, completed)
                    return ExtractedNotificationResult(
                        source = source,
                        senderName = resolvedTitle,
                        isGroupChat = isGroup || withPicture.any { it.isGroupChat },
                        payloads = withPicture,
                        shortcutId = shortcutId,
                    )
                }
            }
        }

        val (resolvedSenderName, titleDerivedSubSender, headerIsGroup) = resolveGroupHeader(
            source = source,
            conversationTitle = conversationTitle,
            normalTitle = normalTitle,
            nonGenericSubText = nonGenericSubText,
            isGroupHint = isExplicitGroupExtra,
        )
        if (resolvedSenderName.isEmpty()) return null

        // 2. Try InboxStyle / EXTRA_TEXT_LINES
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
        if (!textLines.isNullOrEmpty()) {
            val baseTime = postTime - textLines.size
            val payloads = textLines.mapIndexedNotNull { idx, line ->
                val clean = line?.toString()?.trim().orEmpty()
                if (clean.isEmpty() || isIgnoredText(clean)) return@mapIndexedNotNull null
                val (parsedSub, body) = splitSubSenderIfPresent(clean, resolvedSenderName)
                val sub = parsedSub ?: titleDerivedSubSender
                IncomingMessagePayload(
                    source = source,
                    senderName = resolvedSenderName,
                    subSender = sub,
                    messageText = body,
                    packageName = packageName,
                    timestamp = baseTime + idx,
                    isGroupChat = headerIsGroup || sub != null,
                    fromMultiLineStyle = true,
                )
            }
            if (payloads.isNotEmpty()) {
                val isGroup = headerIsGroup || titleDerivedSubSender != null || payloads.any { it.isGroupChat }
                val completed = completeWithBigText(extras, payloads, resolvedSenderName)
                return ExtractedNotificationResult(
                    source = source,
                    senderName = resolvedSenderName,
                    isGroupChat = isGroup,
                    payloads = attachNotificationPicture(notification, completed),
                    shortcutId = shortcutId,
                )
            }
        }

        // 3. Fallback to EXTRA_BIG_TEXT or EXTRA_TEXT
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
        val bodyText = bigText?.takeIf { it.isNotEmpty() } ?: normalText.orEmpty()
        if (bodyText.isEmpty() || isIgnoredText(bodyText)) return null

        val (parsedSub, cleanBody) = splitSubSenderIfPresent(bodyText, resolvedSenderName)
        val sub = parsedSub ?: titleDerivedSubSender
        val isGroup = headerIsGroup || sub != null

        return ExtractedNotificationResult(
            source = source,
            senderName = resolvedSenderName,
            isGroupChat = isGroup,
            payloads = attachNotificationPicture(
                notification,
                listOf(
                    IncomingMessagePayload(
                        source = source,
                        senderName = resolvedSenderName,
                        subSender = sub,
                        messageText = cleanBody,
                        packageName = packageName,
                        timestamp = postTime,
                        isGroupChat = isGroup,
                        fromMultiLineStyle = false,
                    ),
                ),
            ),
            shortcutId = shortcutId,
        )
    }

    /**
     * LINE 可能只在 MessagingStyle／EXTRA_TEXT 放截斷預覽，
     * 全文只在 EXTRA_BIG_TEXT。若 BIG_TEXT 比最後一則 payload 長、
     * 且去除發送者前綴後以該 payload 開頭，用全文取代，避免長訊息被截斷。
     * BIG_TEXT 不存在、較短或內容不相符時原樣回傳，不誤併多則訊息。
     */
    private fun completeWithBigText(
        extras: Bundle,
        payloads: List<IncomingMessagePayload>,
        title: String,
    ): List<IncomingMessagePayload> {
        if (payloads.isEmpty()) return payloads
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?.toString()?.trim().orEmpty()
        if (bigText.isEmpty()) return payloads
        val last = payloads.last()
        // 先比對原始 BIG_TEXT，再比對去掉「發送者：」前綴的版本。
        // 訊息本身可能以「結算如下：」開頭，不可直接把冒號前文字當成發送者而刪掉。
        val candidates = listOf(bigText) + run {
            val (_, body) = splitSubSenderIfPresent(bigText, title)
            if (body != bigText) listOf(body) else emptyList()
        }
        val probe = last.messageText
            .trimEnd()
            .removeSuffix("…")
            .removeSuffix("...")
            .trimEnd()
        val normalizedProbe = normalizeForBigTextMatch(probe)
        if (probe.isEmpty() || normalizedProbe.length < 6) return payloads
        // LINE 預覽可能改寫標點或空白（例如全形「？」変成半形「?」、「5 招」變成「5招」），
        // 因此先用原字串比對，失敗再忽略空白與標點比對開頭，避免誤判為截斷預覽。
        val matched = candidates.firstOrNull { candidate ->
            candidate.length > last.messageText.length &&
                (candidate.startsWith(probe) ||
                    normalizeForBigTextMatch(candidate).startsWith(normalizedProbe))
        } ?: return payloads
        return payloads.dropLast(1) + last.copy(messageText = matched)
    }

    private fun normalizeForBigTextMatch(text: String): String {
        val builder = StringBuilder(text.length)
        for (ch in text) {
            if (ch.isLetterOrDigit()) builder.append(ch.lowercaseChar())
        }
        return builder.toString()
    }

    private fun extractMessageAttachment(
        dataUri: Uri?,
        dataMimeType: String?,
        text: String,
    ): IncomingAttachment? {
        if (dataUri == null) return null
        if (dataMimeType != null && !dataMimeType.startsWith("image/", ignoreCase = true)) return null
        if (dataUri.scheme !in setOf("content", "file", "android.resource")) return null
        val kind = attachmentKindForText(text) ?: AttachmentKind.PHOTO
        return IncomingAttachment(
            uri = dataUri,
            mimeType = dataMimeType ?: "image/*",
            kind = kind,
        )
    }

    private fun attachmentKindForText(text: String): AttachmentKind? {
        val trimmed = text.trim()
        return when {
            stickerPlaceholderRegex.matches(trimmed) -> AttachmentKind.STICKER
            photoPlaceholderRegex.matches(trimmed) -> AttachmentKind.PHOTO
            else -> null
        }
    }

    private fun attachNotificationPicture(
        notification: Notification,
        payloads: List<IncomingMessagePayload>,
    ): List<IncomingMessagePayload> {
        if (payloads.isEmpty()) return payloads
        val extras = notification.extras ?: return payloads
        val template = extras.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        if (!template.contains("BigPictureStyle", ignoreCase = true)) return payloads

        @Suppress("DEPRECATION")
        val picture = extras.getParcelable<Bitmap>(Notification.EXTRA_PICTURE)
        if (picture == null || picture.isRecycled) return payloads

        val placeholderIndex = payloads.indexOfLast { payload ->
            payload.attachment == null && attachmentKindForText(payload.messageText) != null
        }
        val targetIndex = if (placeholderIndex >= 0) {
            placeholderIndex
        } else {
            val onlyIndex = if (payloads.size == 1) 0 else -1
            if (onlyIndex >= 0 && payloads[onlyIndex].attachment == null) onlyIndex else -1
        }
        if (targetIndex < 0) return payloads

        val target = payloads[targetIndex]
        val kind = attachmentKindForText(target.messageText) ?: AttachmentKind.PHOTO
        val updated = target.copy(
            messageText = target.messageText.ifEmpty {
                if (kind == AttachmentKind.STICKER) "貼圖" else "照片"
            },
            attachment = IncomingAttachment(
                bitmap = picture,
                mimeType = "image/jpeg",
                kind = kind,
                width = picture.width,
                height = picture.height,
            ),
        )
        return payloads.toMutableList().also { list -> list[targetIndex] = updated }
    }

    private data class ResolvedHeader(
        val senderName: String,
        val titleDerivedSubSender: String?,
        val isGroupChat: Boolean,
    )

    private fun resolveGroupHeader(
        source: AppSource,
        conversationTitle: String?,
        normalTitle: String?,
        nonGenericSubText: String?,
        isGroupHint: Boolean,
    ): ResolvedHeader {
        if (!conversationTitle.isNullOrEmpty()) {
            val subFromTitle = normalTitle?.takeIf { it.isNotEmpty() && it != conversationTitle }
            val subFromExtra = nonGenericSubText?.takeIf { it != conversationTitle && (isGroupHint || subFromTitle != null) }
            if (subFromExtra != null && isGroupHint) {
                return ResolvedHeader(
                    senderName = subFromExtra,
                    titleDerivedSubSender = normalTitle?.takeIf { it != subFromExtra } ?: conversationTitle.takeIf { it != subFromExtra },
                    isGroupChat = true,
                )
            }
            return ResolvedHeader(
                senderName = conversationTitle,
                titleDerivedSubSender = subFromTitle,
                isGroupChat = isGroupHint || subFromTitle != null,
            )
        }

        if (!nonGenericSubText.isNullOrEmpty()) {
            val member = normalTitle?.takeIf { it.isNotEmpty() && it != nonGenericSubText }
            return ResolvedHeader(
                senderName = nonGenericSubText,
                titleDerivedSubSender = member,
                isGroupChat = true,
            )
        }

        if (!normalTitle.isNullOrEmpty()) {
            val split = splitGroupAndMemberFromTitle(normalTitle, isGroupHint)
            if (split != null) {
                return ResolvedHeader(
                    senderName = split.first,
                    titleDerivedSubSender = split.second,
                    isGroupChat = true,
                )
            }
            return ResolvedHeader(
                senderName = normalTitle,
                titleDerivedSubSender = null,
                isGroupChat = isGroupHint,
            )
        }

        return ResolvedHeader(senderName = "", titleDerivedSubSender = null, isGroupChat = false)
    }

    private fun stripNotificationCountSuffix(raw: String): String {
        return raw.replace(notificationCountSuffixRegex, "").trim()
    }

    private fun isNonGenericGroupLabel(text: String, source: AppSource): Boolean {
        if (text.isBlank()) return false
        if (text.equals(source.displayName, ignoreCase = true)) return false
        if (text.equals("LINE", ignoreCase = true) || text.equals("LINE WORKS", ignoreCase = true)) return false
        if (genericSubTextCountRegex.matches(text)) return false
        if (text.contains("則") || text.contains("message", ignoreCase = true) || text.contains("unread", ignoreCase = true)) {
            return false
        }
        return true
    }

    private fun splitGroupAndMemberFromTitle(
        title: String,
        isGroupHint: Boolean,
    ): Pair<String, String>? {
        // 1. "Alice @ 群組名稱" or "Alice＠群組名稱"
        val atFullIdx = title.indexOf('＠')
        if (atFullIdx in 1 until title.length - 1) {
            val member = title.substring(0, atFullIdx).trim()
            val group = title.substring(atFullIdx + 1).trim()
            if (member.isNotEmpty() && group.isNotEmpty()) return group to member
        }
        val atSpacedIdx = title.indexOf(" @ ")
        if (atSpacedIdx in 1 until title.length - 3) {
            val member = title.substring(0, atSpacedIdx).trim()
            val group = title.substring(atSpacedIdx + 3).trim()
            if (member.isNotEmpty() && group.isNotEmpty()) return group to member
        }

        // 2. "群組名稱：Alice" or "群組名稱: Alice"
        val fullColonIdx = title.indexOf('：')
        val asciiColonIdx = title.indexOf(": ")
        val colonIdx = when {
            fullColonIdx in 1..60 -> fullColonIdx
            asciiColonIdx in 1..60 -> asciiColonIdx
            else -> -1
        }
        if (colonIdx > 0) {
            val group = title.substring(0, colonIdx).trim()
            val sepLen = if (title[colonIdx] == ':') 2 else 1
            val member = title.substring(colonIdx + sepLen).trim()
            if (group.isNotEmpty() &&
                member.isNotEmpty() &&
                !group.contains("http", ignoreCase = true) &&
                group.any { !it.isDigit() }
            ) {
                return group to member
            }
        }

        // 3. "Alice (群組名稱)" / "Alice（群組名稱）" when explicitly flagged as group (ignore numeric member count like "熱軋廠A班 (15)")
        if (isGroupHint && (title.endsWith(')') || title.endsWith('）'))) {
            val closeChar = title.last()
            val openChar = if (closeChar == ')') '(' else '（'
            val openIdx = title.lastIndexOf(openChar)
            if (openIdx > 0) {
                val member = title.substring(0, openIdx).trim()
                val inside = title.substring(openIdx + 1, title.length - 1).trim()
                if (member.isNotEmpty() && inside.isNotEmpty() && inside.any { !it.isDigit() }) {
                    return inside to member
                }
            }
        }
        return null
    }

    private fun splitSubSenderIfPresent(text: String, title: String): Pair<String?, String> {
        val colonIndex = text.indexOf(": ").takeIf { it in 1..24 }
            ?: text.indexOf("：").takeIf { it in 1..24 }
        if (colonIndex != null) {
            // 「標題：」後緊接換行代表是訊息內容（例如「結算如下：\n- ...」），不是發送者前綴。
            val charAfterColon = text.getOrNull(colonIndex + 1)
            if (charAfterColon == '\n' || charAfterColon == '\r') return null to text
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
            val bmp = loadIconCompatBitmap(context, personIcon)
            if (bmp != null) return bmp
        }

        return extractLargeIconBitmap(context, notification)
    }

    fun extractConversationAvatarBitmap(
        context: Context,
        notification: Notification,
        isGroupChat: Boolean,
    ): Bitmap? {
        // For group chats, keep the group/conversation large icon only (do not overwrite group icon with a member's Person icon)
        return if (isGroupChat) {
            extractLargeIconBitmap(context, notification)
        } else {
            extractAvatarBitmap(context, notification)
        }
    }

    fun extractMemberAvatarBitmaps(
        context: Context,
        notification: Notification,
        groupName: String,
        rawGroupName: String? = null,
        fallbackMemberName: String? = null,
    ): Map<String, Bitmap> {
        val result = LinkedHashMap<String, Bitmap>()
        val cleanGroup = groupName.trim()
        val cleanRawGroup = rawGroupName?.trim()
        val normalizedGroup = MessageRepository.normalizeGroupNameForMatching(cleanGroup)
        val normalizedRawGroup = cleanRawGroup?.let { MessageRepository.normalizeGroupNameForMatching(it) }

        fun isGroupSelfName(candidate: String): Boolean {
            if (candidate.isEmpty()) return true
            if (candidate == cleanGroup || (cleanRawGroup != null && candidate == cleanRawGroup)) return true
            val normalizedCandidate = MessageRepository.normalizeGroupNameForMatching(candidate)
            return (normalizedGroup.isNotEmpty() && normalizedCandidate.equals(normalizedGroup, ignoreCase = true)) ||
                (!normalizedRawGroup.isNullOrEmpty() && normalizedCandidate.equals(normalizedRawGroup, ignoreCase = true))
        }

        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (messagingStyle != null) {
            val allStyleMessages = messagingStyle.historicMessages + messagingStyle.messages
            for (msg in allStyleMessages) {
                val rawName = msg.person?.name?.toString()?.trim()?.let(::stripNotificationCountSuffix).orEmpty()
                val text = msg.text?.toString()?.trim().orEmpty()
                val memberName = if (isGroupSelfName(rawName)) {
                    splitSubSenderIfPresent(text, cleanGroup).first
                        ?: fallbackMemberName?.trim()?.takeIf { !isGroupSelfName(it) }
                        ?: ""
                } else {
                    rawName
                }
                if (memberName.isEmpty() || isGroupSelfName(memberName)) continue
                if (result.containsKey(memberName)) continue
                // 只採用「成員自己的」Person icon。
                // 群組聊天的 largeIcon 是群組圖而非成員大頭貼，
                // 若拿來當 fallback 會讓群內每位成員都顯示同一張群組圖。
                // 取不到個人頭像時乾脆不存檔，讓 UI 以姓名首字母替代。
                val personIcon = msg.person?.icon ?: continue
                val bmp = loadIconCompatBitmap(context, personIcon) ?: continue
                result[memberName] = bmp
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val extras = notification.extras
            if (extras != null) {
                extractMemberAvatarsFromNativeMessages(
                    context = context,
                    extras = extras,
                    extraKey = Notification.EXTRA_HISTORIC_MESSAGES,
                    cleanGroup = cleanGroup,
                    fallbackMemberName = fallbackMemberName,
                    isGroupSelfName = ::isGroupSelfName,
                    into = result,
                )
                extractMemberAvatarsFromNativeMessages(
                    context = context,
                    extras = extras,
                    extraKey = Notification.EXTRA_MESSAGES,
                    cleanGroup = cleanGroup,
                    fallbackMemberName = fallbackMemberName,
                    isGroupSelfName = ::isGroupSelfName,
                    into = result,
                )
                val peopleList = BundleCompat.getParcelableArrayList(
                    extras,
                    Notification.EXTRA_PEOPLE_LIST,
                    android.app.Person::class.java,
                )
                peopleList?.forEach { person ->
                    val name = person.name?.toString()?.trim()?.let(::stripNotificationCountSuffix).orEmpty()
                    if (name.isEmpty() || isGroupSelfName(name) || result.containsKey(name)) return@forEach
                    // 同樣只採用成員自己的 icon，不以群組圖替代。
                    val icon = person.icon ?: return@forEach
                    val bmp = loadAndroidIconBitmap(context, icon) ?: return@forEach
                    result[name] = bmp
                }
            }
        }

        return result
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun extractMemberAvatarsFromNativeMessages(
        context: Context,
        extras: Bundle,
        extraKey: String,
        cleanGroup: String,
        fallbackMemberName: String?,
        isGroupSelfName: (String) -> Boolean,
        into: MutableMap<String, Bitmap>,
    ) {
        @Suppress("DEPRECATION")
        val rawMessages = extras.getParcelableArray(extraKey) ?: return
        for (item in rawMessages) {
            val bundle = item as? Bundle ?: continue
            val person = BundleCompat.getParcelable(bundle, "sender_person", android.app.Person::class.java)
                ?: continue
            val rawName = person.name?.toString()?.trim()?.let(::stripNotificationCountSuffix)
                ?: bundle.getCharSequence("sender")?.toString()?.trim()?.let(::stripNotificationCountSuffix)
                ?: ""
            val text = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            val memberName = if (isGroupSelfName(rawName)) {
                splitSubSenderIfPresent(text, cleanGroup).first
                    ?: fallbackMemberName?.trim()?.takeIf { !isGroupSelfName(it) }
                    ?: ""
            } else {
                rawName
            }
            if (memberName.isEmpty() || isGroupSelfName(memberName) || into.containsKey(memberName)) continue
            // 只採用成員自己的 Person icon；不以群組圖替代（否則每位成員都變成群組圖）。
            val icon = person.icon ?: continue
            val bmp = loadAndroidIconBitmap(context, icon) ?: continue
            into[memberName] = bmp
        }
    }

    private fun loadIconCompatBitmap(context: Context, iconCompat: IconCompat): Bitmap? {
        val fromDrawable = runCatching { iconCompat.loadDrawable(context) }
            .getOrNull()
            ?.let(::drawableToScaledBitmap)
        if (fromDrawable != null) return fromDrawable

        if (iconCompat.type == IconCompat.TYPE_URI || iconCompat.type == IconCompat.TYPE_URI_ADAPTIVE_BITMAP) {
            val fromUri = runCatching {
                context.contentResolver.openInputStream(iconCompat.uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { scaleBitmap(it, 144) }
            if (fromUri != null) return fromUri
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val platformIcon = runCatching { iconCompat.toIcon(context) }.getOrNull()
            if (platformIcon != null) {
                return loadAndroidIconBitmap(context, platformIcon)
            }
        }
        return null
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private fun loadAndroidIconBitmap(context: Context, icon: Icon): Bitmap? {
        val fromDrawable = runCatching { icon.loadDrawable(context) }
            .getOrNull()
            ?.let(::drawableToScaledBitmap)
        if (fromDrawable != null) return fromDrawable

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val isUriType = icon.type == Icon.TYPE_URI ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && icon.type == Icon.TYPE_URI_ADAPTIVE_BITMAP)
            if (isUriType) {
                val fromUri = runCatching {
                    context.contentResolver.openInputStream(icon.uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()?.let { scaleBitmap(it, 144) }
                if (fromUri != null) return fromUri
            }
            if (icon.type == Icon.TYPE_RESOURCE) {
                val fromPkgCtx = runCatching {
                    val pkgCtx = context.createPackageContext(icon.resPackage, 0)
                    icon.loadDrawable(pkgCtx)
                }.getOrNull()?.let(::drawableToScaledBitmap)
                if (fromPkgCtx != null) return fromPkgCtx
            }
        }
        return null
    }

    private fun extractLargeIconBitmap(
        context: Context,
        notification: Notification,
    ): Bitmap? {
        val largeIcon = notification.getLargeIcon()
        if (largeIcon != null) {
            val bmp = loadAndroidIconBitmap(context, largeIcon)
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

    /**
     * 從通知的 Action 中找出「直接回覆」動作。
     *
     * Android 11 (API 30) 起的通知可內嵌回覆輸入框；
     * LINE / LINE WORKS 在部分通知中會提供這個動作，
     * 讓使用者不必切回來源 App 就能直接回覆。
     */
    fun extractReplyAction(
        context: Context,
        notification: Notification,
        sourcePackage: String,
    ): com.example.data.ReplyAction? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null

        val actions = notification.actions ?: return null
        actions.forEach { action ->
            val remoteInputs = action.remoteInputs ?: return@forEach
            val replyInput = remoteInputs.firstOrNull { input ->
                input.allowFreeFormInput
            } ?: return@forEach

            val replyIntent = action.actionIntent ?: return@forEach
            val label = action.title?.toString()?.trim().orEmpty()

            return com.example.data.ReplyAction(
                replyIntent = replyIntent,
                label = label.ifEmpty { "回覆" },
                sourcePackage = sourcePackage,
                // 結果鍵必須與 RemoteInput 建立時指定的 key 一致，
                // 否則來源 App 讀不到回覆文字。
                resultKey = replyInput.resultKey,
                // PendingIntent.send 需要非 null 的 Context
                appContext = context.applicationContext,
            )
        }
        return null
    }
}
