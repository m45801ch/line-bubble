package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    @Query("SELECT * FROM message_records ORDER BY timestamp DESC, id DESC")
    fun observeAllMessages(): Flow<List<MessageRecord>>

    @Query("SELECT COUNT(*) FROM message_records")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT * FROM message_records WHERE conversationKey = :conversationKey ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForConversation(conversationKey: String): Flow<List<MessageRecord>>

    @Query("SELECT * FROM message_records WHERE conversationKey = :conversationKey ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessagesForConversation(conversationKey: String, limit: Int = 12): List<MessageRecord>

    @Query("SELECT * FROM message_records WHERE conversationKey = :conversationKey AND isRead = 0 ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getUnreadMessagesForConversation(conversationKey: String, limit: Int = 12): List<MessageRecord>

    @Query("SELECT COUNT(*) FROM message_records WHERE conversationKey = :conversationKey AND isRead = 0")
    suspend fun getUnreadCountForConversation(conversationKey: String): Int

    @Query("SELECT attachmentPath FROM message_records WHERE conversationKey = :conversationKey AND attachmentPath IS NOT NULL")
    suspend fun getAttachmentPathsForConversation(conversationKey: String): List<String>

    @Query("SELECT attachmentPath FROM message_records WHERE timestamp < :cutoffTimestamp AND attachmentPath IS NOT NULL")
    suspend fun getAttachmentPathsOlderThan(cutoffTimestamp: Long): List<String>

    @Query(
        """
        SELECT attachmentPath FROM message_records
        WHERE attachmentPath IS NOT NULL
          AND id NOT IN (
              SELECT id FROM message_records
              ORDER BY timestamp DESC, id DESC
              LIMIT :maxCount
          )
        """,
    )
    suspend fun getAttachmentPathsBeyondLimit(maxCount: Int): List<String>

    @Query("SELECT attachmentPath FROM message_records WHERE attachmentPath IS NOT NULL")
    suspend fun getAllAttachmentPaths(): List<String>

    @Query(
        """
        UPDATE message_records
        SET attachmentPath = :path,
            attachmentHash = :hash,
            attachmentMimeType = :mimeType,
            attachmentKind = :kind,
            attachmentWidth = :width,
            attachmentHeight = :height
        WHERE id = :id
        """,
    )
    suspend fun updateAttachment(
        id: Long,
        path: String,
        hash: String,
        mimeType: String,
        kind: String,
        width: Int,
        height: Int,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<MessageRecord>)

    @Query(
        """
        DELETE FROM message_records
        WHERE id NOT IN (
            SELECT id FROM message_records
            ORDER BY timestamp DESC, id DESC
            LIMIT :maxCount
        )
        """,
    )
    suspend fun trimToMaxCount(maxCount: Int = MAX_RETAINED_MESSAGES)

    @Transaction
    suspend fun insertAndTrim(
        records: List<MessageRecord>,
        maxCount: Int = MAX_RETAINED_MESSAGES,
    ): List<String> {
        if (records.isEmpty()) return emptyList()
        insertAll(records)
        val removedPaths = getAttachmentPathsBeyondLimit(maxCount)
        trimToMaxCount(maxCount)
        return removedPaths
    }

    @Query("SELECT id FROM message_records WHERE isRead = 0")
    suspend fun getAllUnreadMessageIds(): List<Long>

    @Query("UPDATE message_records SET isRead = 1 WHERE conversationKey = :conversationKey AND isRead = 0")
    suspend fun markConversationRead(conversationKey: String)

    @Query("UPDATE message_records SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM message_records WHERE conversationKey = :conversationKey")
    suspend fun deleteConversation(conversationKey: String)

    /** 刪除單一則訊息（長按訊息 → 功能框 → 刪除）。 */
    @Query("DELETE FROM message_records WHERE id = :id")
    suspend fun deleteMessageById(id: Long)

    /** 取得單一訊息的附件路徑（刪除訊息時一併清除檔案）。 */
    @Query("SELECT attachmentPath FROM message_records WHERE id = :id")
    suspend fun getMessageAttachmentPath(id: Long): String?

    @Query("DELETE FROM message_records WHERE timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long): Int

    // ---- 分類保留時長（個人／群組／LINE WORKS 各自獨立）----

    @Query(
        "SELECT attachmentPath FROM message_records " +
            "WHERE timestamp < :cutoffTimestamp AND source = :source " +
            "AND isGroupChat = :isGroupChat AND attachmentPath IS NOT NULL",
    )
    suspend fun getAttachmentPathsOlderThanInCategory(
        cutoffTimestamp: Long,
        source: AppSource,
        isGroupChat: Boolean,
    ): List<String>

    @Query(
        "DELETE FROM message_records " +
            "WHERE timestamp < :cutoffTimestamp AND source = :source " +
            "AND isGroupChat = :isGroupChat",
    )
    suspend fun deleteOlderThanInCategory(
        cutoffTimestamp: Long,
        source: AppSource,
        isGroupChat: Boolean,
    ): Int

    @Query(
        "SELECT attachmentPath FROM message_records " +
            "WHERE timestamp < :cutoffTimestamp AND source = :source " +
            "AND attachmentPath IS NOT NULL",
    )
    suspend fun getAttachmentPathsOlderThanForSource(
        cutoffTimestamp: Long,
        source: AppSource,
    ): List<String>

    @Query(
        "DELETE FROM message_records " +
            "WHERE timestamp < :cutoffTimestamp AND source = :source",
    )
    suspend fun deleteOlderThanForSource(cutoffTimestamp: Long, source: AppSource): Int

    // ---- 分類則數上限（個人／群組／LINE WORKS 各自獨立）----

    @Query(
        """
        DELETE FROM message_records
        WHERE id IN (
            SELECT id FROM message_records
            WHERE source = :source AND isGroupChat = :isGroupChat
            ORDER BY timestamp DESC, id DESC
            LIMIT -1 OFFSET :maxCount
        )
        """,
    )
    suspend fun trimCategoryToMaxCount(
        maxCount: Int,
        source: AppSource,
        isGroupChat: Boolean,
    ): Int

    @Query(
        """
        SELECT attachmentPath FROM message_records
        WHERE source = :source AND isGroupChat = :isGroupChat
          AND attachmentPath IS NOT NULL
          AND id NOT IN (
              SELECT id FROM message_records
              WHERE source = :source AND isGroupChat = :isGroupChat
              ORDER BY timestamp DESC, id DESC
              LIMIT :maxCount
          )
        """,
    )
    suspend fun getAttachmentPathsBeyondCategoryLimit(
        maxCount: Int,
        source: AppSource,
        isGroupChat: Boolean,
    ): List<String>

    @Query(
        """
        DELETE FROM message_records
        WHERE id IN (
            SELECT id FROM message_records
            WHERE source = :source
            ORDER BY timestamp DESC, id DESC
            LIMIT -1 OFFSET :maxCount
        )
        """,
    )
    suspend fun trimSourceToMaxCount(maxCount: Int, source: AppSource): Int

    @Query(
        """
        SELECT attachmentPath FROM message_records
        WHERE source = :source AND attachmentPath IS NOT NULL
          AND id NOT IN (
              SELECT id FROM message_records
              WHERE source = :source
              ORDER BY timestamp DESC, id DESC
              LIMIT :maxCount
          )
        """,
    )
    suspend fun getAttachmentPathsBeyondSourceLimit(
        maxCount: Int,
        source: AppSource,
    ): List<String>

    // ---- 單一對話的則數上限 ----

    @Query("SELECT DISTINCT conversationKey FROM message_records")
    suspend fun getDistinctConversationKeys(): List<String>

    @Query("SELECT DISTINCT conversationKey, source, isGroupChat FROM message_records")
    suspend fun getConversationMetas(): List<ConversationMeta>

    @Query(
        "SELECT DISTINCT conversationKey, source, isGroupChat FROM message_records " +
            "WHERE conversationKey = :conversationKey LIMIT 1",
    )
    suspend fun getConversationMeta(conversationKey: String): ConversationMeta?

    @Query(
        """
        DELETE FROM message_records
        WHERE conversationKey = :conversationKey
          AND id NOT IN (
              SELECT id FROM message_records
              WHERE conversationKey = :conversationKey
              ORDER BY timestamp DESC, id DESC
              LIMIT :maxCount
          )
        """,
    )
    suspend fun trimConversationToMaxCount(conversationKey: String, maxCount: Int): Int

    @Query(
        """
        SELECT attachmentPath FROM message_records
        WHERE conversationKey = :conversationKey
          AND attachmentPath IS NOT NULL
          AND id NOT IN (
              SELECT id FROM message_records
              WHERE conversationKey = :conversationKey
              ORDER BY timestamp DESC, id DESC
              LIMIT :maxCount
          )
        """,
    )
    suspend fun getAttachmentPathsBeyondConversationLimit(
        conversationKey: String,
        maxCount: Int,
    ): List<String>

    // ---- 單一對話的時間淘汰 ----

    @Query("DELETE FROM message_records WHERE conversationKey = :conversationKey AND timestamp < :cutoffTimestamp")
    suspend fun deleteConversationOlderThan(conversationKey: String, cutoffTimestamp: Long): Int

    @Query(
        "SELECT attachmentPath FROM message_records " +
            "WHERE conversationKey = :conversationKey AND timestamp < :cutoffTimestamp " +
            "AND attachmentPath IS NOT NULL",
    )
    suspend fun getAttachmentPathsOlderThanInConversation(
        conversationKey: String,
        cutoffTimestamp: Long,
    ): List<String>

    @Query("DELETE FROM message_records")
    suspend fun deleteAll()

    companion object {
        const val MAX_RETAINED_MESSAGES = 300
    }
}

/** 對話的來源與是否為群組（供保留上限判斷分類）。 */
data class ConversationMeta(
    val conversationKey: String,
    val source: AppSource,
    val isGroupChat: Boolean,
)
