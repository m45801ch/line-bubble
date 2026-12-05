package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

@Entity(
    tableName = "message_records",
    indices = [
        Index(value = ["conversationKey"]),
        Index(value = ["timestamp"]),
    ],
)
data class MessageRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationKey: String,
    val source: AppSource,
    val senderName: String,
    val subSender: String? = null,
    val messageText: String,
    val packageName: String,
    val timestamp: Long,
    val isRead: Boolean = false,
    val isGroupChat: Boolean = false,
)

class AppSourceConverter {
    @TypeConverter
    fun fromAppSource(source: AppSource): String = source.name

    @TypeConverter
    fun toAppSource(value: String): AppSource =
        AppSource.entries.firstOrNull { it.name == value } ?: AppSource.LINE
}
