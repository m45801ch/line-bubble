package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ConversationSummary(
    val conversationKey: String,
    val source: AppSource,
    val senderName: String,
    val packageName: String,
    val latestTimestamp: Long,
    val unreadCount: Int,
    val totalMessageCount: Int,
    val isGroupChat: Boolean,
    val groupMembers: List<String>,
    val enhancedNotificationEnabled: Boolean,
    val stackedPreviewMessages: List<MessageRecord>,
)

data class IncomingMessagePayload(
    val source: AppSource,
    val senderName: String,
    val subSender: String? = null,
    val messageText: String,
    val packageName: String,
    val timestamp: Long,
    val isGroupChat: Boolean = false,
    val fromMultiLineStyle: Boolean = false,
    /**
     * 來源通知的訊息時間戳是 LINE 提供的固定時間（MessagingStyle 的 msg.timestamp）。
     * 這類時間戳在通知更新時不會變動，因此重複通知可用較短的時間窗判定；
     * 避免同一聊天室內連續出現相同內容（例如「好」、「貼圖」）時新訊息被誤判為重複而丟失。
     */
    val stableMessageTimestamp: Boolean = false,
    val attachment: IncomingAttachment? = null,
)

class MessageRepository(
    private val messageDao: MessageDao,
    private val chatControlDao: ChatControlDao,
    private val pendingIntentStore: PendingIntentStore,
    private val attachmentStore: AttachmentStore? = null,
) {
    private val recordMutex = Mutex()

    val allMessages: Flow<List<MessageRecord>> = messageDao.observeAllMessages()

    val totalMessageCount: Flow<Int> = messageDao.observeTotalCount()

    val chatControls: Flow<List<ChatControlEntity>> = chatControlDao.observeAllControls()

    val conversationSummaries: Flow<List<ConversationSummary>> = combine(
        allMessages,
        chatControls,
    ) { records, controls ->
        val controlMap = controls.associateBy { it.conversationKey }
        records
            .groupBy { it.conversationKey }
            .map { (key, group) ->
                val chronological = group.sortedWith(compareBy<MessageRecord> { it.timestamp }.thenBy { it.id })
                val latest = chronological.last()
                val members = chronological
                    .mapNotNull { it.subSender?.trim()?.takeIf { s -> s.isNotEmpty() } }
                    .distinct()
                val isGroup = chronological.any { it.isGroupChat } || members.size > 1
                val control = controlMap[key]

                ConversationSummary(
                    conversationKey = key,
                    source = latest.source,
                    senderName = latest.senderName,
                    packageName = latest.packageName,
                    latestTimestamp = latest.timestamp,
                    unreadCount = chronological.count { !it.isRead },
                    totalMessageCount = chronological.size,
                    isGroupChat = isGroup,
                    groupMembers = members,
                    enhancedNotificationEnabled = control?.enhancedNotificationEnabled ?: true,
                    stackedPreviewMessages = chronological.takeLast(5),
                )
            }
            .sortedByDescending { it.latestTimestamp }
    }

    fun observeConversationMessages(conversationKey: String): Flow<List<MessageRecord>> =
        messageDao.observeMessagesForConversation(conversationKey)

    fun observeConversationControl(conversationKey: String): Flow<Boolean> =
        chatControlDao.observeControl(conversationKey).map { it?.enhancedNotificationEnabled ?: true }

    suspend fun isEnhancedNotificationEnabled(conversationKey: String): Boolean =
        chatControlDao.getControl(conversationKey)?.enhancedNotificationEnabled ?: true

    suspend fun getChatControl(conversationKey: String): ChatControlEntity? =
        chatControlDao.getControl(conversationKey)

    suspend fun getAllChatControls(): List<ChatControlEntity> = chatControlDao.getAllControlsOnce()

    suspend fun setEnhancedNotificationEnabled(
        conversationKey: String,
        senderName: String,
        source: AppSource,
        isGroupChat: Boolean,
        enabled: Boolean,
    ) {
        val existing = chatControlDao.getControl(conversationKey)
        chatControlDao.upsert(
            (existing ?: ChatControlEntity(
                conversationKey = conversationKey,
                senderName = senderName,
                source = source,
                isGroupChat = isGroupChat,
            )).copy(
                senderName = senderName,
                source = source,
                isGroupChat = isGroupChat,
                enhancedNotificationEnabled = enabled,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun getRecentMessagesForNotification(conversationKey: String, limit: Int = 8): List<MessageRecord> =
        messageDao.getRecentMessagesForConversation(conversationKey, limit)
            .sortedWith(compareBy<MessageRecord> { it.timestamp }.thenBy { it.id })

    suspend fun getRecentUnreadMessagesForNotification(conversationKey: String, limit: Int = 8): List<MessageRecord> =
        messageDao.getUnreadMessagesForConversation(conversationKey, limit)
            .sortedWith(compareBy<MessageRecord> { it.timestamp }.thenBy { it.id })

    suspend fun getUnreadCountForConversation(conversationKey: String): Int =
        messageDao.getUnreadCountForConversation(conversationKey)

    suspend fun resolveCanonicalConversation(
        source: AppSource,
        senderName: String,
        isGroupChat: Boolean,
    ): Pair<String, String> {
        val cleanName = senderName.trim()
        val exactKey = buildConversationKey(source, cleanName)
        if (!isGroupChat || cleanName.isEmpty()) {
            return exactKey to cleanName
        }

        if (chatControlDao.getControl(exactKey) != null) {
            return exactKey to cleanName
        }

        val normalizedIncoming = normalizeGroupNameForMatching(cleanName)
        if (normalizedIncoming.isNotEmpty()) {
            val matchingExisting = chatControlDao.getGroupControlsBySource(source).firstOrNull { existing ->
                normalizeGroupNameForMatching(existing.senderName).equals(normalizedIncoming, ignoreCase = true)
            }
            if (matchingExisting != null) {
                return matchingExisting.conversationKey to matchingExisting.senderName
            }
        }
        return exactKey to cleanName
    }

    suspend fun recordIncomingBatch(
        conversationKey: String,
        payloads: List<IncomingMessagePayload>,
    ): List<MessageRecord> {
        if (payloads.isEmpty()) return emptyList()
        return recordMutex.withLock {
            val existingRecent = messageDao.getRecentMessagesForConversation(conversationKey, limit = 15)
            // 已比對過的舊訊息只能被抵銷一次，避免同一則通知內有多則相同內容時，
            // 新訊息被誤判成「重複通知」而遭丟棄。
            val consumedExistingIds = mutableSetOf<Long>()

            val toInsert = mutableListOf<MessageRecord>()
            for (payload in payloads) {
                val prepared = payload.attachment?.let { attachmentStore?.prepare(it) }
                val cleanText = payload.messageText.trim().ifEmpty { prepared?.fallbackText.orEmpty() }
                if (cleanText.isEmpty()) continue
                val cleanSub = payload.subSender?.trim()?.takeIf { it.isNotEmpty() }
                val timeWindow = when {
                    // LINE MessagingStyle 的訊息時間固定不變：
                    // 同一則通知重送時時間戳完全相同；新訊息即使內容相同，時間戳也會不同。
                    payload.stableMessageTimestamp -> 0L
                    // InboxStyle 等多行文字沒有固定時間戳，改以較長時間窗比對重複通知
                    payload.fromMultiLineStyle -> 10 * 60 * 1000L
                    else -> 4_000L
                }

                val sameTextExisting = existingRecent.firstOrNull { existing ->
                    existing.id !in consumedExistingIds &&
                        existing.messageText == cleanText &&
                        existing.subSender == cleanSub &&
                        kotlin.math.abs(payload.timestamp - existing.timestamp) <= timeWindow
                }

                if (sameTextExisting != null) {
                    consumedExistingIds.add(sameTextExisting.id)
                    when {
                        prepared == null -> Unit
                        sameTextExisting.attachmentHash == null -> {
                            // The same message later arrived with its picture; upgrade the stored record.
                            val path = attachmentStore?.write(prepared)
                            if (path != null) {
                                messageDao.updateAttachment(
                                    id = sameTextExisting.id,
                                    path = path,
                                    hash = prepared.hash,
                                    mimeType = prepared.mimeType,
                                    kind = prepared.kind.name,
                                    width = prepared.width,
                                    height = prepared.height,
                                )
                            }
                        }
                        sameTextExisting.attachmentHash == prepared.hash -> Unit
                        // Different picture with identical caption: keep them as separate messages.
                        else -> toInsert.add(
                            buildRecord(
                                conversationKey = conversationKey,
                                payload = payload,
                                cleanText = cleanText,
                                cleanSub = cleanSub,
                                prepared = prepared,
                            ),
                        )
                    }
                    continue
                }

                // 固定時間戳的訊息只以完全相同的時間戳視為同訊息；
                // 避免同一通知內連續兩則相同內容（例如「好」、「貼圖」）被誤刪。
                val batchTimestampTolerance = if (payload.stableMessageTimestamp) 0L else 1_000L
                val isDuplicateInBatch = toInsert.any { pending ->
                    pending.messageText == cleanText &&
                        pending.subSender == cleanSub &&
                        kotlin.math.abs(payload.timestamp - pending.timestamp) <= batchTimestampTolerance &&
                        (prepared == null || pending.attachmentHash == prepared.hash)
                }

                if (!isDuplicateInBatch) {
                    toInsert.add(
                        buildRecord(
                            conversationKey = conversationKey,
                            payload = payload,
                            cleanText = cleanText,
                            cleanSub = cleanSub,
                            prepared = prepared,
                        ),
                    )
                }
            }

            if (toInsert.isNotEmpty()) {
                val writtenPaths = mutableListOf<String>()
                val records = toInsert.map { record ->
                    if (record.attachmentPath == null) {
                        record
                    } else {
                        writtenPaths += record.attachmentPath
                        record
                    }
                }
                // 只寫入，不在這裡做總量淘汰；改由 trimPerConversationLimits()
                // 依「每個對話各自的則數上限」處理。
                messageDao.insertAll(records)
                val latest = records.last()
                val existingControl = chatControlDao.getControl(conversationKey)
                chatControlDao.upsert(
                    ChatControlEntity(
                        conversationKey = conversationKey,
                        senderName = latest.senderName,
                        source = latest.source,
                        isGroupChat = (existingControl?.isGroupChat == true) || records.any { it.isGroupChat },
                        enhancedNotificationEnabled = existingControl?.enhancedNotificationEnabled ?: true,
                        // 保留使用者為此對話設定的專屬保留規則，避免每則新訊息都把它重設
                        retentionHours = existingControl?.retentionHours ?: -1,
                        maxRetainedMessages = existingControl?.maxRetainedMessages ?: -1,
                        // 保留此對話的個別提示音設定
                        soundMode = existingControl?.soundMode ?: ChatSoundMode.FOLLOW_GLOBAL,
                        customSoundUri = existingControl?.customSoundUri,
                        updatedAt = latest.timestamp,
                    ),
                )
            }
            toInsert
        }
    }

    private suspend fun buildRecord(
        conversationKey: String,
        payload: IncomingMessagePayload,
        cleanText: String,
        cleanSub: String?,
        prepared: PreparedAttachment?,
    ): MessageRecord {
        val path = prepared?.let { attachmentStore?.write(it) }
        return MessageRecord(
            conversationKey = conversationKey,
            source = payload.source,
            senderName = payload.senderName.trim(),
            subSender = cleanSub,
            messageText = cleanText,
            packageName = payload.packageName,
            timestamp = payload.timestamp,
            isRead = false,
            isGroupChat = payload.isGroupChat || cleanSub != null,
            attachmentPath = path,
            attachmentHash = prepared?.hash,
            attachmentMimeType = prepared?.mimeType,
            attachmentKind = prepared?.kind,
            attachmentWidth = prepared?.width ?: 0,
            attachmentHeight = prepared?.height ?: 0,
        )
    }

    suspend fun getAllUnreadMessageIds(): List<Long> = messageDao.getAllUnreadMessageIds()

    suspend fun markConversationRead(conversationKey: String) {
        messageDao.markConversationRead(conversationKey)
    }

    suspend fun markAllRead() {
        messageDao.markAllRead()
    }

    suspend fun deleteConversation(conversationKey: String) {
        val paths = messageDao.getAttachmentPathsForConversation(conversationKey)
        messageDao.deleteConversation(conversationKey)
        chatControlDao.deleteByKey(conversationKey)
        pendingIntentStore.remove(conversationKey)
        attachmentStore?.deleteAll(paths)
    }

    /**
     * 刪除單一則訊息。
     *
     * 若該訊息帶有附件檔案，一併刪除本機檔案，避免留下孤兒檔案。
     */
    suspend fun deleteMessage(id: Long) {
        val attachmentPath = messageDao.getMessageAttachmentPath(id)
        messageDao.deleteMessageById(id)
        if (!attachmentPath.isNullOrBlank()) {
            attachmentStore?.deleteAll(listOf(attachmentPath))
        }
    }

    suspend fun purgeExpiredMessages(
        retentionHours: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        if (retentionHours <= 0) return 0
        val cutoff = nowMillis - retentionHours * 3_600_000L
        val paths = messageDao.getAttachmentPathsOlderThan(cutoff)
        val deleted = messageDao.deleteOlderThan(cutoff)
        attachmentStore?.deleteAll(paths)
        return deleted
    }

    /**
     * 依「個人／群組／LINE WORKS」三種保留時長分別清除過期訊息。
     *
     * 每個類別各自以自己的截止時間判斷，互不影響；時長為 0 表示該類別不限時間。
     *
     * @return 總共刪除的訊息數
     */
    suspend fun purgeExpiredMessagesByCategory(
        personalHours: Int,
        groupHours: Int,
        worksHours: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        var total = 0

        if (personalHours > 0) {
            val cutoff = nowMillis - personalHours * 3_600_000L
            val paths = messageDao.getAttachmentPathsOlderThanInCategory(
                cutoff, AppSource.LINE, isGroupChat = false,
            )
            total += messageDao.deleteOlderThanInCategory(cutoff, AppSource.LINE, isGroupChat = false)
            attachmentStore?.deleteAll(paths)
        }

        if (groupHours > 0) {
            val cutoff = nowMillis - groupHours * 3_600_000L
            val paths = messageDao.getAttachmentPathsOlderThanInCategory(
                cutoff, AppSource.LINE, isGroupChat = true,
            )
            total += messageDao.deleteOlderThanInCategory(cutoff, AppSource.LINE, isGroupChat = true)
            attachmentStore?.deleteAll(paths)
        }

        if (worksHours > 0) {
            val cutoff = nowMillis - worksHours * 3_600_000L
            val paths = messageDao.getAttachmentPathsOlderThanForSource(cutoff, AppSource.LINE_WORKS)
            total += messageDao.deleteOlderThanForSource(cutoff, AppSource.LINE_WORKS)
            attachmentStore?.deleteAll(paths)
        }

        return total
    }

    /**
     * 依「每個對話各自的則數上限」淘汰最舊的訊息。
     *
     * **時間優先原則**：只要該對話設定了保留時長（> 0），就只套用時間規則，
     * 則數上限不生效；只有「不限時間」時才使用則數上限。
     *
     * 上限的決定順序：對話專屬設定 → 分類設定。
     *
     * @return 總共刪除的訊息數
     */
    suspend fun trimPerConversationLimits(
        personalMax: Int,
        groupMax: Int,
        worksMax: Int,
        personalHours: Int = 0,
        groupHours: Int = 0,
        worksHours: Int = 0,
    ): Int {
        val controls = chatControlDao.getAllControlsOnce().associateBy { it.conversationKey }
        val metas = messageDao.getConversationMetas()
        var total = 0

        metas.forEach { meta ->
            val categoryHours = when {
                meta.source == AppSource.LINE_WORKS -> worksHours
                meta.isGroupChat -> groupHours
                else -> personalHours
            }
            // 時間優先：有設定保留時長時，則數上限不生效
            if (categoryHours > 0) return@forEach

            val categoryMax = when {
                meta.source == AppSource.LINE_WORKS -> worksMax
                meta.isGroupChat -> groupMax
                else -> personalMax
            }
            val override = controls[meta.conversationKey]?.maxRetainedMessages ?: -1
            val cap = override.takeIf { it >= 0 } ?: categoryMax
            if (cap <= 0) return@forEach

            val paths = messageDao.getAttachmentPathsBeyondConversationLimit(
                meta.conversationKey,
                cap,
            )
            total += messageDao.trimConversationToMaxCount(meta.conversationKey, cap)
            attachmentStore?.deleteAll(paths)
        }

        return total
    }

    /**
     * 只針對單一對話套用其上限（收到新訊息後可立即處理該對話）。
     *
     * 同樣遵守**時間優先原則**：該對話有設定保留時長時，不套用則數上限。
     */
    suspend fun trimConversationToLimit(
        conversationKey: String,
        personalMax: Int,
        groupMax: Int,
        worksMax: Int,
        personalHours: Int = 0,
        groupHours: Int = 0,
        worksHours: Int = 0,
    ): Int {
        val control = chatControlDao.getControl(conversationKey)
        val meta = messageDao.getConversationMeta(conversationKey) ?: return 0
        val categoryHours = when {
            meta.source == AppSource.LINE_WORKS -> worksHours
            meta.isGroupChat -> groupHours
            else -> personalHours
        }
        // 時間優先：有設定保留時長時，則數上限不生效
        if (categoryHours > 0) return 0

        val categoryMax = when {
            meta.source == AppSource.LINE_WORKS -> worksMax
            meta.isGroupChat -> groupMax
            else -> personalMax
        }
        val override = control?.maxRetainedMessages ?: -1
        val cap = override.takeIf { it >= 0 } ?: categoryMax
        if (cap <= 0) return 0

        val paths = messageDao.getAttachmentPathsBeyondConversationLimit(conversationKey, cap)
        val deleted = messageDao.trimConversationToMaxCount(conversationKey, cap)
        attachmentStore?.deleteAll(paths)
        return deleted
    }

    /**
     * 對**所有對話**套用保留規則。
     *
     * 每個對話各自決定「時間」或「則數」：
     * 1. 該對話有專屬設定（`retentionHours` / `maxRetainedMessages` ≥ 0）→ 用專屬設定
     * 2. 否則跟隨分類設定
     *
     * 規則本身維持**時間優先**：有設定保留時長就只看時間，否則才看則數上限。
     *
     * @return 總共刪除的訊息數
     */
    suspend fun applyRetentionRules(
        personalHours: Int,
        groupHours: Int,
        worksHours: Int,
        personalMax: Int,
        groupMax: Int,
        worksMax: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        val controls = chatControlDao.getAllControlsOnce().associateBy { it.conversationKey }
        val metas = messageDao.getConversationMetas()
        var total = 0

        metas.forEach { meta ->
            total += applyRulesToConversation(
                conversationKey = meta.conversationKey,
                source = meta.source,
                isGroupChat = meta.isGroupChat,
                control = controls[meta.conversationKey],
                personalHours = personalHours,
                groupHours = groupHours,
                worksHours = worksHours,
                personalMax = personalMax,
                groupMax = groupMax,
                worksMax = worksMax,
                nowMillis = nowMillis,
            )
        }

        return total
    }

    /** 只對單一對話套用保留規則（收到新訊息後立即處理該對話）。 */
    suspend fun applyRetentionRulesToConversation(
        conversationKey: String,
        personalHours: Int,
        groupHours: Int,
        worksHours: Int,
        personalMax: Int,
        groupMax: Int,
        worksMax: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        val meta = messageDao.getConversationMeta(conversationKey) ?: return 0
        val control = chatControlDao.getControl(conversationKey)
        return applyRulesToConversation(
            conversationKey = conversationKey,
            source = meta.source,
            isGroupChat = meta.isGroupChat,
            control = control,
            personalHours = personalHours,
            groupHours = groupHours,
            worksHours = worksHours,
            personalMax = personalMax,
            groupMax = groupMax,
            worksMax = worksMax,
            nowMillis = nowMillis,
        )
    }

    private suspend fun applyRulesToConversation(
        conversationKey: String,
        source: AppSource,
        isGroupChat: Boolean,
        control: ChatControlEntity?,
        personalHours: Int,
        groupHours: Int,
        worksHours: Int,
        personalMax: Int,
        groupMax: Int,
        worksMax: Int,
        nowMillis: Long,
    ): Int {
        val categoryHours = when {
            source == AppSource.LINE_WORKS -> worksHours
            isGroupChat -> groupHours
            else -> personalHours
        }
        val categoryMax = when {
            source == AppSource.LINE_WORKS -> worksMax
            isGroupChat -> groupMax
            else -> personalMax
        }

        // 對話專屬設定優先，其次才跟隨分類
        val hours = control?.retentionHours?.takeIf { it >= 0 } ?: categoryHours
        if (hours > 0) {
            // 時間優先：有設定時長時只依時間刪除，不看則數
            val cutoff = nowMillis - hours * 3_600_000L
            val paths = messageDao.getAttachmentPathsOlderThanInConversation(conversationKey, cutoff)
            val deleted = messageDao.deleteConversationOlderThan(conversationKey, cutoff)
            attachmentStore?.deleteAll(paths)
            return deleted
        }

        // 不限時間 → 才依則數上限
        val cap = control?.maxRetainedMessages?.takeIf { it >= 0 } ?: categoryMax
        if (cap <= 0) return 0
        val paths = messageDao.getAttachmentPathsBeyondConversationLimit(conversationKey, cap)
        val deleted = messageDao.trimConversationToMaxCount(conversationKey, cap)
        attachmentStore?.deleteAll(paths)
        return deleted
    }

    /**
     * 設定單一對話專屬的保留設定。
     *
     * @param hours -1 = 跟隨分類／全域；0 = 不限時間；>0 = 指定小時
     * @param maxMessages -1 = 跟隨分類／全域；≥0 = 指定則數
     */
    suspend fun setConversationRetention(
        conversationKey: String,
        hours: Int,
        maxMessages: Int,
    ) {
        val safeHours = if (hours < 0) -1 else hours.coerceIn(0, 8760)
        val safeMax = normalizeConversationMaxMessages(maxMessages)
        chatControlDao.updateRetentionHours(conversationKey, safeHours)
        chatControlDao.updateMaxRetainedMessages(conversationKey, safeMax)
    }

    /**
     * 設定單一對話專屬的則數上限；[count] 為 -1 表示跟隨分類／全域設定。
     */
    suspend fun setConversationMaxRetainedMessages(conversationKey: String, count: Int) {
        val safe = normalizeConversationMaxMessages(count)
        chatControlDao.updateMaxRetainedMessages(conversationKey, safe)
    }

    /**
     * 設定單一對話（個人聯絡人或群組）的提示音模式與自訂提示音 URI。
     *
     * 若對話尚無 chat_controls 記錄（例如尚未收過訊息），則不建立空資料列，
     * 由 UI 提示使用者待收到訊息後再設定。
     */
    suspend fun setConversationSound(
        conversationKey: String,
        mode: ChatSoundMode,
        customSoundUri: String?,
    ) {
        val cleanUri = customSoundUri?.trim()?.takeIf { it.isNotEmpty() }
        chatControlDao.updateSound(conversationKey, mode, cleanUri)
    }

    /** -1 = 跟隨分類／全域；0 = 不限則數；≥1 = 指定則數（夾在允許範圍）。 */
    private fun normalizeConversationMaxMessages(count: Int): Int = when {
        count < 0 -> -1
        count == 0 -> 0
        else -> count.coerceIn(
            UserPreferences.MIN_MAX_RETAINED_MESSAGES,
            UserPreferences.MAX_MAX_RETAINED_MESSAGES,
        )
    }

    suspend fun clearAllHistory() {        messageDao.deleteAll()
        chatControlDao.deleteAll()
        pendingIntentStore.clear()
        attachmentStore?.clear()
    }

    suspend fun getAllAttachmentPaths(): List<String> = messageDao.getAllAttachmentPaths()

    suspend fun pruneOrphanAttachments() {
        val store = attachmentStore ?: return
        store.pruneOrphans(messageDao.getAllAttachmentPaths().toSet())
    }

    companion object {
        const val MAX_RETAINED_MESSAGES = MessageDao.MAX_RETAINED_MESSAGES
        private val GROUP_MEMBER_COUNT_SUFFIX_REGEX = Regex("""\s*[(\（]\d+[)\）]\s*$""")

        fun buildConversationKey(source: AppSource, senderName: String): String {
            return "${source.name}:${senderName.trim()}"
        }

        fun normalizeGroupNameForMatching(name: String): String {
            return name.trim().replace(GROUP_MEMBER_COUNT_SUFFIX_REGEX, "").trim()
        }
    }
}
