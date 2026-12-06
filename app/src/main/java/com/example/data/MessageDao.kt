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

    @Query("DELETE FROM message_records WHERE timestamp < :cutoffTimestamp")
    suspend fun deleteOlderThan(cutoffTimestamp: Long): Int

    @Query("DELETE FROM message_records")
    suspend fun deleteAll()

    companion object {
        const val MAX_RETAINED_MESSAGES = 300
    }
}
