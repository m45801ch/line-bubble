package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * 意見反饋郵件的內容。
 *
 * 使用 ACTION_SENDTO + mailto 交給系統的慣用郵件 App 處理，
 * App 本身不申請 INTERNET 權限、不碰網路。
 */
object FeedbackEmail {

    const val RECIPIENT = "m45801ch@gmail.com"

    /**
     * 建立意見反饋 Intent，預帶收件人、主旨與裝置資訊。
     *
     * 同時用兩種方式帶資料以相容各郵件 App：
     * 1. mailto URI 的 subject/body 參數 → Gmail 讀這個（Gmail 會忽略 Intent extras）
     * 2. Intent extras → Outlook 等其他 App 讀這個
     */
    fun buildIntent(versionName: String, versionCode: Int): Intent {
        val subject = "LINE 訊息預覽 - 意見反饋 (v$versionName)"
        val body = buildBody(versionName, versionCode)
        val mailto = "mailto:$RECIPIENT" +
            "?subject=${Uri.encode(subject)}" +
            "&body=${Uri.encode(body)}"
        return Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse(mailto)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
    }

    /** 預帶的內文：版本號 + 裝置資訊。 */
    fun buildBody(versionName: String, versionCode: Int): String = buildString {
        append("App 版本：$versionName（$versionCode）\n")
        append("Android 版本：${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）\n")
        append("裝置：${Build.MANUFACTURER} ${Build.MODEL}\n\n")
        append("意見與建議：\n")
    }
}
