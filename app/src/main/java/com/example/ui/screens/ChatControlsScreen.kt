package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AvatarStore
import com.example.data.ChatControlEntity
import com.example.data.ChatSoundMode
import com.example.data.AppSource
import com.example.data.MessageRepository
import com.example.data.UserPreferences
import com.example.service.PreviewNotificationManager
import com.example.ui.MainUiState
import com.example.ui.components.CompactSwitch
import com.example.ui.components.HelpIconButton
import com.example.ui.components.SenderAvatar
import com.example.ui.components.SettingsDropdown
import com.example.ui.components.ThreeDotsMenuButton

/**
 * 「個別聊天控制」獨立頁：管理個人聯絡人與群組的增強通知開關、保留設定與個別提示音。
 */
@Composable
fun ChatControlsScreen(
    uiState: MainUiState,
    onOpenLeftMenu: () -> Unit = {},
    onToggleChatEnhanced: (ChatControlEntity, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    /** 設定此對話專屬的則數上限；-1 表示跟隨分類／全域設定。 */
    onChatRetentionChange: (ChatControlEntity, Int, Int) -> Unit = { _, _, _ -> },
    /** 設定此對話專屬的提示音模式與自訂提示音 URI。 */
    onChatSoundChange: (ChatControlEntity, ChatSoundMode, String?) -> Unit = { _, _, _ -> },
    /** 開啟系統鈴聲選擇器挑選此對話的自訂提示音。 */
    onPickChatSound: (ChatControlEntity) -> Unit = {},
    /** 試聽此對話目前的自訂提示音。 */
    onPreviewChatSound: (ChatControlEntity) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var pendingDeleteControl by remember { mutableStateOf<ChatControlEntity?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var personalExpanded by remember { mutableStateOf(true) }
    var groupExpanded by remember { mutableStateOf(true) }

    val messageCounts = remember(uiState.conversationMessageCounts) {
        uiState.conversationMessageCounts.associate { it.conversationKey to it.messageCount }
    }
    val allPersonal = remember(uiState.chatControls) {
        uiState.chatControls.filter { !it.isGroupChat }
    }
    val allGroups = remember(uiState.chatControls) {
        uiState.chatControls.filter { it.isGroupChat }
    }
    val query = searchQuery.trim()
    val personalControls = remember(allPersonal, query) {
        if (query.isEmpty()) allPersonal else allPersonal.filter { it.senderName.contains(query, true) }
    }
    val groupControls = remember(allGroups, query) {
        if (query.isEmpty()) allGroups else allGroups.filter { it.senderName.contains(query, true) }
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
                description = "可針對特定個人聯絡人與群組獨立開啟或關閉增強通知、設定保留規則與個別提示音（跟隨全域、靜音或自訂提示音）。個別提示音只在「替換原始通知」開啟且關閉「保留 LINE 原始通知」時由本 App 播放。",
                testTag = "help_chat_controls",
            )
        }

        // 小巧搜尋欄：與首頁（LINE 風格）一致的圓角膠囊樣式，高 38dp
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(38.dp)
                .border(
                    width = 1.dp,
                    color = if (searchQuery.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    shape = RoundedCornerShape(999.dp),
                ),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(999.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "搜尋聯絡人或群組…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(
                            MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_controls_search"),
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清除搜尋",
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "目前有 ${uiState.conversationMessageCounts.size} 個獨立對話",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(horizontal = 18.dp)
                .testTag("chat_controls_conversation_count"),
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("chat_controls_lazy_column"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 個人聯絡人：緊湊標題列（標題＋數量＋收合箭頭同一行）
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable { personalExpanded = !personalExpanded },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "個人聯絡人",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${personalControls.size} 位",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (personalExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (personalExpanded) "收起個人聯絡人" else "展開個人聯絡人",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .testTag("chat_controls_personal_toggle"),
                        )
                    }
                }
            }

            item {
                if (!personalExpanded) {
                    Spacer(modifier = Modifier.height(1.dp))
                } else if (personalControls.isEmpty()) {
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
                                messageCount = messageCounts[control.conversationKey] ?: 0,
                                preferences = uiState.preferences,
                                avatarBitmap = resolvePersonalAvatarBitmap(
                                    control = control,
                                    avatarBitmaps = uiState.avatarBitmaps,
                                ),
                                onToggle = { enabled -> onToggleChatEnhanced(control, enabled) },
                                onDelete = { pendingDeleteControl = control },
                                onChatRetentionChange = onChatRetentionChange,
                                onChatSoundChange = onChatSoundChange,
                                onPickChatSound = onPickChatSound,
                                onPreviewChatSound = onPreviewChatSound,
                                index = index,
                            )
                            if (index < personalControls.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }

            // ---- 群組 ----
            // 群組：緊湊標題列
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable { groupExpanded = !groupExpanded },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "群組",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${groupControls.size} 個",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (groupExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (groupExpanded) "收起群組" else "展開群組",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(20.dp)
                                .testTag("chat_controls_group_toggle"),
                        )
                    }
                }
            }

            item {
                if (!groupExpanded) {
                    Spacer(modifier = Modifier.height(1.dp))
                } else if (groupControls.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            text = "目前沒有群組訊息紀錄，收到或測試群組訊息後即可在此個別控制。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Column {
                        groupControls.forEachIndexed { index, control ->
                            ChatControlRow(
                                control = control,
                                messageCount = messageCounts[control.conversationKey] ?: 0,
                                preferences = uiState.preferences,
                                avatarBitmap = uiState.avatarBitmaps[control.conversationKey],
                                onToggle = { enabled -> onToggleChatEnhanced(control, enabled) },
                                onDelete = { pendingDeleteControl = control },
                                onChatRetentionChange = onChatRetentionChange,
                                onChatSoundChange = onChatSoundChange,
                                onPickChatSound = onPickChatSound,
                                onPreviewChatSound = onPreviewChatSound,
                                index = index + personalControls.size,
                            )
                            if (index < groupControls.lastIndex) {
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
    messageCount: Int,
    avatarBitmap: Bitmap?,
    preferences: UserPreferences,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onChatRetentionChange: (ChatControlEntity, Int, Int) -> Unit,
    onChatSoundChange: (ChatControlEntity, ChatSoundMode, String?) -> Unit,
    onPickChatSound: (ChatControlEntity) -> Unit,
    onPreviewChatSound: (ChatControlEntity) -> Unit,
    index: Int,
) {
    // 依「對話專屬 → 分類 → 全域」計算實際生效的時長與則數
    val categoryHours = when {
        control.source == AppSource.LINE_WORKS -> preferences.effectiveWorksRetentionHours
        control.isGroupChat -> preferences.effectiveGroupRetentionHours
        else -> preferences.effectivePersonalRetentionHours
    }
    val categoryMax = when {
        control.source == AppSource.LINE_WORKS -> preferences.effectiveWorksMaxMessages
        control.isGroupChat -> preferences.effectiveGroupMaxMessages
        else -> preferences.effectivePersonalMaxMessages
    }
    val effectiveHours = control.retentionHours.takeIf { it >= 0 } ?: categoryHours
    val effectiveMax = control.maxRetainedMessages.takeIf { it >= 0 } ?: categoryMax
    Column(modifier = Modifier.fillMaxWidth()) {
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
                    text = "${control.source.displayName} · ${if (control.isGroupChat) "群組" else "個人"} · $messageCount 則",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "生效：${formatRetentionRule(effectiveHours, effectiveMax)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("chat_control_rule_$index"),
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

    // 此對話的保留設定：跟隨系統 or 自訂（時長 + 則數）
    var customDialogControl by remember { mutableStateOf<ChatControlEntity?>(null) }
    val customDialogTarget = customDialogControl
    if (customDialogTarget != null) {
        val effectiveHours = customDialogTarget.retentionHours.takeIf { it >= 0 } ?: categoryHours
        val effectiveMax = customDialogTarget.maxRetainedMessages.takeIf { it >= 0 } ?: categoryMax
        CustomRetentionDialog(
            initialHours = effectiveHours.coerceAtLeast(0),
            initialMaxMessages = effectiveMax,
            onConfirm = { newHours, newMax ->
                customDialogControl = null
                onChatRetentionChange(customDialogTarget, newHours, newMax)
            },
            onDismiss = { customDialogControl = null },
        )
    }

    val isFollowing = control.retentionHours < 0 && control.maxRetainedMessages < 0
    val retentionOptions = listOf(0, 1)
    val selectedIndex = if (isFollowing) 0 else 1
    SettingsDropdown(
        options = retentionOptions,
        selectedIndex = selectedIndex,
        onSelect = { index ->
            when (index) {
                // 跟隨系統：清除專屬設定
                0 -> onChatRetentionChange(control, -1, -1)
                // 自訂：開啟對話框
                else -> customDialogControl = control
            }
        },
        label = { value ->
            if (value == 0) "保留設定：跟隨系統" else "保留設定：自訂"
        },
        modifier = Modifier.padding(bottom = 4.dp),
        testTag = "chat_control_retention_dropdown_$index",
    )

    // 此對話的個別提示音（個人聯絡人與群組皆可設定）
    val soundOptions = listOf(
        ChatSoundMode.FOLLOW_GLOBAL,
        ChatSoundMode.SILENT,
        ChatSoundMode.CUSTOM,
    )
    val selectedSoundIndex = soundOptions.indexOf(control.soundMode).coerceAtLeast(0)
    SettingsDropdown(
        options = soundOptions,
        selectedIndex = selectedSoundIndex,
        onSelect = { optionIndex ->
            when (soundOptions[optionIndex]) {
                ChatSoundMode.FOLLOW_GLOBAL ->
                    onChatSoundChange(control, ChatSoundMode.FOLLOW_GLOBAL, control.customSoundUri)
                ChatSoundMode.SILENT ->
                    onChatSoundChange(control, ChatSoundMode.SILENT, control.customSoundUri)
                ChatSoundMode.CUSTOM -> {
                    if (control.customSoundUri.isNullOrBlank()) {
                        onPickChatSound(control)
                    } else {
                        onChatSoundChange(control, ChatSoundMode.CUSTOM, control.customSoundUri)
                    }
                }
            }
        },
        label = { mode ->
            when (mode) {
                ChatSoundMode.FOLLOW_GLOBAL -> "提示音：跟隨全域"
                ChatSoundMode.SILENT -> "提示音：靜音"
                ChatSoundMode.CUSTOM -> "提示音：自訂"
            }
        },
        modifier = Modifier.padding(bottom = 4.dp),
        testTag = "chat_control_sound_dropdown_$index",
    )

    if (control.soundMode == ChatSoundMode.CUSTOM) {
        val context = LocalContext.current
        val soundTitle = remember(control.customSoundUri) {
            PreviewNotificationManager.resolveSoundTitle(
                context = context,
                uriString = control.customSoundUri,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "目前提示音：${
                        soundTitle ?: if (control.customSoundUri.isNullOrBlank()) "尚未選擇" else "自訂提示音"
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "只在「替換原始通知」開啟且關閉「保留 LINE 原始通知」時由 App 播放",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = { onPickChatSound(control) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("chat_control_sound_pick_$index"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (control.customSoundUri.isNullOrBlank()) "選擇" else "更換",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (!control.customSoundUri.isNullOrBlank()) {
                TextButton(
                    onClick = { onPreviewChatSound(control) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chat_control_sound_preview_$index"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("試聽", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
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
