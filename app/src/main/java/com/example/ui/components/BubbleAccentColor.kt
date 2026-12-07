package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.data.AppSource
import com.example.ui.theme.BubbleGroupColor
import com.example.ui.theme.BubbleGroupColorDark
import com.example.ui.theme.BubblePersonalColor
import com.example.ui.theme.BubblePersonalColorDark
import com.example.ui.theme.BubbleWorksColor
import com.example.ui.theme.BubbleWorksColorDark
import androidx.compose.foundation.isSystemInDarkTheme

/**
 * 氣泡外框與右下角來源圓點的顏色。
 *
 * 規則（用來快速區分訊息類型）：
 * - 個人訊息 → LINE 品牌綠
 * - 群組訊息 → 淡紫色
 * - LINE WORKS → 水藍色
 *
 * 同一個顏色同時用於氣泡外框與右下角圓點，讓兩者一致。
 */
object BubbleAccentColor {

    /**
     * 依訊息類型回傳 ARGB Int（供 View 系統懸浮氣泡使用）。
     *
     * @param isGroup 是否為群組訊息
     * @param source 來源 App
     * @param isDark 是否為深色主題
     */
    fun argb(isGroup: Boolean, source: AppSource, isDark: Boolean): Int {
        val color = resolve(isGroup, source, isDark)
        return android.graphics.Color.argb(
            (color.alpha * 255).toInt(),
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt(),
        )
    }

    /** 供 Compose 使用。 */
    @Composable
    fun color(isGroup: Boolean, source: AppSource): Color =
        resolve(isGroup, source, isSystemInDarkTheme())

    /** 供 Android View / 通知列使用（ARGB Int）。 */
    fun argbForNotification(isGroup: Boolean, source: AppSource): Int =
        resolve(isGroup, source, isDark = false).toArgbInt()

    private fun resolve(isGroup: Boolean, source: AppSource, isDark: Boolean): Color =
        when {
            isGroup -> if (isDark) BubbleGroupColorDark else BubbleGroupColor
            source == AppSource.LINE_WORKS -> if (isDark) BubbleWorksColorDark else BubbleWorksColor
            else -> if (isDark) BubblePersonalColorDark else BubblePersonalColor
        }

    private fun Color.toArgbInt(): Int = android.graphics.Color.argb(
        (alpha * 255).toInt(),
        (red * 255).toInt(),
        (green * 255).toInt(),
        (blue * 255).toInt(),
    )
}
