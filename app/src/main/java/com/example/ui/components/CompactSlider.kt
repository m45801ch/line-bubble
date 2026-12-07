package com.example.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * 精簡版拉桿（Slider）。
 *
 * Material 3 的 `Slider` 預設高度較高（觸控目標與軌道合計約 48dp），
 * 在設定頁連續排列時會佔用過多垂直空間。這裡縮小軌道與滑塊的視覺尺寸，
 * 但仍保留足夠的觸控目標（整體高度 32dp）與原本的語意與顏色。
 *
 * @param height 整體高度（dp）
 */
@Composable
fun CompactSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        colors = SliderDefaults.colors(),
        modifier = modifier
            // 縮小拉桿高度，讓連續的設定項目更精簡
            .height(32.dp)
            .then(
                if (testTag != null) {
                    Modifier.testTag(testTag)
                } else {
                    Modifier
                },
            ),
    )
}
