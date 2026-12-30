package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RetentionScope
import com.example.ui.MainUiState
import com.example.ui.components.HelpIconButton
import com.example.ui.components.SettingsCard
import com.example.ui.components.SettingsDropdown
import com.example.ui.components.SettingsDropdownRow
import com.example.ui.components.ThreeDotsMenuButton
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle

/**
 * 「隱私」頁：本機儲存與歷史訊息保留規則。
 *
 * 與「設定」頁分開，避免隱私與容量相關設定混在一般設定中。
 */
@Composable
fun PrivacyScreen(
    uiState: MainUiState,
    onOpenLeftMenu: () -> Unit = {},
    onHistoryRetentionChange: (Int) -> Unit,
    onRetentionScopeChange: (RetentionScope, Int) -> Unit,
    onMaxRetainedMessagesChange: (Int) -> Unit,
    onMaxRetainedMessagesScopeChange: (RetentionScope, Int) -> Unit,
    onPurgeExpiredNow: () -> Unit,
    onClearAllHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showCustomRetentionDialog by remember { mutableStateOf(false) }
    // 個別類別（個人／群組／LINE WORKS）自訂時長時，記錄正在編輯的類別
    var customRetentionScope by remember { mutableStateOf<RetentionScope?>(null) }
    // 訊息則數為獨立選項：全域與個別類別各自的自訂則數對話框
    var showCustomMaxDialog by remember { mutableStateOf(false) }
    var customMaxScope by remember { mutableStateOf<RetentionScope?>(null) }

    if (showClearAllDialog) {
        AlertDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = { Text("清除全部本機訊息紀錄？") },
            text = { Text("將刪除手機內保存的所有（${uiState.totalMessageCount} 則）預覽紀錄，並清除通知列的預覽卡片。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        onClearAllHistory()
                    },
                ) {
                    Text("全部清除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    if (showCustomRetentionDialog) {
        RetentionTimeDialog(
            initialHours = uiState.preferences.historyRetentionHours,
            onConfirm = { newHours ->
                showCustomRetentionDialog = false
                onHistoryRetentionChange(newHours)
            },
            onDismiss = { showCustomRetentionDialog = false },
        )
    }

    if (showCustomMaxDialog) {
        MaxMessagesDialog(
            initialMaxMessages = uiState.preferences.maxRetainedMessages,
            onConfirm = { newMax ->
                showCustomMaxDialog = false
                onMaxRetainedMessagesChange(newMax)
            },
            onDismiss = { showCustomMaxDialog = false },
        )
    }

    // 個別類別的自訂保留時長（只修改時長，不動則數）
    val scopeForCustomDialog = customRetentionScope
    if (scopeForCustomDialog != null) {
        val prefs = uiState.preferences
        val currentHours = when (scopeForCustomDialog) {
            RetentionScope.PERSONAL -> prefs.effectivePersonalRetentionHours
            RetentionScope.GROUP -> prefs.effectiveGroupRetentionHours
            RetentionScope.WORKS -> prefs.effectiveWorksRetentionHours
        }.coerceAtLeast(0)
        RetentionTimeDialog(
            initialHours = currentHours,
            onConfirm = { newHours ->
                customRetentionScope = null
                onRetentionScopeChange(scopeForCustomDialog, newHours)
            },
            onDismiss = { customRetentionScope = null },
        )
    }

    // 個別類別的自訂則數上限（只修改則數，不動時長）
    val scopeForCustomMaxDialog = customMaxScope
    if (scopeForCustomMaxDialog != null) {
        val prefs = uiState.preferences
        val currentMax = when (scopeForCustomMaxDialog) {
            RetentionScope.PERSONAL -> prefs.effectivePersonalMaxMessages
            RetentionScope.GROUP -> prefs.effectiveGroupMaxMessages
            RetentionScope.WORKS -> prefs.effectiveWorksMaxMessages
        }
        MaxMessagesDialog(
            initialMaxMessages = currentMax,
            onConfirm = { newMax ->
                customMaxScope = null
                onMaxRetainedMessagesScopeChange(scopeForCustomMaxDialog, newMax)
            },
            onDismiss = { customMaxScope = null },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("privacy_lazy_column"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ThreeDotsMenuButton(
                    masterEnabled = uiState.preferences.masterEnabled,
                    onClick = onOpenLeftMenu,
                )
                Text(
                    text = "隱私",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                HelpIconButton(
                    title = "隱私",
                    description = "純本機運作、無網路權限、不傳輸任何對話資料，所有訊息僅保留於本機端。",
                    testTag = "help_privacy_overview",
                )
            }
        }

        // 隱私與本機容量
        item {
            SettingsCard(title = "隱私與本機容量") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(brand.lineContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = brand.onLineContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "訊息只留在自己的手機",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "訊息只留在自己的手機",
                        description = "本應用未申請網路權限且關閉雲端備份，超過設定的則數上限會自動淘汰最舊紀錄。",
                        testTag = "help_local_only_privacy",
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "本機已儲存訊息",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "${uiState.totalMessageCount} 則",
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LinearProgressIndicator(
                    progress = {
                        if (uiState.maxRetentionCount <= 0) {
                            0f
                        } else {
                            (uiState.totalMessageCount.toFloat() / uiState.maxRetentionCount.toFloat())
                                .coerceIn(0f, 1f)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (uiState.maxRetentionCount <= 0) {
                        "每個對話上限：不限則數"
                    } else {
                        "每個對話上限 ${uiState.maxRetentionCount} 則"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("storage_per_conversation_limit"),
                )

                Spacer(modifier = Modifier.height(12.dp))

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "歷史訊息保留時長",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatRetentionLabel(uiState.preferences.historyRetentionHours),
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    HelpIconButton(
                        title = "歷史訊息保留時長",
                        description = "保留時長與訊息則數是分開的獨立設定。" +
                            if (uiState.preferences.historyRetentionHours <= 0) {
                                "目前為不限時間，會依下方的訊息則數上限淘汰最舊訊息。"
                            } else {
                                "超過保留時長的訊息會自動刪除；時間規則優先，則數上限只在「不限時」時生效。" +
                                    "您也可以點選下方按鈕立即清理。"
                            },
                        testTag = "help_history_retention",
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                // 保留時長改用下拉選單，避免一排 chip 佔用過多版面空間
                val presetHours = listOf(0, 1, 6, 24, 72, 168)
                val isCustomSelected = uiState.preferences.historyRetentionHours !in presetHours
                val retentionOptions: List<RetentionOption> = buildList {
                    presetHours.forEach { hours -> add(RetentionOption.Preset(hours)) }
                    add(RetentionOption.Custom)
                }
                val selectedRetentionIndex = if (isCustomSelected) {
                    retentionOptions.lastIndex
                } else {
                    presetHours.indexOf(uiState.preferences.historyRetentionHours).coerceAtLeast(0)
                }

                SettingsDropdown(
                    options = retentionOptions,
                    selectedIndex = selectedRetentionIndex,
                    onSelect = { index ->
                        when (val option = retentionOptions[index]) {
                            is RetentionOption.Preset -> onHistoryRetentionChange(option.hours)
                            is RetentionOption.Custom -> showCustomRetentionDialog = true
                        }
                    },
                    label = { option ->
                        when (option) {
                            is RetentionOption.Preset -> formatRetentionLabel(option.hours)
                            is RetentionOption.Custom -> if (isCustomSelected) {
                                "自訂：${formatRetentionLabel(uiState.preferences.historyRetentionHours)}"
                            } else {
                                "自訂…"
                            }
                        }
                    },
                    testTag = "retention_dropdown",
                )

                Spacer(modifier = Modifier.height(12.dp))

                // ---- 訊息則數上限（獨立選項，可選不限則數）----
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "訊息則數上限",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatMaxMessagesLabel(uiState.preferences.maxRetainedMessages),
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    HelpIconButton(
                        title = "訊息則數上限",
                        description = "每個對話各自計算。可選「不限則數」不因數量刪除；" +
                            "若上方有設定保留時長，則以時間規則為準。",
                        testTag = "help_max_messages",
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                val maxPresets = listOf(0, 100, 300, 500, 1000, 2000, 5000)
                val globalMaxValue = uiState.preferences.maxRetainedMessages
                val isCustomMax = globalMaxValue !in maxPresets
                val maxOptions = maxPresets + listOf(-2)
                val selectedMaxIndex = if (isCustomMax) maxOptions.lastIndex else maxPresets.indexOf(globalMaxValue)
                SettingsDropdown(
                    options = maxOptions,
                    selectedIndex = selectedMaxIndex,
                    onSelect = { index ->
                        val value = maxOptions[index]
                        if (value == -2) showCustomMaxDialog = true else onMaxRetainedMessagesChange(value)
                    },
                    label = { value ->
                        when {
                            value == -2 -> if (isCustomMax) "自訂：$globalMaxValue 則" else "自訂…"
                            value == 0 -> "不限則數"
                            else -> "$value 則"
                        }
                    },
                    testTag = "max_messages_dropdown",
                )

                Spacer(modifier = Modifier.height(14.dp))

                // ---- 個別類別保留時長與則數（未設定則跟隨「全部」）----
                Text(
                    text = "個別設定",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "保留時長與訊息則數為分開的獨立選項，各自可選「跟隨全部」。" +
                        "有設定保留時長就以時間為準（時間到就刪，不看則數）；" +
                        "保留時長選「不限」時，才依則數上限刪除最舊的訊息。" +
                        "「全部」只會更新預設值，已個別設定的類別不受影響。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                val globalHours = uiState.preferences.historyRetentionHours
                val globalMaxCount = uiState.preferences.maxRetainedMessages
                // -1 = 跟隨全部、-2 = 自訂…，其餘為小時
                val scopeOptions = listOf(-1, 0, 1, 6, 24, 72, 168, -2)
                val scopePresets = listOf(0, 1, 6, 24, 72, 168)
                // -1 = 跟隨全部、0 = 不限則數、-2 = 自訂…，其餘為則數
                val scopeMaxPresets = listOf(0, 100, 300, 500, 1000, 2000, 5000)
                val scopeMaxOptions = listOf(-1) + scopeMaxPresets + listOf(-2)

                listOf(
                    RetentionScopeRow(
                        scope = RetentionScope.PERSONAL,
                        title = "個人（LINE 一對一）",
                        iconRes = R.drawable.ic_category_personal,
                        hours = uiState.preferences.retentionPersonalHours,
                        maxMessages = uiState.preferences.maxRetainedPersonalMessages,
                    ),
                    RetentionScopeRow(
                        scope = RetentionScope.GROUP,
                        title = "群組（LINE 群組）",
                        iconRes = R.drawable.ic_category_group,
                        hours = uiState.preferences.retentionGroupHours,
                        maxMessages = uiState.preferences.maxRetainedGroupMessages,
                    ),
                    RetentionScopeRow(
                        scope = RetentionScope.WORKS,
                        title = "LINE WORKS",
                        iconRes = R.drawable.ic_category_works,
                        hours = uiState.preferences.retentionWorksHours,
                        maxMessages = uiState.preferences.maxRetainedWorksMessages,
                    ),
                ).forEach { row ->
                    val scope = row.scope
                    val hours = row.hours
                    val maxCount = row.maxMessages
                    val selectedIndex = when {
                        hours < 0 -> 0
                        hours in scopePresets -> scopeOptions.indexOf(hours)
                        else -> scopeOptions.lastIndex
                    }
                    // 目前實際生效的規則（未覆寫則跟隨全部）
                    val effectiveMax = maxCount.takeIf { it >= 0 } ?: globalMaxCount
                    val effectiveHours = hours.takeIf { it >= 0 } ?: globalHours
                    // 每個分類各自一張卡片，標題加上對應圖示，方便辨識
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(id = row.iconRes),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            // 1) 保留時長
                            SettingsDropdownRow(
                                title = "保留時長",
                                description = "保留時長生效：${formatRetentionLabel(effectiveHours)}",
                        options = scopeOptions,
                        selectedIndex = selectedIndex,
                        onSelect = { index ->
                            when (val value = scopeOptions[index]) {
                                -1 -> onRetentionScopeChange(scope, -1)
                                -2 -> customRetentionScope = scope
                                else -> onRetentionScopeChange(scope, value)
                            }
                        },
                        label = { value ->
                            when (value) {
                                -1 -> "保留時長：跟隨全部（${formatRetentionLabel(globalHours)}）"
                                -2 -> if (hours >= 0 && hours !in scopePresets) {
                                    "保留時長：自訂（${formatRetentionLabel(hours)}）"
                                } else {
                                    "保留時長：自訂…"
                                }
                                else -> "保留時長：${formatRetentionLabel(value)}"
                            }
                        },
                        testTag = "retention_${scope.name.lowercase()}_dropdown",
                            )
                            // 2) 訊息則數上限（獨立選項）
                            Spacer(modifier = Modifier.height(10.dp))
                            val selectedMaxIndex = when {
                                maxCount < 0 -> 0
                                maxCount in scopeMaxPresets -> scopeMaxOptions.indexOf(maxCount)
                                else -> scopeMaxOptions.lastIndex
                            }
                            SettingsDropdownRow(
                                title = "訊息則數上限",
                                description = "則數生效：${formatMaxMessagesLabel(effectiveMax)}" +
                                    if (effectiveHours > 0) "（目前以保留時長為準）" else "",
                                options = scopeMaxOptions,
                                selectedIndex = selectedMaxIndex,
                                onSelect = { index ->
                                    when (val value = scopeMaxOptions[index]) {
                                        -1 -> onMaxRetainedMessagesScopeChange(scope, -1)
                                        -2 -> customMaxScope = scope
                                        else -> onMaxRetainedMessagesScopeChange(scope, value)
                                    }
                                },
                                label = { value ->
                                    when {
                                        value == -1 -> "跟隨全部（${formatMaxMessagesLabel(globalMaxCount)}）"
                                        value == -2 -> if (maxCount > 0 && maxCount !in scopeMaxPresets) {
                                            "自訂：$maxCount 則"
                                        } else {
                                            "自訂…"
                                        }
                                        value == 0 -> "不限則數"
                                        else -> "$value 則"
                                    }
                                },
                                testTag = "max_retention_${scope.name.lowercase()}_dropdown",
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.preferences.effectivePersonalRetentionHours > 0 ||
                        uiState.preferences.effectiveGroupRetentionHours > 0 ||
                        uiState.preferences.effectiveWorksRetentionHours > 0
                    ) {
                        OutlinedButton(
                            onClick = onPurgeExpiredNow,
                            enabled = uiState.totalMessageCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("purge_expired_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("清理過期訊息", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    OutlinedButton(
                        onClick = { showClearAllDialog = true },
                        enabled = uiState.totalMessageCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("clear_all_history_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("立即刪除歷史訊息", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
