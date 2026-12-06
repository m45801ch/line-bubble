package com.example.ui.components

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow

/**
 * 聊天訊息中的 http／https 連結偵測。
 *
 * 設計重點：
 * - 只認 `http`／`https` 開頭，避免把一般文字（例如 `ftp://` 或 `abc:def`）誤判成連結。
 * - 結尾的標點符號（句點、逗號、驚嘆號、問號、右括號等）不納入連結本體，
 *   避免點擊時帶著多餘字元打開錯誤網址。
 * - 支援括號配對的 URL（Wikipedia 常見寫法），只有在成對閉合時才把右括號納入連結。
 * - 只吃 ASCII 字元，避免把後續的中文敘述誤判成連結的一部分。
 */
object MessageLinkDetector {

    private val urlRegex = Regex(
        pattern = "(?i)\\b(?:https?)://[^\\s<>\\[\\]\"'\\u2E80-\\uFFEF]+",
    )

    /**
     * 找出文字中所有連結的範圍，回傳 [start, endExclusive) 配對。
     */
    fun findLinkRanges(text: String): List<IntRange> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<IntRange>()
        urlRegex.findAll(text).forEach { match ->
            val start = match.range.first
            var end = match.range.last + 1

            // 1) 剔除尾端的一般標點符號（句點、逗號、驚嘆號、中文句號等）。
            var index = end - 1
            while (index > start) {
                val char = text[index]
                if (char == ')' || char !in TRAILING_PUNCTUATION) break
                index--
                end = index + 1
            }

            // 2) 處理尾端右括號：以整段候選 URL 的括號深度判斷是否真的多出一個 ')'。
            //    depth > 0 代表 URL 內仍有未配對的 '('，該 ')' 必須保留；
            //    depth < 0 代表多出一個未配對的 ')'，應剔除直到 depth 回到 0。
            var depth = 0
            for (i in start until end) {
                when (text[i]) {
                    '(' -> depth++
                    ')' -> depth--
                }
            }
            while (end > start && text[end - 1] == ')' && depth < 0) {
                end--
                depth++
            }

            if (end > start) {
                result += start until end
            }
        }
        return result
    }

    private const val TRAILING_PUNCTUATION = ".,;:!?、，。；：！？】【》」』…～~"

    /**
     * 把文字轉為帶有連結標記與底線的 [AnnotatedString]。
     *
     * 連結使用 [LinkAnnotation.Url]，讓 Compose 的文字層能直接開啟瀏覽器。
     */
    fun buildAnnotatedText(
        text: String,
        linkColor: Color,
    ): AnnotatedString {
        val ranges = findLinkRanges(text)
        if (ranges.isEmpty()) return AnnotatedString(text)

        return buildAnnotatedString {
            append(text)
            ranges.forEach { range ->
                val url = text.substring(range.first, range.last + 1)
                addStyle(
                    style = SpanStyle(
                        color = linkColor,
                        textDecoration = TextDecoration.Underline,
                        // 加粗底線讓連結在氣泡中更容易被辨識（避免與底色太接近時看不清楚）
                        fontWeight = FontWeight.SemiBold,
                    ),
                    start = range.first,
                    end = range.last + 1,
                )
                addLink(
                    LinkAnnotation.Url(url),
                    range.first,
                    range.last + 1,
                )
            }
        }
    }

    /**
     * 嘗試以瀏覽器開啟指定連結。回傳是否成功開啟。
     *
     * 重要：必須使用 [Intent.FLAG_ACTIVITY_NEW_TASK] 讓瀏覽器在獨立 task 中開啟，
     * 否則在 Android 10+ 的背景啟動限制下，瀏覽器會被開啟後立刻又被還原回
     * 本 App 的 task（使用者看到的就是「開了一秒又跳回來」）。
     */
    fun openLink(context: Context, url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // 讓瀏覽器進入獨立 task，避免回到本 App 的 task stack。
            addFlags(Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /**
     * 嘗試以瀏覽器開啟指定連結，並讓本 App 的 Activity 退到背景。
     *
     * 若在 Activity 中呼叫，會一併把本 Activity 移出 task stack 頂端，
     * 確保瀏覽器畫面不會被本 App 蓋住。
     */
    fun openLinkFromActivity(activity: Activity, url: String): Boolean {
        val opened = openLink(activity, url)
        if (opened) {
            // 讓本 Activity 退到背景，讓瀏覽器停留在前景。
            runCatching { activity.moveTaskToBack(true) }
        }
        return opened
    }
}

/**
 * 渲染聊天訊息文字，其中的 http／https 連結會加上底線並可點擊開啟瀏覽器。
 *
 * 點擊行為分工（避免與氣泡外層的複製手勢互相搶奪）：
 * - 點擊連結 → 開啟瀏覽器。
 * - 點擊非連結文字 → 呼叫 [onCopyText] 複製整則訊息。
 * - 長按文字 → 複製整則訊息。
 *
 * 註：連結開啟由本元件自行處理（而非依賴 Compose 的 LinkAnnotation 自動點擊），
 *     因為同一個氣泡外層還帶有長按複製的點擊處理，兩者同時存在時會互相搶奪事件。
 */
@Composable
fun MessageLinkText(
    text: String,
    color: Color,
    style: TextStyle,
    linkColor: Color,
    onCopyText: () -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val linkRanges = remember(text) { MessageLinkDetector.findLinkRanges(text) }

    val annotated = remember(text, linkColor) {
        MessageLinkDetector.buildAnnotatedText(text = text, linkColor = linkColor)
    }

    var layoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val context = LocalContext.current

    Text(
        text = annotated,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { layoutResult = it },
        modifier = modifier.pointerInput(text) {
            detectTapGestures(
                onLongPress = { onCopyText() },
                onTap = { position ->
                    val layout = layoutResult
                    val offset = layout?.getOffsetForPosition(position)
                    val hit = linkRanges.firstOrNull { range ->
                        offset != null && offset >= range.first && offset <= range.last
                    }
                    if (hit != null) {
                        val url = text.substring(hit.first, hit.last + 1)
                        // 在 Activity 中直接開啟並讓本 App 退到背景，
                        // 避免瀏覽器被本 App 立即蓋回而只停留一秒。
                        val activity = context.findActivity()
                        if (activity != null) {
                            MessageLinkDetector.openLinkFromActivity(activity, url)
                        } else {
                            MessageLinkDetector.openLink(context.applicationContext, url)
                        }
                    } else {
                        onCopyText()
                    }
                },
            )
        },
    )
}

/**
 * 從 Context 找出目前所在的 Activity（若有的話）。
 */
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
