package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class AttachmentKind {
    PHOTO,
    STICKER,
}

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
    val attachmentPath: String? = null,
    val attachmentHash: String? = null,
    val attachmentMimeType: String? = null,
    val attachmentKind: AttachmentKind? = null,
    val attachmentWidth: Int = 0,
    val attachmentHeight: Int = 0,
)

class AppSourceConverter {
    @TypeConverter
    fun fromAppSource(source: AppSource): String = source.name

    @TypeConverter
    fun toAppSource(value: String): AppSource =
        AppSource.entries.firstOrNull { it.name == value } ?: AppSource.LINE
}

class AttachmentKindConverter {
    @TypeConverter
    fun fromAttachmentKind(kind: AttachmentKind?): String? = kind?.name

    @TypeConverter
    fun toAttachmentKind(value: String?): AttachmentKind? =
        value?.let { name -> AttachmentKind.entries.firstOrNull { it.name == name } }
}
