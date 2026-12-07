package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 長按訊息後顯示的操作卡片。
 *
 * 以「圖示＋文字」的方格排列，外觀參考 LINE 的訊息操作面板：
 * 深色圓角卡片（淺色主題用深色、深色主題用淺色，透過
 * [MaterialTheme.colorScheme.inverseSurface] 自動對比），
 * 各項目等寬排列。
 */
@Composable
fun MessageActionsCard(
    onCopy: () -> Unit,
    onScreenshot: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = MaterialTheme.colorScheme.inverseSurface
    val content = MaterialTheme.colorScheme.inverseOnSurface

    Surface(
        modifier = modifier
            .widthIn(max = 420.dp)
            .testTag("message_actions_card"),
        shape = RoundedCornerShape(22.dp),
        color = container,
        shadowElevation = 10.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Top,
        ) {
            MessageActionItem(
                icon = Icons.Rounded.ContentCopy,
                label = "複製",
                tint = content,
                testTag = "message_action_copy",
                onClick = onCopy,
            )
            MessageActionItem(
                icon = Icons.Rounded.CropFree,
                label = "截圖",
                tint = content,
                testTag = "message_action_screenshot",
                onClick = onScreenshot,
            )
            MessageActionItem(
                icon = Icons.Rounded.Share,
                label = "分享",
                tint = content,
                testTag = "message_action_share",
                onClick = onShare,
            )
            MessageActionItem(
                icon = Icons.Rounded.Delete,
                label = "刪除",
                tint = Color(0xFFFF8A80),
                testTag = "message_action_delete",
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun MessageActionItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .widthIn(min = 68.dp)
            .background(Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier
                .size(30.dp)
                .height(30.dp),
        )
        Text(
            text = label,
            color = tint,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}
