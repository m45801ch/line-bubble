package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class ChatSoundMode {
    FOLLOW_GLOBAL,
    SILENT,
    CUSTOM;

    companion object {
        fun fromName(name: String?): ChatSoundMode =
            entries.firstOrNull { it.name == name } ?: FOLLOW_GLOBAL
    }
}

class ChatSoundModeConverter {
    @TypeConverter
    fun fromChatSoundMode(mode: ChatSoundMode): String = mode.name

    @TypeConverter
    fun toChatSoundMode(value: String?): ChatSoundMode = ChatSoundMode.fromName(value)
}

@Entity(tableName = "chat_controls")
data class ChatControlEntity(
    @PrimaryKey val conversationKey: String,
    val senderName: String,
    val source: AppSource,
    val isGroupChat: Boolean = false,
    val enhancedNotificationEnabled: Boolean = true,
    /**
     * 此對話專屬的保留時長（小時）。
     *
     * -1 表示跟隨分類／全域設定；0 表示此對話「不限時間」；>0 則覆寫。
     */
    val retentionHours: Int = -1,
    /**
     * 此對話專屬的訊息則數上限。
     *
     * -1 表示跟隨分類／全域設定；≥0 則覆寫該對話的保留則數。
     */
    val maxRetainedMessages: Int = -1,
    /** 此對話的提示音模式：跟隨全域、靜音或自訂提示音。 */
    val soundMode: ChatSoundMode = ChatSoundMode.FOLLOW_GLOBAL,
    /** 自訂提示音 URI（只在 soundMode = CUSTOM 時使用）。 */
    val customSoundUri: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)
