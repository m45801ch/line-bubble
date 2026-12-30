package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatControlDao {
    @Query("SELECT * FROM chat_controls ORDER BY updatedAt DESC")
    fun observeAllControls(): Flow<List<ChatControlEntity>>

    @Query("SELECT * FROM chat_controls WHERE conversationKey = :conversationKey LIMIT 1")
    fun observeControl(conversationKey: String): Flow<ChatControlEntity?>

    @Query("SELECT * FROM chat_controls WHERE conversationKey = :conversationKey LIMIT 1")
    suspend fun getControl(conversationKey: String): ChatControlEntity?

    @Query("SELECT * FROM chat_controls WHERE source = :source AND isGroupChat = 1 ORDER BY updatedAt DESC")
    suspend fun getGroupControlsBySource(source: AppSource): List<ChatControlEntity>

    @Query("SELECT * FROM chat_controls")
    suspend fun getAllControlsOnce(): List<ChatControlEntity>

    /** 設定此對話專屬的則數上限；-1 表示跟隨分類／全域設定。 */
    @Query("UPDATE chat_controls SET maxRetainedMessages = :maxRetainedMessages WHERE conversationKey = :conversationKey")
    suspend fun updateMaxRetainedMessages(conversationKey: String, maxRetainedMessages: Int)

    /** 設定此對話專屬的保留時長；-1 表示跟隨分類／全域設定，0 表示不限時間。 */
    @Query("UPDATE chat_controls SET retentionHours = :retentionHours WHERE conversationKey = :conversationKey")
    suspend fun updateRetentionHours(conversationKey: String, retentionHours: Int)

    /** 設定此對話專屬的提示音模式與自訂提示音 URI。 */
    @Query("UPDATE chat_controls SET soundMode = :soundMode, customSoundUri = :customSoundUri WHERE conversationKey = :conversationKey")
    suspend fun updateSound(conversationKey: String, soundMode: ChatSoundMode, customSoundUri: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(control: ChatControlEntity)

    @Query("DELETE FROM chat_controls WHERE conversationKey = :conversationKey")
    suspend fun deleteByKey(conversationKey: String)

    @Query("DELETE FROM chat_controls")
    suspend fun deleteAll()
}
