package com.example.ui.components

import android.graphics.Bitmap
import com.example.data.AppSource
import com.example.data.AvatarStore
import com.example.data.MessageRepository

/**
 * 解析群組聊天室中某位成員要顯示的頭像。
 *
 * 依序嘗試：
 * 1. 該群組專屬的成員頭像（來自通知的 Person icon，或使用者手動指派）。
 * 2. 該成員的 1:1 對話頭像（若使用者曾與他有單獨對話）。
 * 3. 都沒有 → 回傳 null，UI 改以姓名首字母顯示。
 *
 * 注意：**不**退回群組圖示，否則群內每位成員都會長得一樣。
 */
fun resolveGroupMemberAvatar(
    avatarBitmaps: Map<String, Bitmap>,
    conversationKey: String,
    source: AppSource,
    memberName: String,
): Bitmap? {
    val name = memberName.trim()
    if (name.isEmpty()) return null
    return avatarBitmaps[AvatarStore.buildMemberAvatarKey(conversationKey, name)]
        ?: avatarBitmaps[MessageRepository.buildConversationKey(source, name)]
}
