package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * 精簡版拉桿（Slider）。
 *
 * 與「隱私與設定」頁面的 `LinearProgressIndicator` 視覺一致：
 * 軌道為 **8dp 圓角橫條**、thumb 為 14dp 圓點，
 * 但保留完整拖曳手勢與足夠的觸控目標（整體 32dp）。
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val colors = SliderDefaults.colors()
    val trackHeight = 8.dp
    val thumbSize = 14.dp

    Slider(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .height(32.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        colors = colors,
        track = { state ->
            val span = state.valueRange.endInclusive - state.valueRange.start
            val fraction = if (span > 0f) {
                ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
            } else {
                0f
            }
            val activeColor = if (enabled) {
                colors.activeTrackColor
            } else {
                colors.disabledActiveTrackColor
            }
            val inactiveColor = if (enabled) {
                colors.inactiveTrackColor
            } else {
                colors.disabledInactiveTrackColor
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight),
            ) {
                val y = size.height / 2f
                val stroke = trackHeight.toPx()
                drawLine(
                    color = inactiveColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                if (fraction > 0f) {
                    drawLine(
                        color = activeColor,
                        start = Offset(0f, y),
                        end = Offset(size.width * fraction, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        },
        thumb = {
            val thumbColor = if (enabled) colors.thumbColor else colors.disabledThumbColor
            Canvas(modifier = Modifier.size(thumbSize)) {
                drawCircle(
                    color = thumbColor,
                    radius = size.minDimension / 2f,
                )
            }
        },
    )
}
