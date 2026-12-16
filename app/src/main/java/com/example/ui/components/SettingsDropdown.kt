package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 設定頁通用的下拉選單。
 *
 * 用於讓「單選」類設定（下拉展開後選擇其中一項）比一排 chip
 * 更省空間，也更容易在畫面上辨識目前的選擇。
 *
 * @param options 可選項目
 * @param selectedIndex 目前選中的索引
 * @param onSelect 選取變更時的回呼
 * @param label 目前選取項目的顯示文字
 * @param testTag 供測試定位的識別碼
 */
@Composable
fun <T> SettingsDropdown(
    options: List<T>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    placeholder: String = "請選擇",
    enabled: Boolean = true,
    testTag: String,
) {
    var expanded by remember { mutableStateOf(false) }
    val safeIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val currentLabel = if (options.isEmpty()) placeholder else label(options[safeIndex])

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (enabled) {
                        MaterialTheme.colorScheme.surfaceVariant
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(12.dp),
                )
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SingleLineAutoSizeText(
                text = currentLabel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = "展開選單",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("${testTag}_menu"),
        ) {
            options.forEachIndexed { index, option ->
                val isSelected = index == safeIndex
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label(option),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelect(index)
                    },
                    modifier = Modifier.testTag("${testTag}_option_$index"),
                )
            }
        }
    }
}

/**
 * 強制以單行顯示的文字；寬度不足時自動縮小字體，避免跳行。
 */
@Composable
private fun SingleLineAutoSizeText(
    text: String,
    style: TextStyle,
    fontWeight: FontWeight,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = modifier) {
        val maxWidthPx = constraints.maxWidth
        val fittedStyle = remember(text, maxWidthPx, style, fontWeight) {
            var fontSize = style.fontSize
            val minFontSize = 9.sp
            if (maxWidthPx > 0) {
                var measured = measurer.measure(
                    text = text,
                    style = style.copy(fontWeight = fontWeight),
                    maxLines = 1,
                    softWrap = false,
                )
                while (measured.size.width > maxWidthPx && fontSize > minFontSize) {
                    fontSize = (fontSize.value * 0.92f).coerceAtLeast(minFontSize.value).sp
                    measured = measurer.measure(
                        text = text,
                        style = style.copy(
                            fontSize = fontSize,
                            lineHeight = fontSize * 1.2f,
                            fontWeight = fontWeight,
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
            style.copy(
                fontSize = fontSize,
                lineHeight = fontSize * 1.2f,
                fontWeight = fontWeight,
            )
        }
        Text(
            text = text,
            style = fittedStyle,
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 帶標題與說明的下拉選單設定列。
 */
@Composable
fun <T> SettingsDropdownRow(
    title: String,
    description: String? = null,
    options: List<T>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String,
) {
    androidx.compose.foundation.layout.Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!description.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        SettingsDropdown(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            label = label,
            enabled = enabled,
            testTag = testTag,
        )
    }
}
