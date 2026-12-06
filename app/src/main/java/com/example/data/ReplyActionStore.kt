package com.example.data

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap

/**
 * 從來源 App 通知中擷取的「直接回覆」動作。
 *
 * Android 11 (API 30) 起的通知可直接內嵌回覆輸入框，使用者不必切回來源 App
 * 就能在通知列直接回覆。LINE / LINE WORKS 在部分通知中會提供這個
 * [RemoteInput] 回覆動作，本 App 將它保存下來，讓使用者能在預覽畫面中
 * 直接輸入並送出回覆。
 *
 * @property replyIntent 觸發回覆的 PendingIntent（送出時需帶入文字）
 * @property label        按鈕上顯示的文字（例如「回覆」）
 * @property sourcePackage 來源 App 套件名稱
 */
data class ReplyAction(
    val replyIntent: PendingIntent,
    val label: String,
    val sourcePackage: String,
) {
    /**
     * 使用指定的文字送出回覆。
     *
     * [RemoteInput] 的回覆流程是：先以 [Intent.putExtra] 放入
     * `android.content.extra.INPUT_REMOTE_INPUT`（內含使用者輸入的文字），
     * 再把 PendingIntent 送出去。
     */
    fun sendReply(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false

        return try {
            val fillInIntent = Intent().apply {
                putExtra(RemoteInputKeys.EXTRA_TEXT, trimmed)
            }
            replyIntent.send(null, 0, fillInIntent)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: PendingIntent.CanceledException) {
            false
        }
    }

    companion object {
        /**
         * 建立回覆動作所需的 PendingIntent 備份 Intent。
         *
         * 由通知監聽服務在收到通知時建立，並在需要時透過
         * [PendingIntent.send] 填入文字後送出。
         */
        fun buildFillInIntent(): Intent = Intent().apply {
            putExtra(RemoteInputKeys.EXTRA_TEXT, "")
        }
    }
}

/**
 * [android.app.RemoteInput] 相關的 key 常數。
 */
object RemoteInputKeys {
    /** 使用者在通知列回覆輸入框中輸入的文字。 */
    const val EXTRA_TEXT = "android.content.extra.INPUT_REMOTE_INPUT"

    /** 部分來源 App 會在回覆時帶入的來源 key。 */
    const val EXTRA_SOURCE = "android.content.extra.INPUT_REMOTE_INPUT_SOURCE"
}

/**
 * 以對話鍵保存回覆動作，讓預覽畫面可以查詢「這個對話能不能直接回覆」。
 */
class ReplyActionStore {

    private val actions = ConcurrentHashMap<String, ReplyAction>()

    fun put(conversationKey: String, action: ReplyAction?) {
        if (action == null) {
            actions.remove(conversationKey)
        } else {
            actions[conversationKey] = action
        }
    }

    fun get(conversationKey: String): ReplyAction? = actions[conversationKey]

    fun remove(conversationKey: String) {
        actions.remove(conversationKey)
    }

    fun clear() {
        actions.clear()
    }
}
