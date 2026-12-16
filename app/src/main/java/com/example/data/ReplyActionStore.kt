package com.example.data

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ClipData
import android.content.Context
import android.content.Intent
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
 * @property resultKey     該 RemoteInput 的結果鍵（回覆文字需以此為 key 放入 Bundle）
 */
data class ReplySendResult(
    val success: Boolean,
    val message: String,
)

data class ReplyAction(
    val replyIntent: PendingIntent,
    val label: String,
    val sourcePackage: String,
    val resultKey: String,
    /**
     * 送出回覆時使用的 Context。
     *
     * [PendingIntent.send] 需要非 null 的 Context 才能運作，部分裝置在 context
     * 為 null 時會於內部取用而拋出 NullPointerException。
     */
    val appContext: Context? = null,
) {
    /**
     * 使用指定的文字送出回覆。
     *
     * 依 AOSP `RemoteInput.addResultsToIntent()` 的規範，回覆文字必須：
     * 1. 以該 RemoteInput 的 `resultKey` 為 key 放入 Bundle。
     * 2. 把 Bundle 放進 `EXTRA_RESULTS_DATA`。
     * 3. 透過 `ClipData`（label 為 `android.remoteinput.results`）包裝後傳給 PendingIntent。
     *
     * 直接用 `putExtra` 帶入自訂 key 是無效的，來源 App 收不到回覆文字。
     */
    fun sendReply(text: String): Boolean = sendReplyWithResult(text).success

    /**
     * 送出回覆並回傳結果，供介面顯示「是否送出成功」。
     *
     * 無法直接確認 LINE 內部是否已寫入聊天室，但可確認回覆 PendingIntent
     * 是否成功交給來源 App，以及失敗的具體原因。
     */
    fun sendReplyWithResult(text: String): ReplySendResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return ReplySendResult(false, "送出失敗：回覆內容是空的")
        }
        val context = appContext
        if (context == null) {
            return ReplySendResult(false, "送出失敗：無法取得應用程式 Context")
        }

        return try {
            val results = android.os.Bundle().apply {
                putCharSequence(resultKey, trimmed)
            }
            val clipDataIntent = Intent().apply {
                putExtra(RemoteInput.EXTRA_RESULTS_DATA, results)
            }
            val fillInIntent = Intent().apply {
                clipData = ClipData.newIntent(RemoteInput.RESULTS_CLIP_LABEL, clipDataIntent)
            }
            replyIntent.send(context, 0, fillInIntent)
            ReplySendResult(true, "回覆已送出")
        } catch (_: SecurityException) {
            ReplySendResult(false, "送出失敗：沒有回覆權限")
        } catch (_: PendingIntent.CanceledException) {
            ReplySendResult(false, "送出失敗：回覆動作已失效，請等新通知再試")
        } catch (_: RuntimeException) {
            ReplySendResult(false, "送出失敗：系統發生錯誤")
        }
    }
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
