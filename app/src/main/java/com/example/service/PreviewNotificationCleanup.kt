package com.example.service

import com.example.data.AppSource

/**
 * 判斷「來源通知被移除」時，是否應一併清除本 App 的預覽通知。
 *
 * 使用情境：使用者收到訊息後點擊通知進入 LINE／LINE WORKS，
 * 來源通知會被系統移除；此時本 App 在通知列留下的預覽通知也應該一起消失，
 * 避免留下已經讀取過的殘影。
 *
 * 但「替換原始通知」模式是由本 App 主動取消來源通知，這種情況必須排除，
 * 否則會把自己剛建立的預覽通知誤刪。
 */
object PreviewNotificationCleanupPolicy {

    /**
     * @param removedPackageName 被移除的通知所屬套件
     * @param signatureConversationKey 該通知先前對應的對話鍵（null 表示不是我們追蹤的通知，例如群組摘要）
     * @param wasSelfCancelled 是否由本 App 主動取消
     * @return true 表示應清除對應的預覽通知
     */
    fun shouldClearPreview(
        removedPackageName: String?,
        signatureConversationKey: String?,
        wasSelfCancelled: Boolean,
    ): Boolean {
        if (wasSelfCancelled) return false
        if (signatureConversationKey.isNullOrBlank()) return false
        val source = removedPackageName?.let { AppSource.fromPackageName(it) } ?: return false
        return source == AppSource.LINE || source == AppSource.LINE_WORKS
    }
}
