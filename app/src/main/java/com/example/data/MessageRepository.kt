package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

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
)

class MessageRepository(
    private val messageDao: MessageDao,
    private val chatControlDao: ChatControlDao,
    private val pendingIntentStore: PendingIntentStore,
) {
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

    suspend fun recordIncomingBatch(
        conversationKey: String,
        payloads: List<IncomingMessagePayload>,
    ): List<MessageRecord> {
        if (payloads.isEmpty()) return emptyList()
        val existingRecent = messageDao.getRecentMessagesForConversation(conversationKey, limit = 15)

        val toInsert = mutableListOf<MessageRecord>()
        for (payload in payloads) {
            val cleanText = payload.messageText.trim()
            if (cleanText.isEmpty()) continue

            val isDuplicate = existingRecent.any { existing ->
                val sameContent = existing.messageText == cleanText && existing.subSender == payload.subSender
                if (!sameContent) {
                    false
                } else if (payload.fromMultiLineStyle) {
                    kotlin.math.abs(payload.timestamp - existing.timestamp) <= 10 * 60 * 1000L
                } else {
                    kotlin.math.abs(payload.timestamp - existing.timestamp) <= 1500L
                }
            } || toInsert.any { pending ->
                pending.messageText == cleanText &&
                    pending.subSender == payload.subSender &&
                    kotlin.math.abs(payload.timestamp - pending.timestamp) <= 1000L
            }

            if (!isDuplicate) {
                val cleanSub = payload.subSender?.trim()?.takeIf { it.isNotEmpty() }
                toInsert.add(
                    MessageRecord(
                        conversationKey = conversationKey,
                        source = payload.source,
                        senderName = payload.senderName.trim(),
                        subSender = cleanSub,
                        messageText = cleanText,
                        packageName = payload.packageName,
                        timestamp = payload.timestamp,
                        isRead = false,
                        isGroupChat = payload.isGroupChat || cleanSub != null,
                    ),
                )
            }
        }

        if (toInsert.isNotEmpty()) {
            messageDao.insertAndTrim(toInsert, MessageDao.MAX_RETAINED_MESSAGES)
            val latest = toInsert.last()
            val existingControl = chatControlDao.getControl(conversationKey)
            chatControlDao.upsert(
                ChatControlEntity(
                    conversationKey = conversationKey,
                    senderName = latest.senderName,
                    source = latest.source,
                    isGroupChat = (existingControl?.isGroupChat == true) || toInsert.any { it.isGroupChat },
                    enhancedNotificationEnabled = existingControl?.enhancedNotificationEnabled ?: true,
                    updatedAt = latest.timestamp,
                ),
            )
        }
        return toInsert
    }

    suspend fun getAllUnreadMessageIds(): List<Long> = messageDao.getAllUnreadMessageIds()

    suspend fun markConversationRead(conversationKey: String) {
        messageDao.markConversationRead(conversationKey)
    }

    suspend fun markAllRead() {
        messageDao.markAllRead()
    }

    suspend fun deleteConversation(conversationKey: String) {
        messageDao.deleteConversation(conversationKey)
        chatControlDao.deleteByKey(conversationKey)
        pendingIntentStore.remove(conversationKey)
    }

    suspend fun purgeExpiredMessages(
        retentionHours: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Int {
        if (retentionHours <= 0) return 0
        val cutoff = nowMillis - retentionHours * 3_600_000L
        return messageDao.deleteOlderThan(cutoff)
    }

    suspend fun clearAllHistory() {
        messageDao.deleteAll()
        chatControlDao.deleteAll()
        pendingIntentStore.clear()
    }

    companion object {
        const val MAX_RETAINED_MESSAGES = MessageDao.MAX_RETAINED_MESSAGES

        fun buildConversationKey(source: AppSource, senderName: String): String {
            return "${source.name}:${senderName.trim()}"
        }
    }
}
