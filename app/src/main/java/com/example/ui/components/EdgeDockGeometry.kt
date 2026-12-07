package com.example.ui.components

/**
 * 貼邊（Edge Dock）氣泡的幾何計算。
 *
 * 目標效果：氣泡貼齊螢幕邊緣時，**圓形的圓心精確落在螢幕邊界上**，
 * 因此圓形的一半沒入螢幕外、一半留在螢幕內（LINE 的經典貼邊氣泡外觀），
 * 且未貼邊那一側的圓弧不會被容器邊界裁切成直邊。
 *
 * 將計算集中在此處，好處是：
 * 1. App 內即時預覽（Compose）與系統懸浮氣泡（View）共用同一套語意，
 *    確保「即時預覽所見即所得」與真實氣泡完全一致。
 * 2. 可用單元測試直接驗證幾何結果，不需靠實機目視確認。
 */
object EdgeDockGeometry {

    /**
     * 計算貼邊時圓形容器相對於螢幕的 X 偏移。
     *
     * @param containerWidthPx 容器寬度（px）。容器需完整容納圓形，
     *                         圓形繪製於容器中央，因此容器中心即圓心。
     * @param screenWidthPx 螢幕寬度
     * @param dockRight 是否貼在右邊
     * @return 容器左緣相對螢幕左緣的偏移（px）
     *
     * 說明：只要讓「容器中心」落在螢幕邊界上，
     *       圓形圓心也就精確落在螢幕邊界上，圓形的一半沒入螢幕外。
     */
    fun dockedContainerOffsetX(
        containerWidthPx: Int,
        screenWidthPx: Int,
        dockRight: Boolean,
    ): Int {
        val circleCenterInContainer = containerWidthPx / 2
        return if (dockRight) {
            // 圓心在螢幕右緣：容器左緣 = 螢幕寬 - 圓心在容器內的位置
            screenWidthPx - circleCenterInContainer
        } else {
            // 圓心在螢幕左緣：容器左緣 = -圓心在容器內的位置
            -circleCenterInContainer
        }
    }

    /**
     * 計算圓心相對於螢幕邊界的偏移量（用於驗證與除錯）。
     *
     * @return 正值表示圓心在螢幕邊界內側（未沒入一半），0 表示圓心恰在邊界上。
     */
    fun circleCenterOffsetFromEdge(
        containerOffsetXPx: Int,
        containerWidthPx: Int,
        screenWidthPx: Int,
        dockRight: Boolean,
    ): Int {
        val circleCenter = containerOffsetXPx + containerWidthPx / 2
        return if (dockRight) {
            screenWidthPx - circleCenter
        } else {
            circleCenter
        }
    }

    /**
     * 計算多個貼邊氣泡的 Y 位置，確保彼此**不重疊**。
     *
     * 當多個氣泡的目標 Y 相同（或太接近）時，以中線為基準把它們往上／往下錯開，
     * 避免互相覆蓋。做法是標準的「前向推開 + 後向推回」：
     * 1. 依目標 Y 由小到大排序，逐一往下推到不與前一個重疊。
     * 2. 若推到超出底部，再反向由下往上推回，確保都在可用範圍內。
     *
     * @param desiredYsPx 各氣泡期望的 Y（px，順序與回傳值一致）
     * @param sizePx 每個氣泡的直徑（px）
     * @param minY 允許的最小 Y（通常 0）
     * @param maxY 允許的最大 Y（通常是容器高度 - sizePx）
     * @param gapPx 氣泡之間的最小間距（px）
     * @return 調整後不重疊的 Y 清單（順序與輸入相同）
     */
    fun resolveNonOverlappingDockYs(
        desiredYsPx: List<Int>,
        sizePx: Int,
        minY: Int,
        maxY: Int,
        gapPx: Int = 0,
    ): List<Int> {
        if (desiredYsPx.isEmpty()) return emptyList()
        if (desiredYsPx.size == 1) {
            return listOf(desiredYsPx[0].coerceIn(minY, maxY.coerceAtLeast(minY)))
        }

        val safeSize = sizePx.coerceAtLeast(1)
        val step = safeSize + gapPx.coerceAtLeast(0)
        val top = minY
        val bottom = maxY.coerceAtLeast(minY)

        // 依期望 Y 排序處理，記住原始索引以便還原順序
        val order = desiredYsPx.indices.sortedBy { desiredYsPx[it] }
        val result = IntArray(desiredYsPx.size)

        // 1) 由小到大：往下推開
        var cursor = top
        order.forEachIndexed { position, index ->
            val desired = desiredYsPx[index]
            val y = if (position == 0) {
                desired.coerceIn(top, bottom)
            } else {
                maxOf(desired, cursor).coerceIn(top, bottom)
            }
            result[index] = y
            cursor = y + step
        }

        // 2) 由大到小：若超出底部，往上推回
        var limit = bottom
        for (position in order.indices.reversed()) {
            val index = order[position]
            if (result[index] > limit) {
                result[index] = limit
            }
            limit = result[index] - step
        }

        // 3) 最後再夾一次，避免極端情況下（氣泡總高度超過可用空間）跑出邊界
        return result.map { it.coerceIn(top, bottom) }
    }
}
