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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(control: ChatControlEntity)

    @Query("DELETE FROM chat_controls WHERE conversationKey = :conversationKey")
    suspend fun deleteByKey(conversationKey: String)

    @Query("DELETE FROM chat_controls")
    suspend fun deleteAll()
}
