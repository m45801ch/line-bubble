package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * 截圖選取框。
 *
 * 覆蓋在訊息列表上方，讓使用者拖曳出要擷取的區域：
 * - 拖曳框內 → 移動整個選取框
 * - 拖曳四角 → 改變選取框大小
 *
 * 完成後透過 [onConfirm] 回傳選取框（座標為此覆蓋層的本地座標，單位 px）。
 */
@Composable
fun ScreenshotSelectionOverlay(
    initialRect: Rect,
    onCancel: () -> Unit,
    onConfirm: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    var rect by remember { mutableStateOf(initialRect) }
    // 目前拖曳中的把手：0=左上 1=右上 2=左下 3=右下 4=框內移動
    var dragMode by remember { mutableStateOf(-1) }

    val handleTouchRadius = 44f
    val minSize = 120f

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("screenshot_selection_canvas")
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val corners = listOf(
                                rect.topLeft,
                                Offset(rect.right, rect.top),
                                Offset(rect.left, rect.bottom),
                                rect.bottomRight,
                            )
                            val idx = corners.indexOfFirst { c ->
                                (c - start).getDistance() <= handleTouchRadius
                            }
                            dragMode = when {
                                idx >= 0 -> idx
                                rect.contains(start) -> 4
                                else -> -1
                            }
                        },
                        onDragEnd = { dragMode = -1 },
                        onDragCancel = { dragMode = -1 },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val dx = dragAmount.x
                            val dy = dragAmount.y
                            rect = when (dragMode) {
                                0 -> Rect(
                                    (rect.left + dx).coerceAtMost(rect.right - minSize),
                                    (rect.top + dy).coerceAtMost(rect.bottom - minSize),
                                    rect.right,
                                    rect.bottom,
                                )
                                1 -> Rect(
                                    rect.left,
                                    (rect.top + dy).coerceAtMost(rect.bottom - minSize),
                                    (rect.right + dx).coerceAtLeast(rect.left + minSize),
                                    rect.bottom,
                                )
                                2 -> Rect(
                                    (rect.left + dx).coerceAtMost(rect.right - minSize),
                                    rect.top,
                                    rect.right,
                                    (rect.bottom + dy).coerceAtLeast(rect.top + minSize),
                                )
                                3 -> Rect(
                                    rect.left,
                                    rect.top,
                                    (rect.right + dx).coerceAtLeast(rect.left + minSize),
                                    (rect.bottom + dy).coerceAtLeast(rect.top + minSize),
                                )
                                4 -> rect.translate(dx, dy)
                                else -> rect
                            }
                        },
                    )
                },
        ) {
            // 遮罩：只把選取框以外的地方變暗
            val scrim = Color.Black.copy(alpha = 0.55f)
            drawRect(scrim, size = Size(size.width, rect.top))
            drawRect(
                scrim,
                topLeft = Offset(0f, rect.bottom),
                size = Size(size.width, (size.height - rect.bottom).coerceAtLeast(0f)),
            )
            drawRect(
                scrim,
                topLeft = Offset(0f, rect.top),
                size = Size(rect.left.coerceAtLeast(0f), rect.height),
            )
            drawRect(
                scrim,
                topLeft = Offset(rect.right, rect.top),
                size = Size((size.width - rect.right).coerceAtLeast(0f), rect.height),
            )

            // 選取框邊線
            drawRect(
                color = Color.White,
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = 2.5f * density),
            )

            // 四角把手
            val handleR = 9f * density
            listOf(
                rect.topLeft,
                Offset(rect.right, rect.top),
                Offset(rect.left, rect.bottom),
                rect.bottomRight,
            ).forEach { corner ->
                drawCircle(Color.White, radius = handleR, center = corner)
                drawCircle(
                    Color(0xFF0F766E),
                    radius = handleR * 0.55f,
                    center = corner,
                )
            }
        }

        // 操作列
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp)
                .background(
                    Color.Black.copy(alpha = 0.72f),
                    RoundedCornerShape(999.dp),
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("screenshot_cancel"),
            ) {
                Text("取消", color = Color.White)
            }
            Button(
                onClick = { onConfirm(rect) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0F766E),
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .size(width = 96.dp, height = 40.dp)
                    .testTag("screenshot_confirm"),
            ) {
                Text("儲存")
            }
        }
    }
}
