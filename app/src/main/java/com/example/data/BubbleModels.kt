package com.example.data

enum class SwipeDirection(
    val label: String,
    val arrow: String,
) {
    UP("上滑", "↑"),
    DOWN("下滑", "↓"),
    LEFT("左滑", "←"),
    RIGHT("右滑", "→"),
}

enum class BubbleSwipeAction(
    val label: String,
    val description: String,
) {
    CLOSE_BUBBLE("關閉小氣泡", "關閉此懸浮氣泡通知"),
    OPEN_CHAT("進入聊天室", "直接開啟LINE傳送者的對話"),
    OPEN_PREVIEW_APP("開啟預覽頁", "在 LINE 訊息預覽中查看完整對話"),
    MARK_READ_AND_DISMISS("標記已讀並關閉", "將對話標記為已讀並關閉氣泡"),
    TOGGLE_MESSAGE_PREVIEW("顯示／隱藏訊息", "切換氣泡旁的訊息內容顯示"),
    NONE("無動作", "不觸發任何動作");

    companion object {
        fun fromName(name: String?, fallback: BubbleSwipeAction): BubbleSwipeAction =
            entries.firstOrNull { it.name == name } ?: fallback
    }
}

data class BubblePreferences(
    val bubbleEnabled: Boolean = true,
    val showMessageContent: Boolean = true,
    val messageAutoHideSeconds: Int = 0,
    val bubbleSizeDp: Int = 60,
    val bubbleOpacityPercent: Int = 95,
    val fadeAfterSeconds: Int = 4,
    val fadedOpacityPercent: Int = 35,
    val edgeDockEnabled: Boolean = true,
    val edgeDockIdleSeconds: Int = 6,
    val dockedOpacityPercent: Int = 75,
    val dockedSizeDp: Int = 48,
    val autoHideSeconds: Int = 0,
    val separateBubblesPerSender: Boolean = true,
    val tapAction: BubbleSwipeAction = BubbleSwipeAction.OPEN_CHAT,
    val swipeUpAction: BubbleSwipeAction = BubbleSwipeAction.CLOSE_BUBBLE,
    val swipeDownAction: BubbleSwipeAction = BubbleSwipeAction.OPEN_PREVIEW_APP,
    val swipeLeftAction: BubbleSwipeAction = BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW,
    val swipeRightAction: BubbleSwipeAction = BubbleSwipeAction.MARK_READ_AND_DISMISS,
    val lastPositionXDp: Float? = null,
    val lastPositionYDp: Float? = null,
    /**
     * 裝置切成橫屏時是否仍顯示懸浮氣泡。
     *
     * true = 橫屏時不顯示（預設，避免橫屏時氣泡遮住畫面）。
     */
    val hideInLandscape: Boolean = true,
    /**
     * 不顯示氣泡的來源 App 套件名稱集合。
     *
     * 使用者可在設定中挑選特定 App（例如影片播放、遊戲），在這些 App
     * 前景時不顯示懸浮氣泡。
     */
    val excludedPackages: Set<String> = emptySet(),
    /**
     * 從通知欄移除訊息時，是否一併移除對應的懸浮氣泡。
     *
     * true = 通知被滑掉後氣泡也消失（預設，符合直覺）。
     */
    val dismissBubbleWhenNotificationRemoved: Boolean = true,
    /**
     * 氣泡中最多顯示幾則最近未讀訊息。
     *
     * 可設定 1～[MAX_RECENT_MESSAGE_COUNT] 則，預設 3 則。
     */
    val recentMessageCount: Int = DEFAULT_RECENT_MESSAGE_COUNT,
) {
    fun actionFor(direction: SwipeDirection): BubbleSwipeAction = when (direction) {
        SwipeDirection.UP -> swipeUpAction
        SwipeDirection.DOWN -> swipeDownAction
        SwipeDirection.LEFT -> swipeLeftAction
        SwipeDirection.RIGHT -> swipeRightAction
    }

    companion object {
        const val MAX_TIMER_SECONDS = 3600
        const val DEFAULT_RECENT_MESSAGE_COUNT = 3
        const val MIN_RECENT_MESSAGE_COUNT = 1
        const val MAX_RECENT_MESSAGE_COUNT = 10

        fun splitHms(totalSeconds: Int): Triple<Int, Int, Int> {
            val clamped = totalSeconds.coerceIn(0, MAX_TIMER_SECONDS)
            val h = clamped / 3600
            val m = (clamped % 3600) / 60
            val s = clamped % 60
            return Triple(h, m, s)
        }

        fun combineHms(hours: Int, minutes: Int, seconds: Int): Int {
            val total = hours.coerceAtLeast(0) * 3600 +
                minutes.coerceAtLeast(0) * 60 +
                seconds.coerceAtLeast(0)
            return total.coerceIn(0, MAX_TIMER_SECONDS)
        }

        fun formatDurationLabel(totalSeconds: Int, neverLabel: String = "永不"): String {
            val clamped = totalSeconds.coerceIn(0, MAX_TIMER_SECONDS)
            if (clamped == 0) return neverLabel
            val (h, m, s) = splitHms(clamped)
            return buildString {
                if (h > 0) append("$h 小時")
                if (m > 0) {
                    if (isNotEmpty()) append(" ")
                    append("$m 分")
                }
                if (s > 0) {
                    if (isNotEmpty()) append(" ")
                    append("$s 秒")
                }
            }
        }
    }
}
