package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_controls")
data class ChatControlEntity(
    @PrimaryKey val conversationKey: String,
    val senderName: String,
    val source: AppSource,
    val isGroupChat: Boolean = false,
    val enhancedNotificationEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
)
