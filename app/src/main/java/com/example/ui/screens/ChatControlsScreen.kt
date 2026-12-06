package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarStore
import com.example.data.ChatControlEntity
import com.example.data.MessageRepository
import com.example.ui.MainUiState
import com.example.ui.components.CompactSwitch
import com.example.ui.components.HelpIconButton
import com.example.ui.components.SenderAvatar
import com.example.ui.components.SettingsCard
import com.example.ui.components.ThreeDotsMenuButton

/**
 * 「個別聊天控制」獨立頁：只管理個人聯絡人的增強通知開關。
 * 群組訊息仍由全域開關與群組聊天室內的控制處理。
 */
@Composable
fun ChatControlsScreen(
    uiState: MainUiState,
    onOpenLeftMenu: () -> Unit = {},
    onToggleChatEnhanced: (ChatControlEntity, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingDeleteControl by remember { mutableStateOf<ChatControlEntity?>(null) }

    val personalControls = remember(uiState.chatControls) {
        uiState.chatControls.filter { !it.isGroupChat }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ThreeDotsMenuButton(
                masterEnabled = uiState.preferences.masterEnabled,
                onClick = onOpenLeftMenu,
            )
            Text(
                text = stringResource(R.string.nav_chat_controls),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            HelpIconButton(
                title = stringResource(R.string.nav_chat_controls),
                description = "可針對特定個人聯絡人獨立開啟或關閉增強通知。群組訊息已統一以群組為單位運作，可由「隱私與設定」的「接收群組訊息」或進入群組聊天室切換。",
                testTag = "help_chat_controls",
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("chat_controls_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SettingsCard(
                    title = "個人聯絡人",
                    helpDescription = "這裡只列出個人聯絡人的增強通知開關。關閉後，該聯絡人的訊息仍會保留在本機歷史紀錄中，但不會跳出通知列預覽與懸浮氣泡。",
                ) {
                    Text(
                        text = "個人聯絡人 ${personalControls.size} 位",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                if (personalControls.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            text = "目前沒有個人訊息紀錄，收到或測試個人訊息後即可在此個別控制。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Column {
                        personalControls.forEachIndexed { index, control ->
                            ChatControlRow(
                                control = control,
                                avatarBitmap = resolvePersonalAvatarBitmap(
                                    control = control,
                                    avatarBitmaps = uiState.avatarBitmaps,
                                ),
                                onToggle = { enabled -> onToggleChatEnhanced(control, enabled) },
                                onDelete = { pendingDeleteControl = control },
                                index = index,
                            )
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

@Composable
private fun ChatControlRow(
    control: ChatControlEntity,
    avatarBitmap: Bitmap?,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    index: Int,
) {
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
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SenderAvatar(
                bitmap = avatarBitmap,
                senderName = control.senderName,
                source = control.source,
                isGroupChat = false,
                size = 40.dp,
                modifier = Modifier.testTag("chat_control_avatar_$index"),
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
                onClick = onDelete,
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
            // 使用縮小版開關，讓清單列更精簡
            CompactSwitch(
                checked = control.enhancedNotificationEnabled,
                onCheckedChange = onToggle,
                testTag = "chat_control_switch_$index",
            )
        }
    }
}

/**
 * 個人聊天室的頭像優先取對話本身的頭像，其次取以來源＋姓名建立的別名鍵，
 * 與首頁列表的取圖邏輯保持一致。
 */
private fun resolvePersonalAvatarBitmap(
    control: ChatControlEntity,
    avatarBitmaps: Map<String, Bitmap>,
): Bitmap? {
    val aliasKey = MessageRepository.buildConversationKey(control.source, control.senderName)
    val memberKey = AvatarStore.buildMemberAvatarKey(control.conversationKey, control.senderName)
    return avatarBitmaps[control.conversationKey]
        ?: avatarBitmaps[aliasKey]
        ?: avatarBitmaps[memberKey]
}
