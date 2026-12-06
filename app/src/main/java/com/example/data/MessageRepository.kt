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

    suspend fun setEnhancedNotificationEnabled(
        conversationKey: String,
        senderName: String,
        source: AppSource,
        isGroupChat: Boolean,
        enabled: Boolean,
    ) {
        chatControlDao.upsert(
            ChatControlEntity(
                conversationKey = conversationKey,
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

            val toInsert = mutableListOf<MessageRecord>()
            for (payload in payloads) {
                val prepared = payload.attachment?.let { attachmentStore?.prepare(it) }
                val cleanText = payload.messageText.trim().ifEmpty { prepared?.fallbackText.orEmpty() }
                if (cleanText.isEmpty()) continue
                val cleanSub = payload.subSender?.trim()?.takeIf { it.isNotEmpty() }
                val timeWindow = if (payload.fromMultiLineStyle) 10 * 60 * 1000L else 4_000L

                val sameTextExisting = existingRecent.firstOrNull { existing ->
                    existing.messageText == cleanText &&
                        existing.subSender == cleanSub &&
                        kotlin.math.abs(payload.timestamp - existing.timestamp) <= timeWindow
                }

                if (sameTextExisting != null) {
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

                val isDuplicateInBatch = toInsert.any { pending ->
                    pending.messageText == cleanText &&
                        pending.subSender == cleanSub &&
                        kotlin.math.abs(payload.timestamp - pending.timestamp) <= 1_000L &&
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
                val removedPaths = messageDao.insertAndTrim(records, MessageDao.MAX_RETAINED_MESSAGES)
                attachmentStore?.deleteAll(removedPaths)
                val latest = records.last()
                val existingControl = chatControlDao.getControl(conversationKey)
                chatControlDao.upsert(
                    ChatControlEntity(
                        conversationKey = conversationKey,
                        senderName = latest.senderName,
                        source = latest.source,
                        isGroupChat = (existingControl?.isGroupChat == true) || records.any { it.isGroupChat },
                        enhancedNotificationEnabled = existingControl?.enhancedNotificationEnabled ?: true,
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

    suspend fun clearAllHistory() {
        messageDao.deleteAll()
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
