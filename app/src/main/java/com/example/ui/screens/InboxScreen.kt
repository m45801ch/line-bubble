package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppSource
import com.example.data.ConversationSummary
import com.example.ui.MainUiState
import com.example.ui.SourceFilter
import com.example.ui.components.LocalStorageBadge
import com.example.ui.components.PermissionSetupBanner
import com.example.ui.components.SourceBadge
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle
import com.example.ui.theme.MonoTimestampStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun InboxScreen(
    uiState: MainUiState,
    selectedConversationKey: String?,
    onSelectConversation: (String) -> Unit,
    onOpenExternalChat: (ConversationSummary) -> Unit,
    onToggleChatEnhanced: (ConversationSummary, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onFilterChange: (SourceFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onRequestPostNotification: () -> Unit,
    onTriggerSampleBursts: () -> Unit,
    onToggleMasterEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val needsPermission = !uiState.permissionStatus.notificationListenerGranted ||
        !uiState.permissionStatus.postNotificationsGranted
    var collapsedConversationKeys by rememberSaveable { mutableStateOf(setOf<String>()) }
    var pendingDeleteTarget by remember { mutableStateOf<ConversationSummary?>(null) }

    pendingDeleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTarget = null },
            title = { Text("刪除「${target.senderName}」的歷史訊息？") },
            text = { Text("將僅刪除與此聯絡人（${target.totalMessageCount} 則）的本機對話紀錄，不影響其他聯絡人。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteTarget = null
                        onDeleteConversation(target.conversationKey)
                    },
                ) {
                    Text("刪除紀錄", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTarget = null }) {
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
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "連環訊息逐則展開 • 點一下直達對話",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LocalStorageBadge(
                currentCount = uiState.totalMessageCount,
                maxCount = uiState.maxRetentionCount,
            )
        }

        val masterEnabled = uiState.preferences.masterEnabled
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("master_switch_card"),
            color = if (masterEnabled) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.errorContainer
            },
            contentColor = if (masterEnabled) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            },
            shape = RoundedCornerShape(16.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = if (masterEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (masterEnabled) "App 總開關：運作中" else "App 總開關：已停用",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (masterEnabled) {
                            "接收 LINE / LINE WORKS 訊息並顯示通知與氣泡"
                        } else {
                            "不接收新訊息、不顯示通知與氣泡；歷史訊息仍可瀏覽"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (!masterEnabled) {
                        Text(
                            text = "系統通知存取權仍開啟，但 App 已停止處理",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Switch(
                    checked = masterEnabled,
                    onCheckedChange = onToggleMasterEnabled,
                    modifier = Modifier.testTag("master_switch"),
                )
            }
        }

        // Search Bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("search_input"),
            placeholder = {
                Text(
                    text = stringResource(R.string.search_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier.testTag("clear_search_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
        )

        // Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = uiState.selectedFilter == SourceFilter.ALL,
                onClick = { onFilterChange(SourceFilter.ALL) },
                modifier = Modifier.testTag("filter_all_chip"),
                label = { Text(stringResource(R.string.filter_all)) },
            )
            if (uiState.showLineTabItem) {
                FilterChip(
                    selected = uiState.selectedFilter == SourceFilter.LINE,
                    onClick = { onFilterChange(SourceFilter.LINE) },
                    modifier = Modifier.testTag("filter_line_chip"),
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(brand.lineAccent),
                        )
                    },
                    label = { Text(stringResource(R.string.filter_line)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = brand.lineContainer,
                        selectedLabelColor = brand.onLineContainer,
                    ),
                )
            }
            if (uiState.showWorksTabItem) {
                FilterChip(
                    selected = uiState.selectedFilter == SourceFilter.LINE_WORKS,
                    onClick = { onFilterChange(SourceFilter.LINE_WORKS) },
                    modifier = Modifier.testTag("filter_works_chip"),
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(brand.worksAccent),
                        )
                    },
                    label = { Text(stringResource(R.string.filter_works)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = brand.worksContainer,
                        selectedLabelColor = brand.onWorksContainer,
                    ),
                )
            }
            FilterChip(
                selected = uiState.selectedFilter == SourceFilter.GROUPS,
                onClick = { onFilterChange(SourceFilter.GROUPS) },
                modifier = Modifier.testTag("filter_groups_chip"),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Groups,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = { Text(stringResource(R.string.filter_groups)) },
            )
        }

        // Content List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "permission_banner") {
                AnimatedVisibility(visible = needsPermission) {
                    PermissionSetupBanner(
                        permissionStatus = uiState.permissionStatus,
                        onRequestNotificationAccess = onRequestNotificationAccess,
                        onRequestPostNotification = onRequestPostNotification,
                    )
                }
            }

            if (uiState.conversations.isEmpty()) {
                item(key = "empty_state") {
                    InboxEmptyState(
                        isFilteredOrSearching = uiState.searchQuery.isNotBlank() || uiState.selectedFilter != SourceFilter.ALL,
                        onResetFilters = {
                            onSearchQueryChange("")
                            onFilterChange(SourceFilter.ALL)
                        },
                        onTriggerSampleBursts = onTriggerSampleBursts,
                        masterEnabled = uiState.preferences.masterEnabled,
                    )
                }
            } else {
                itemsIndexed(
                    items = uiState.conversations,
                    key = { _, item -> item.conversationKey },
                ) { index, conversation ->
                    val isPreviewCollapsed = conversation.conversationKey in collapsedConversationKeys
                    ConversationPreviewCard(
                        conversation = conversation,
                        highlightedUnreadIds = uiState.highlightedUnreadIds,
                        isSelected = conversation.conversationKey == selectedConversationKey,
                        isPreviewCollapsed = isPreviewCollapsed,
                        cardIndex = index,
                        onTogglePreviewCollapsed = {
                            collapsedConversationKeys = if (isPreviewCollapsed) {
                                collapsedConversationKeys - conversation.conversationKey
                            } else {
                                collapsedConversationKeys + conversation.conversationKey
                            }
                        },
                        onClick = { onSelectConversation(conversation.conversationKey) },
                        onOpenExternal = { onOpenExternalChat(conversation) },
                        onToggleEnhanced = { enabled -> onToggleChatEnhanced(conversation, enabled) },
                        onRequestDelete = { pendingDeleteTarget = conversation },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversationPreviewCard(
    conversation: ConversationSummary,
    highlightedUnreadIds: Set<Long>,
    isSelected: Boolean,
    isPreviewCollapsed: Boolean,
    cardIndex: Int,
    onTogglePreviewCollapsed: () -> Unit,
    onClick: () -> Unit,
    onOpenExternal: () -> Unit,
    onToggleEnhanced: (Boolean) -> Unit,
    onRequestDelete: () -> Unit,
) {
    val brand = LocalBrandColors.current
    val accentColor = if (conversation.source == AppSource.LINE) brand.lineAccent else brand.worksAccent
    val hasUnreadHighlight = conversation.unreadCount > 0 ||
        conversation.stackedPreviewMessages.any { !it.isRead || it.id in highlightedUnreadIds }
    val borderColor = when {
        isSelected -> accentColor
        hasUnreadHighlight -> brand.unreadBorder
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val cardBackgroundColor = if (hasUnreadHighlight) {
        brand.unreadCardContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isSelected || hasUnreadHighlight) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp),
            )
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("conversation_card_$cardIndex"),
        color = cardBackgroundColor,
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Card Header: Source badge + Group pill + Sender + Unread + Time
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SourceBadge(source = conversation.source)
                    if (conversation.isGroupChat) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = "群組",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onTogglePreviewCollapsed)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("contact_name_toggle_$cardIndex"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = conversation.senderName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = if (isPreviewCollapsed) {
                                Icons.Rounded.ExpandMore
                            } else {
                                Icons.Rounded.ExpandLess
                            },
                            contentDescription = if (isPreviewCollapsed) "展開訊息預覽" else "隱藏訊息預覽",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (conversation.unreadCount > 0) {
                        Surface(
                            color = brand.unreadAccent,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("unread_badge_$cardIndex"),
                        ) {
                            Text(
                                text = "${conversation.unreadCount}",
                                style = MonoCounterStyle,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    } else if (hasUnreadHighlight) {
                        Surface(
                            color = brand.unreadAccent,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("latest_unread_badge_$cardIndex"),
                        ) {
                            Text(
                                text = "最新未讀",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("read_badge_$cardIndex"),
                        ) {
                            Text(
                                text = "已讀",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = formatRelativeTimestamp(conversation.latestTimestamp),
                    style = MonoTimestampStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (conversation.isGroupChat && conversation.groupMembers.isNotEmpty()) {
                Text(
                    text = "成員整理：${conversation.groupMembers.joinToString("、")}（${conversation.groupMembers.size} 位發言者）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Stacked Message Lines Preview (collapsible by tapping contact name!)
            AnimatedVisibility(visible = !isPreviewCollapsed) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = if (hasUnreadHighlight) {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (hasUnreadHighlight) brand.unreadAccent else accentColor),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            conversation.stackedPreviewMessages.forEach { msg ->
                                val isMsgUnread = !msg.isRead || msg.id in highlightedUnreadIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isMsgUnread) {
                                                Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(brand.unreadMessageContainer)
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            } else {
                                                Modifier.padding(horizontal = 2.dp, vertical = 1.dp)
                                            },
                                        ),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (isMsgUnread) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(brand.unreadAccent),
                                        )
                                    }
                                    Text(
                                        text = timeFormatter.format(Date(msg.timestamp)),
                                        style = MonoTimestampStyle,
                                        color = if (isMsgUnread) {
                                            brand.onUnreadContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                    Text(
                                        text = buildString {
                                            msg.subSender?.let { append("$it：") }
                                            append(msg.messageText)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isMsgUnread) FontWeight.Medium else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isPreviewCollapsed) {
                Text(
                    text = "已隱藏 ${conversation.stackedPreviewMessages.size} 則預覽 • 再次點擊聯絡人名稱顯示",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTogglePreviewCollapsed)
                        .padding(vertical = 4.dp),
                )
            }

            // Card Footer Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleEnhanced(!conversation.enhancedNotificationEnabled) }
                            .testTag("toggle_chat_enhanced_$cardIndex"),
                        color = if (conversation.enhancedNotificationEnabled) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        },
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (conversation.enhancedNotificationEnabled) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Rounded.NotificationsOff
                                },
                                contentDescription = if (conversation.enhancedNotificationEnabled) {
                                    "增強通知已開啟"
                                } else {
                                    "增強通知已關閉"
                                },
                                tint = if (conversation.enhancedNotificationEnabled) {
                                    accentColor
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (conversation.enhancedNotificationEnabled) "增強中" else "已靜音",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (conversation.enhancedNotificationEnabled) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                    }

                    Text(
                        text = "${conversation.totalMessageCount} 則",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = onRequestDelete,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_conversation_button_$cardIndex"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "刪除與「${conversation.senderName}」的歷史訊息",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenExternal)
                            .testTag("open_chat_button_$cardIndex"),
                        color = if (conversation.source == AppSource.LINE) {
                            brand.lineContainer
                        } else {
                            brand.worksContainer
                        },
                        contentColor = if (conversation.source == AppSource.LINE) {
                            brand.onLineContainer
                        } else {
                            brand.onWorksContainer
                        },
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = if (conversation.source == AppSource.LINE) {
                                    stringResource(R.string.action_open_line)
                                } else {
                                    stringResource(R.string.action_open_works)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxEmptyState(
    isFilteredOrSearching: Boolean,
    onResetFilters: () -> Unit,
    onTriggerSampleBursts: () -> Unit,
    masterEnabled: Boolean,
) {
    val brand = LocalBrandColors.current

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(20.dp),
            ),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(brand.lineContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isFilteredOrSearching) {
                        Icons.Rounded.ChatBubbleOutline
                    } else {
                        Icons.Rounded.NotificationsNone
                    },
                    contentDescription = null,
                    tint = brand.onLineContainer,
                    modifier = Modifier.size(28.dp),
                )
            }

            Text(
                text = if (isFilteredOrSearching) {
                    "找不到符合條件的訊息紀錄"
                } else {
                    "尚未擷取到任何訊息"
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Text(
                text = if (isFilteredOrSearching) {
                    "試著調整搜尋關鍵字或切換 LINE / LINE WORKS 篩選標籤。"
                } else {
                    "當朋友在 LINE 或 LINE WORKS 連傳多句訊息時，這裡與通知列都會依序展開每一則內容，不會只剩最後一句。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!isFilteredOrSearching) {
                // Visual Story Preview Box
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "展開效果範例",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "• 我到車站了！",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "• 在二號出口等你。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "• 我穿藍色外套。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                Button(
                    onClick = onTriggerSampleBursts,
                    enabled = masterEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("empty_send_test_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_send_test))
                }
            } else {
                OutlinedButton(
                    onClick = onResetFilters,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reset_filters_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text("顯示全部對話")
                }
            }
        }
    }
}
