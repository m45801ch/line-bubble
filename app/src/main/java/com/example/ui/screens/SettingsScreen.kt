package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.example.data.AppSource
import com.example.data.ChatControlEntity
import com.example.data.ReplaceSoundMode
import com.example.service.PreviewNotificationManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.MainUiState
import com.example.ui.components.HelpIconButton
import com.example.ui.components.ThreeDotsMenuButton
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: MainUiState,
    onOpenLeftMenu: () -> Unit = {},
    onToggleCaptureLine: (Boolean) -> Unit,
    onToggleCaptureLineWorks: (Boolean) -> Unit,
    onToggleCaptureGroups: (Boolean) -> Unit,
    onToggleStackedNotification: (Boolean) -> Unit,
    onToggleQuietPreview: (Boolean) -> Unit,
    onToggleKeepOriginalNotification: (Boolean) -> Unit,
    onToggleReplaceOriginalNotification: (Boolean) -> Unit,
    onToggleReplaceWithSound: (Boolean) -> Unit,
    onChangeReplaceSoundMode: (ReplaceSoundMode) -> Unit,
    onPickSystemNotificationSound: () -> Unit,
    onResetSystemNotificationSound: () -> Unit,
    onRefreshCapturedSounds: () -> Unit,
    onPreviewCurrentSound: () -> Unit,
    onHistoryRetentionChange: (Int) -> Unit,
    onPurgeExpiredNow: () -> Unit,
    onToggleChatEnhanced: (ChatControlEntity, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onRequestPostNotification: () -> Unit,
    onTriggerLineTestBurst: () -> Unit,
    onTriggerWorksTestBurst: () -> Unit,
    onClearAllHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val brand = LocalBrandColors.current
    var showClearAllDialog by remember { mutableStateOf(false) }
    var pendingDeleteControl by remember { mutableStateOf<ChatControlEntity?>(null) }
    var showSoundSettingsSheet by remember { mutableStateOf(false) }
    var showCustomRetentionDialog by remember { mutableStateOf(false) }
    var isChatControlsVisible by remember { mutableStateOf(true) }

    val personalControls = remember(uiState.chatControls) {
        uiState.chatControls.filter { !it.isGroupChat }
    }

    val customSoundTitle = remember(uiState.preferences.customSystemSoundUri) {
        PreviewNotificationManager.resolveSoundTitle(context, uiState.preferences.customSystemSoundUri)
    }
    val capturedLineTitle = remember(uiState.preferences.capturedLineSoundUri) {
        PreviewNotificationManager.resolveSoundTitle(context, uiState.preferences.capturedLineSoundUri)
    }
    val capturedWorksTitle = remember(uiState.preferences.capturedWorksSoundUri) {
        PreviewNotificationManager.resolveSoundTitle(context, uiState.preferences.capturedWorksSoundUri)
    }

    pendingDeleteControl?.let { control ->
        AlertDialog(
            onDismissRequest = { pendingDeleteControl = null },
            title = { Text("刪除「${control.senderName}」的歷史訊息？") },
            text = { Text("將僅刪除與此聯絡人的本機歷史紀錄，其他聯絡人紀錄會保留。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteControl = null
                        onDeleteConversation(control.conversationKey)
                    },
                ) {
                    Text("刪除紀錄", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteControl = null }) {
                    Text("取消")
                }
            },
        )
    }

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
        CustomRetentionDialog(
            initialHours = uiState.preferences.historyRetentionHours,
            onConfirm = { newHours ->
                showCustomRetentionDialog = false
                onHistoryRetentionChange(newHours)
            },
            onDismiss = { showCustomRetentionDialog = false },
        )
    }

    if (showSoundSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSoundSettingsSheet = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "設定替換通知提示音",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "設定替換通知提示音",
                        description = "選擇替換原版通知時要播放的系統通知音，或自動沿用 LINE / LINE WORKS 原來的通知聲音。",
                        testTag = "help_sound_sheet",
                    )
                }

                // Mode 1: System Notification Sound
                val isSystemMode = uiState.preferences.replaceSoundMode == ReplaceSoundMode.SYSTEM_SOUND
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isSystemMode) 1.5.dp else 1.dp,
                            color = if (isSystemMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onChangeReplaceSoundMode(ReplaceSoundMode.SYSTEM_SOUND) }
                        .testTag("sound_mode_system"),
                    color = if (isSystemMode) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(
                                selected = isSystemMode,
                                onClick = { onChangeReplaceSoundMode(ReplaceSoundMode.SYSTEM_SOUND) },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "使用系統通知音",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "目前音效：${customSoundTitle ?: "系統預設通知音"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onPickSystemNotificationSound,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pick_system_sound_button"),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("進入替換系統通知音", style = MaterialTheme.typography.labelMedium)
                            }
                            if (uiState.preferences.customSystemSoundUri != null) {
                                OutlinedButton(
                                    onClick = onResetSystemNotificationSound,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("reset_system_sound_button"),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("恢復預設", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }

                // Mode 2: Follow Original LINE / LINE WORKS Sound
                val isFollowOriginalMode = uiState.preferences.replaceSoundMode == ReplaceSoundMode.FOLLOW_ORIGINAL_APP
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = if (isFollowOriginalMode) 1.5.dp else 1.dp,
                            color = if (isFollowOriginalMode) brand.lineAccent else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onChangeReplaceSoundMode(ReplaceSoundMode.FOLLOW_ORIGINAL_APP) }
                        .testTag("sound_mode_follow_original"),
                    color = if (isFollowOriginalMode) {
                        brand.lineContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RadioButton(
                                selected = isFollowOriginalMode,
                                onClick = { onChangeReplaceSoundMode(ReplaceSoundMode.FOLLOW_ORIGINAL_APP) },
                            )
                            Text(
                                text = "沿用 LINE / LINE WORKS 原來的聲音",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            HelpIconButton(
                                title = "沿用 LINE / LINE WORKS 原來的聲音",
                                description = "當收到 LINE / LINE WORKS 通知時自動擷取其頻道音效並套用；尚未擷取前會暫時使用系統通知音。",
                                testTag = "help_follow_original_sound",
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = if (uiState.preferences.capturedLineSoundUri != null) {
                                        "• LINE：已擷取原生音效（${capturedLineTitle ?: "LINE 專用通知音"}）"
                                    } else {
                                        "• LINE：尚未擷取（收到下一則 LINE 通知後自動記憶）"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = if (uiState.preferences.capturedWorksSoundUri != null) {
                                        "• LINE WORKS：已擷取原生音效（${capturedWorksTitle ?: "WORKS 專用通知音"}）"
                                    } else {
                                        "• LINE WORKS：尚未擷取（收到下一則 WORKS 通知後自動記憶）"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onRefreshCapturedSounds,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("refresh_captured_sound_button"),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("重新掃描通知列中的 LINE 音效", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onPreviewCurrentSound,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("preview_replace_sound_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("試聽音效", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = { showSoundSettingsSheet = false },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("完成", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_lazy_column"),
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
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                HelpIconButton(
                    title = stringResource(R.string.nav_settings),
                    description = "純本機運作、無網路權限、不傳輸任何對話資料，所有訊息僅保留於本機端。",
                    testTag = "help_settings_privacy_overview",
                )
            }
        }

        // 1. Local Storage & Privacy Card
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
                        description = "本應用未申請網路權限且關閉雲端備份，超過 300 則會自動淘汰最舊紀錄。",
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
                        text = "${uiState.totalMessageCount} / ${uiState.maxRetentionCount} 則",
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LinearProgressIndicator(
                    progress = {
                        (uiState.totalMessageCount.toFloat() / uiState.maxRetentionCount.toFloat())
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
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
                        description = if (uiState.preferences.historyRetentionHours <= 0) {
                            "目前設定為不限時間，最多保留最新 300 則本機訊息。"
                        } else {
                            "超過保留時長的歷史訊息會自動刪除，您也可以點選下方按鈕立即清理過期紀錄。"
                        },
                        testTag = "help_history_retention",
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val presetHours = listOf(0, 1, 6, 24, 72, 168)
                    val isCustomSelected = uiState.preferences.historyRetentionHours !in presetHours
                    presetHours.forEach { hours ->
                        FilterChip(
                            selected = uiState.preferences.historyRetentionHours == hours,
                            onClick = { onHistoryRetentionChange(hours) },
                            label = { Text(formatRetentionLabel(hours)) },
                            modifier = Modifier.testTag("retention_chip_$hours"),
                        )
                    }
                    FilterChip(
                        selected = isCustomSelected,
                        onClick = { showCustomRetentionDialog = true },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isCustomSelected) Icons.Rounded.Edit else Icons.Rounded.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = {
                            Text(
                                if (isCustomSelected) {
                                    "自訂：${formatRetentionLabel(uiState.preferences.historyRetentionHours)}"
                                } else {
                                    "自訂"
                                },
                            )
                        },
                        modifier = Modifier.testTag("retention_chip_custom"),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.preferences.historyRetentionHours > 0) {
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

        // 2. Source & Notification Toggles
        item {
            val isLineInstalled = uiState.permissionStatus.isLineInstalled
            val isWorksInstalled = uiState.permissionStatus.isLineWorksInstalled
            SettingsCard(title = "擷取來源與通知列預覽") {
                SourceSwitchRow(
                    dotColor = brand.lineAccent,
                    title = "LINE",
                    helpDescription = if (isLineInstalled) {
                        "已偵測安裝 (jp.naver.line.android)。開啟後將擷取 LINE 的個人與群組通知並提供預覽。"
                    } else {
                        "此裝置尚未安裝 LINE (jp.naver.line.android)，目前無法開啟或切換此選項。"
                    },
                    checked = isLineInstalled && uiState.preferences.captureLineEnabled,
                    enabled = isLineInstalled,
                    statusBadge = if (!isLineInstalled) "未安裝" else null,
                    onCheckedChange = onToggleCaptureLine,
                    testTag = "switch_capture_line",
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                SourceSwitchRow(
                    dotColor = brand.worksAccent,
                    title = "LINE WORKS",
                    helpDescription = if (isWorksInstalled) {
                        "已偵測安裝 (com.worksmobile.works)。開啟後將擷取 LINE WORKS 的通知進行預覽。"
                    } else {
                        "此裝置尚未安裝 LINE WORKS (com.worksmobile.works)，目前無法開啟或切換此選項。"
                    },
                    checked = isWorksInstalled && uiState.preferences.captureLineWorksEnabled,
                    enabled = isWorksInstalled,
                    statusBadge = if (!isWorksInstalled) "未安裝" else null,
                    onCheckedChange = onToggleCaptureLineWorks,
                    testTag = "switch_capture_works",
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                SourceSwitchRow(
                    dotColor = brand.groupAccent,
                    title = "接收群組訊息",
                    helpDescription = "開啟後會擷取並顯示來自群組的訊息與氣泡，同群組的所有成員訊息會整合在同一個群組卡片與同一個小氣泡內；關閉後，新的群組通知會保留原樣、不進入預覽。",
                    checked = uiState.preferences.captureGroupsEnabled,
                    onCheckedChange = onToggleCaptureGroups,
                    testTag = "switch_capture_groups",
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "通知列下拉連環預覽",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "通知列下拉連環預覽",
                        description = "在系統通知列產生可下拉逐則閱讀的預覽卡片。",
                        testTag = "help_stacked_notification",
                    )
                    Switch(
                        checked = uiState.preferences.showStackedNotificationEnabled,
                        onCheckedChange = onToggleStackedNotification,
                        modifier = Modifier.testTag("switch_stacked_notification"),
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "靜音預覽模式",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "靜音預覽模式",
                        description = "保留原版 LINE 通知時建議開啟：由原版 LINE 發出提示音，本預覽通知不重複響鈴震動。若同時開啟「保留」與「替換」原始通知，本預覽強制維持靜音；若僅開啟「替換」，提示音改由下方「原始通知選項」控制。",
                        testTag = "help_quiet_preview",
                    )
                    Switch(
                        checked = uiState.preferences.quietPreviewEnabled,
                        enabled = !uiState.preferences.replaceOriginalNotification,
                        onCheckedChange = onToggleQuietPreview,
                        modifier = Modifier.testTag("switch_quiet_preview"),
                    )
                }
            }
        }

        // 2b. Original Notification Independent Toggles
        item {
            SettingsCard(
                title = "原始通知選項",
                helpDescription = "設定是否保留原版 LINE / LINE WORKS 通知，或由本工具以智能堆疊通知取代，並自訂替換時的提示音效。",
            ) {
                OriginalNotificationSwitchRow(
                    title = "保留 LINE 原始通知",
                    description = "保留原版 LINE / LINE WORKS 通知與其提示音。若與下方「替換」同時開啟，將僅播放 LINE 原始通知音。",
                    checked = uiState.preferences.keepOriginalNotification,
                    onCheckedChange = onToggleKeepOriginalNotification,
                    testTag = "switch_keep_original_notif",
                )
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                OriginalNotificationSwitchRow(
                    title = "替換 LINE 原始通知",
                    description = "啟用智能堆疊取代預覽；僅開啟此項且關閉「保留」時，會自動移除重複的原版通知。",
                    checked = uiState.preferences.replaceOriginalNotification,
                    onCheckedChange = onToggleReplaceOriginalNotification,
                    testTag = "switch_replace_original_notif",
                )
                if (uiState.preferences.keepOriginalNotification && uiState.preferences.replaceOriginalNotification) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("banner_both_keep_replace_active"),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "已同時開啟「保留」與「替換」（僅播放原音）",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.weight(1f),
                            )
                            HelpIconButton(
                                title = "保留與替換同時開啟",
                                description = "目前同時開啟「保留」與「替換」，本 App 預覽通知會保持靜音，僅播放 LINE 原始通知音。",
                            )
                        }
                    }
                } else if (uiState.preferences.replaceOriginalNotification) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (uiState.preferences.replaceWithSoundEnabled) {
                                    onRefreshCapturedSounds()
                                    showSoundSettingsSheet = true
                                } else {
                                    onToggleReplaceWithSound(true)
                                }
                            }
                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "替換通知時播放提示音與震動",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        HelpIconButton(
                            title = "替換通知時播放提示音與震動",
                            description = "由於已取代並移除原版 LINE 通知，開啟此項可由本 App 發出新訊息提示音（點擊此項目或下方音效按鈕可替換系統通知音／沿用 LINE 原音）。",
                            testTag = "help_replace_with_sound",
                        )
                        Switch(
                            checked = uiState.preferences.replaceWithSoundEnabled,
                            onCheckedChange = onToggleReplaceWithSound,
                            modifier = Modifier.testTag("switch_replace_with_sound"),
                        )
                    }

                    if (uiState.preferences.replaceWithSoundEnabled) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val activeSoundSummary = when (uiState.preferences.replaceSoundMode) {
                            ReplaceSoundMode.FOLLOW_ORIGINAL_APP -> {
                                val lineDesc = capturedLineTitle ?: if (uiState.preferences.capturedLineSoundUri != null) {
                                    "已擷取 LINE 原生音效"
                                } else {
                                    "待擷取（暫用系統預設音）"
                                }
                                "目前：沿用 LINE 原來聲音（$lineDesc）"
                            }
                            ReplaceSoundMode.SYSTEM_SOUND -> {
                                "目前：${customSoundTitle ?: "系統預設通知音"}"
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp)
                                .minimumInteractiveComponentSize()
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onRefreshCapturedSounds()
                                    showSoundSettingsSheet = true
                                }
                                .testTag("row_replace_sound_settings"),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "更換系統通知音 / 沿用 LINE 聲音",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = activeSoundSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "進入設定替換通知提示音",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (uiState.preferences.replaceOriginalNotification &&
                    (!uiState.permissionStatus.postNotificationsGranted ||
                        !uiState.permissionStatus.notificationListenerGranted)
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = brand.warningContainer,
                        contentColor = brand.onWarningContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (uiState.preferences.keepOriginalNotification) {
                                    "需要授權「通知讀取存取權」與「顯示通知權限」，才能即時顯示本 App 的訊息預覽。"
                                } else {
                                    "需要授權「通知讀取存取權」與「顯示通知權限」，才能移除 LINE 原生通知並顯示本 App 的取代預覽。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (!uiState.permissionStatus.postNotificationsGranted) {
                                OutlinedButton(
                                    onClick = onRequestPostNotification,
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                    shape = RoundedCornerShape(10.dp),
                                ) {
                                    Text("立即授權顯示通知", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2c. Per-Chat Control List (Personal Contacts only, Collapsible; Group control handled via global switch & inside group chats)
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(18.dp),
                    ),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { isChatControlsVisible = !isChatControlsVisible }
                            .minimumInteractiveComponentSize()
                            .padding(vertical = 2.dp)
                            .testTag("toggle_chat_controls_visibility"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "個別聊天控制",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "個人聯絡人 ${personalControls.size} 位",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HelpIconButton(
                            title = "個別聊天控制",
                            description = "可針對特定個人聯絡人獨立開啟或關閉增強通知。群組訊息已統一以群組為單位運作，可由上方「接收群組訊息」或進入群組聊天室切換。",
                            testTag = "help_chat_controls",
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = if (isChatControlsVisible) "點擊隱藏" else "點擊展開",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Icon(
                                    imageVector = if (isChatControlsVisible) {
                                        Icons.Rounded.ExpandLess
                                    } else {
                                        Icons.Rounded.ExpandMore
                                    },
                                    contentDescription = if (isChatControlsVisible) "隱藏個別聊天控制" else "展開個別聊天控制",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = isChatControlsVisible) {
                        Column {
                            Spacer(modifier = Modifier.height(8.dp))

                            if (personalControls.isEmpty()) {
                                Text(
                                    text = "目前沒有個人訊息紀錄，收到或測試個人訊息後即可在此個別控制。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            } else {
                                personalControls.forEachIndexed { index, control ->
                                    val dotColor = if (control.source == AppSource.LINE) {
                                        brand.lineAccent
                                    } else {
                                        brand.worksAccent
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor),
                                            )
                                            Column {
                                                Text(
                                                    text = control.senderName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                                Text(
                                                    text = "${control.source.displayName} · 個人",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            IconButton(
                                                onClick = { pendingDeleteControl = control },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("settings_delete_chat_$index"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = "刪除與「${control.senderName}」的歷史訊息",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                            Switch(
                                                checked = control.enhancedNotificationEnabled,
                                                onCheckedChange = { enabled -> onToggleChatEnhanced(control, enabled) },
                                                modifier = Modifier.testTag("chat_control_switch_$index"),
                                            )
                                        }
                                    }
                                    if (index < personalControls.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. System Permissions
        item {
            SettingsCard(title = "系統權限狀態") {
                PermissionRow(
                    title = "通知讀取存取權",
                    description = "讓本工具即時讀取 LINE / LINE WORKS 新進通知",
                    granted = uiState.permissionStatus.notificationListenerGranted,
                    actionText = "前往設定",
                    onAction = onRequestNotificationAccess,
                    testTag = "settings_listener_perm_button",
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                PermissionRow(
                    title = "顯示通知權限",
                    description = "讓本工具在通知列顯示展開式訊息預覽",
                    granted = uiState.permissionStatus.postNotificationsGranted,
                    actionText = "立即授權",
                    onAction = onRequestPostNotification,
                    testTag = "settings_post_perm_button",
                )
            }
        }

        // 4. Local Test Simulator
        item {
            SettingsCard(
                title = "預覽效果測試",
                helpDescription = "可立即模擬朋友或同事連傳多句訊息，測試通知列下拉展開、群組整合與本機紀錄上限功能。",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onTriggerLineTestBurst,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("test_line_burst_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = brand.lineAccent,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("測試 LINE", style = MaterialTheme.typography.labelMedium)
                    }

                    Button(
                        onClick = onTriggerWorksTestBurst,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("test_works_burst_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = brand.worksAccent,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("測試 WORKS", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    helpDescription: String? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(18.dp),
            ),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (helpDescription != null) {
                    HelpIconButton(
                        title = title,
                        description = helpDescription,
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SourceSwitchRow(
    dotColor: Color,
    title: String,
    helpDescription: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    enabled: Boolean = true,
    statusBadge: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else 0.55f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            if (statusBadge != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = statusBadge,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        HelpIconButton(
            title = title,
            description = helpDescription,
            testTag = "help_$testTag",
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { if (enabled) onCheckedChange(it) },
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    actionText: String,
    onAction: () -> Unit,
    testTag: String,
) {
    val brand = LocalBrandColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (granted) brand.lineAccent else brand.onWarningContainer,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        HelpIconButton(
            title = title,
            description = description,
            testTag = "help_$testTag",
        )
        if (granted) {
            Surface(
                color = brand.lineContainer,
                contentColor = brand.onLineContainer,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = "已開啟",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        } else {
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag(testTag),
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(actionText, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun OriginalNotificationSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        HelpIconButton(
            title = title,
            description = description,
            testTag = "help_$testTag",
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun CustomRetentionDialog(
    initialHours: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val safeInitial = initialHours.coerceIn(0, MAX_RETENTION_HOURS)
    var daysText by remember(safeInitial) { mutableStateOf((safeInitial / 24).toString()) }
    var hoursText by remember(safeInitial) { mutableStateOf((safeInitial % 24).toString()) }

    val parsedDays = (daysText.toIntOrNull() ?: 0).coerceIn(0, 365)
    val parsedHours = if (parsedDays >= 365) 0 else (hoursText.toIntOrNull() ?: 0).coerceIn(0, 23)
    val computedHours = (parsedDays * 24 + parsedHours).coerceIn(0, MAX_RETENTION_HOURS)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "自訂歷史訊息保留時長",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "請輸入要保留的天數與小時數（最長 365 天；皆為 0 即代表不限時、保留最新 300 則）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = daysText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(3)
                            val clamped = (digits.toIntOrNull() ?: 0).coerceIn(0, 365)
                            daysText = if (digits.isEmpty()) "" else clamped.toString()
                            if (clamped >= 365) {
                                hoursText = "0"
                            }
                        },
                        label = { Text("天數") },
                        suffix = { Text("天") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("retention_days_input"),
                    )

                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(2)
                            val clamped = (digits.toIntOrNull() ?: 0).coerceIn(0, 23)
                            hoursText = if (digits.isEmpty()) "" else clamped.toString()
                        },
                        enabled = parsedDays < 365,
                        label = { Text("小時") },
                        suffix = { Text("小時") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("retention_hours_input"),
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (computedHours <= 0) {
                            "目前設定：不限時間（最多保留 300 則）"
                        } else {
                            "目前設定：${formatRetentionLabel(computedHours)}（共 $computedHours 小時）"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onConfirm(0) },
                    modifier = Modifier.testTag("retention_dialog_unlimited"),
                ) {
                    Text("不限時")
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(computedHours) },
                modifier = Modifier.testTag("retention_dialog_confirm"),
            ) {
                Text("確定")
            }
        },
    )
}

private const val MAX_RETENTION_HOURS = 8760

internal fun formatRetentionLabel(hours: Int): String = when {
    hours <= 0 -> "不限時 (300則)"
    hours < 24 -> "$hours 小時"
    hours % 24 == 0 -> "${hours / 24} 天"
    else -> "${hours / 24} 天 ${hours % 24} 小時"
}
