package com.example.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * 組出懸浮氣泡中顯示的訊息文字。
 *
 * 群組訊息會在最前面加上「發送者名稱：」前綴，並以橘色＋粗體標示，
 * 與後方訊息內容的一般深色文字形成明顯區隔，讓使用者一眼分辨
 * 「誰說的」與「說了什麼」。
 *
 * 個人聊天（[subSender] 為 null 或空白）則只顯示訊息內容本身。
 *
 * @param subSender 群組訊息的發送成員名稱（個人聊天為 null）
 * @param message 訊息內容
 * @param senderNameColor 發送者名稱的顏色（橘色，依主題深淺而不同）
 */
fun buildBubbleMessageText(
    subSender: String?,
    message: String,
    senderNameColor: Color,
): AnnotatedString = buildAnnotatedString {
    val sub = subSender?.trim()?.takeIf { it.isNotEmpty() }
    if (sub != null) {
        withStyle(SpanStyle(color = senderNameColor, fontWeight = FontWeight.Bold)) {
            append("$sub：")
        }
    }
    append(message)
}
