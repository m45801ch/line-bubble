package com.example.ui.components

/**
 * 貼邊（Edge Dock）氣泡的幾何計算。
 *
 * 目標效果：氣泡貼齊螢幕邊緣時，**圓形的圓心精確落在螢幕邊界上**，
 * 因此圓形的一半沒入螢幕外、一半留在螢幕內（LINE 的經典貼邊氣泡外觀），
 * 且未貼邊那一側的圓弧不會被容器邊界裁切成直邊。
 *
 * 將計算集中在此處，好處是：
 * 1. App 內即時預覽（Compose）與系統懸浮氣泡（View）共用同一套語意。
 * 2. 可用單元測試直接驗證幾何結果，不需靠實機目視確認。
 */
object EdgeDockGeometry {

    /**
     * 計算貼邊時容器相對於螢幕的 X 偏移。
     *
     * @param containerWidthPx 容器寬度（需完整容納圓形）
     * @param screenWidthPx 螢幕寬度
     * @param dockRight 是否貼在右邊
     * @param circleDiameterPx 圓形直徑
     * @return 容器左緣相對螢幕左緣的偏移（px）
     */
    fun dockedContainerOffsetX(
        containerWidthPx: Int,
        screenWidthPx: Int,
        dockRight: Boolean,
        circleDiameterPx: Int,
    ): Int {
        // 圓形在容器內置中，因此圓心 = 容器中心。
        // 讓圓心落在螢幕邊界上 → 容器中心需在螢幕邊界上。
        val circleRadius = circleDiameterPx / 2
        val circleCenterInContainer = containerWidthPx / 2
        return if (dockRight) {
            // 圓心在螢幕右緣：容器左緣 = 螢幕寬 - 圓心在容器內的位置
            screenWidthPx - circleCenterInContainer
        } else {
            // 圓心在螢幕左緣：容器左緣 = -圓心在容器內的位置
            -circleCenterInContainer
        }.also { _ ->
            // circleRadius 保留供呼叫端推導圓形半徑；此處僅為文件說明保留變數。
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
}
