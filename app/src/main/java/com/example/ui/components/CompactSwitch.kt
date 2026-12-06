package com.example.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * 縮小版切換開關。
 *
 * Material 3 的 `Switch` 尺寸固定（52×32dp），在資訊密度較高的版面
 * （例如聊天記錄頂欄的「增強」開關、個別聊天控制的清單列）會佔用過多空間。
 *
 * 這裡以 [graphicsLayer] 對整個開關做等比縮放，保留原有的動畫與無障礙語意，
 * 但視覺尺寸變小，並同步調整版面佔位尺寸避免留下空白。
 *
 * @param scale 縮放比例（1.0 為原始尺寸；0.78 約為 41×25dp）
 */
@Composable
fun CompactSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    scale: Float = 0.78f,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(),
        modifier = modifier
            // 以圖層縮放取得較小的視覺尺寸
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            // 同步調整版面佔位，避免縮放後留下空白
            .size((52 * scale).dp, (32 * scale).dp)
            .then(
                if (testTag != null) {
                    Modifier.testTag(testTag)
                } else {
                    Modifier
                },
            ),
    )
}
