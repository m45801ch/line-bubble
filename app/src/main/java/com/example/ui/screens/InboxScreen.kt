package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.ripple
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSource
import com.example.data.AvatarStore
import com.example.data.ConversationSummary
import com.example.data.MessageRepository
import com.example.ui.MainUiState
import com.example.ui.SourceFilter
import com.example.ui.components.LocalStorageBadge
import com.example.ui.components.PermissionSetupBanner
import com.example.ui.components.SenderAvatar
import com.example.ui.components.ThreeDotsMenuButton
import com.example.ui.components.formatLineChatTimestamp
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle
import com.example.ui.theme.MonoTimestampStyle
import com.example.ui.theme.appSpatialSpec

private val LineUnreadBadgeRed = Color(0xFFD92D20)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    uiState: MainUiState,
    selectedConversationKey: String?,
    onOpenLeftMenu: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onOpenExternalChat: (ConversationSummary) -> Unit,
    onToggleChatEnhanced: (ConversationSummary, Boolean) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onFilterChange: (SourceFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRequestNotificationAccess: () -> Unit,
    onRequestPostNotification: () -> Unit,
    onTriggerSampleBursts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val needsPermission = !uiState.permissionStatus.notificationListenerGranted ||
        !uiState.permissionStatus.postNotificationsGranted
    var pendingDeleteTarget by remember { mutableStateOf<ConversationSummary?>(null) }
    var actionSheetTarget by remember { mutableStateOf<ConversationSummary?>(null) }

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

    actionSheetTarget?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { actionSheetTarget = null },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SenderAvatar(
                        bitmap = resolveConversationAvatarBitmap(target, uiState.avatarBitmaps),
                        senderName = target.senderName,
                        source = target.source,
                        isGroupChat = target.isGroupChat,
                        size = 44.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = target.senderName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${target.source.displayName} • 共 ${target.totalMessageCount} 則訊息",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ListItem(
                    headlineContent = { Text("查看完整對話紀錄") },
                    leadingContent = {
                        Icon(imageVector = Icons.Rounded.Forum, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        actionSheetTarget = null
                        onSelectConversation(target.conversationKey)
                    },
                )
                ListItem(
                    headlineContent = {
                        Text(
                            if (target.source == AppSource.LINE) {
                                stringResource(R.string.action_open_line)
                            } else {
                                stringResource(R.string.action_open_works)
                            },
                        )
                    },
                    leadingContent = {
                        Icon(imageVector = Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                    },
                    modifier = Modifier.clickable {
                        actionSheetTarget = null
                        onOpenExternalChat(target)
                    },
                )
                ListItem(
                    headlineContent = {
                        Text(if (target.enhancedNotificationEnabled) "靜音此對話的增強通知" else "開啟此對話的增強通知")
                    },
                    leadingContent = {
                        Icon(
                            imageVector = if (target.enhancedNotificationEnabled) {
                                Icons.Rounded.NotificationsOff
                            } else {
                                Icons.Rounded.NotificationsActive
                            },
                            contentDescription = null,
                        )
                    },
                    modifier = Modifier.clickable {
                        val next = !target.enhancedNotificationEnabled
                        actionSheetTarget = null
                        onToggleChatEnhanced(target, next)
                    },
                )
                ListItem(
                    headlineContent = {
                        Text(
                            text = "刪除此對話歷史訊息",
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                    },
                    modifier = Modifier.clickable {
                        actionSheetTarget = null
                        pendingDeleteTarget = target
                    },
                )
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Top Header with left Three-Dots menu button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                ThreeDotsMenuButton(
                    masterEnabled = uiState.preferences.masterEnabled,
                    onClick = onOpenLeftMenu,
                )
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!uiState.preferences.masterEnabled) {
                        Text(
                            text = "已暫停接收新訊息（可於左側選單開啟）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            LocalStorageBadge(
                currentCount = uiState.totalMessageCount,
                maxCount = uiState.maxRetentionCount,
            )
        }

        // Compact Search Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(38.dp)
                .border(
                    width = 1.dp,
                    color = if (uiState.searchQuery.isNotEmpty()) {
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
                    if (uiState.searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = uiState.searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_input"),
                    )
                }
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchQueryChange("") },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("clear_search_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_clear_search),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        // LINE-style Pill Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = uiState.selectedFilter == SourceFilter.ALL,
                onClick = { onFilterChange(SourceFilter.ALL) },
                modifier = Modifier.testTag("filter_all_chip"),
                shape = RoundedCornerShape(999.dp),
                label = { Text(stringResource(R.string.filter_all)) },
            )
            if (uiState.showLineTabItem) {
                FilterChip(
                    selected = uiState.selectedFilter == SourceFilter.LINE,
                    onClick = { onFilterChange(SourceFilter.LINE) },
                    modifier = Modifier.testTag("filter_line_chip"),
                    shape = RoundedCornerShape(999.dp),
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
                    shape = RoundedCornerShape(999.dp),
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
            if (uiState.showGroupsTabItem) {
                FilterChip(
                    selected = uiState.selectedFilter == SourceFilter.GROUPS,
                    onClick = { onFilterChange(SourceFilter.GROUPS) },
                    modifier = Modifier.testTag("filter_groups_chip"),
                    shape = RoundedCornerShape(999.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = if (uiState.selectedFilter == SourceFilter.GROUPS) {
                                brand.onGroupContainer
                            } else {
                                brand.groupAccent
                            },
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text(stringResource(R.string.filter_groups)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = brand.groupContainer,
                        selectedLabelColor = brand.onGroupContainer,
                    ),
                )
            }
        }

        // LINE-style Chat List
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface),
            contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
        ) {
            if (needsPermission) {
                item(key = "permission_banner") {
                    AnimatedVisibility(visible = true) {
                        PermissionSetupBanner(
                            permissionStatus = uiState.permissionStatus,
                            onRequestNotificationAccess = onRequestNotificationAccess,
                            onRequestPostNotification = onRequestPostNotification,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            if (uiState.conversations.isEmpty()) {
                item(key = "empty_state") {
                    val hasAnyStoredMessages = uiState.totalMessageCount > 0
                    InboxEmptyState(
                        isFilteredOrSearching = uiState.searchQuery.isNotBlank() ||
                            (hasAnyStoredMessages && uiState.selectedFilter != SourceFilter.ALL),
                        onResetFilters = {
                            onSearchQueryChange("")
                            onFilterChange(SourceFilter.ALL)
                        },
                        onTriggerSampleBursts = onTriggerSampleBursts,
                        masterEnabled = uiState.preferences.masterEnabled,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            } else {
                itemsIndexed(
                    items = uiState.conversations,
                    key = { _, item -> item.conversationKey },
                ) { index, conversation ->
                    ConversationLineRow(
                        conversation = conversation,
                        avatarBitmap = resolveConversationAvatarBitmap(conversation, uiState.avatarBitmaps),
                        highlightedUnreadIds = uiState.highlightedUnreadIds,
                        isSelected = conversation.conversationKey == selectedConversationKey,
                        cardIndex = index,
                        onClick = { onSelectConversation(conversation.conversationKey) },
                        onLongClick = { actionSheetTarget = conversation },
                    )
                    if (index < uiState.conversations.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 80.dp, end = 16.dp),
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationLineRow(
    conversation: ConversationSummary,
    avatarBitmap: Bitmap?,
    highlightedUnreadIds: Set<Long>,
    isSelected: Boolean,
    cardIndex: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val brand = LocalBrandColors.current
    val hasUnreadHighlight = conversation.unreadCount > 0 ||
        conversation.stackedPreviewMessages.any { !it.isRead || it.id in highlightedUnreadIds }
    val latestMsg = conversation.stackedPreviewMessages.lastOrNull()
    val previewLine = remember(latestMsg) {
        if (latestMsg == null) {
            ""
        } else {
            val prefix = latestMsg.subSender?.takeIf { it.isNotBlank() }?.let { "$it：" } ?: ""
            prefix + latestMsg.messageText.replace('\n', ' ')
        }
    }
    val rowBackgroundColor = when {
        isSelected && conversation.isGroupChat -> brand.groupContainer
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        conversation.isGroupChat && hasUnreadHighlight -> brand.groupContainer
        // 群組卡片使用不透明底色 + 明顯邊框，避免相鄰的群組卡片在深色模式下混在一起。
        conversation.isGroupChat -> brand.groupContainer.copy(alpha = 0.82f)
        hasUnreadHighlight -> brand.unreadCardContainer
        else -> MaterialTheme.colorScheme.surface
    }

    // 按壓回饋：輕微縮放（Material 3 Expressive 的 scale-feedback 規範 0.95–1.05）
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = appSpatialSpec(fast = true),
        label = "conversationRowPressScale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .background(rowBackgroundColor)
            // 群組卡片加上明顯邊框，讓相鄰的群組卡片之間有清楚的分隔線
            // （深色模式下若僅靠半透明底色，相鄰卡片會混在一起）。
            .then(
                if (conversation.isGroupChat) {
                    Modifier.border(
                        width = 1.dp,
                        color = brand.groupBorder.copy(alpha = 0.85f),
                        shape = RectangleShape,
                    )
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("conversation_card_$cardIndex"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (conversation.isGroupChat) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(if (hasUnreadHighlight) brand.unreadAccent else brand.groupAccent),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = if (conversation.isGroupChat) 12.dp else 16.dp,
                    end = 16.dp,
                    top = 11.dp,
                    bottom = 11.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Sender Avatar
            // 群組對話若已解析出最新發送者且沒有個人頭像，顯示該成員的名稱首字母，
            // 讓每則群組訊息仍可辨識來源，而不是全部共用群組預設圖。
            val groupLatestSender = if (conversation.isGroupChat) {
                conversation.stackedPreviewMessages.lastOrNull()
                    ?.subSender
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            } else {
                null
            }
            SenderAvatar(
                bitmap = avatarBitmap,
                senderName = groupLatestSender ?: conversation.senderName,
                source = conversation.source,
                isGroupChat = conversation.isGroupChat && groupLatestSender == null,
                size = 52.dp,
            )

            Spacer(modifier = Modifier.width(12.dp))

            // Middle: Sender Name (top) + Group origin indicator (if group) + Single Latest Message Line (bottom)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = conversation.senderName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (conversation.isGroupChat) {
                            brand.listGroupTitle
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (conversation.isGroupChat) {
                        Surface(
                            color = brand.listGroupBadgeContainer,
                            contentColor = brand.listGroupTitle,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .border(0.8.dp, brand.groupBorder, RoundedCornerShape(6.dp))
                                .testTag("group_badge_$cardIndex"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = "群組",
                                    tint = brand.groupAccent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "群組",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    if (!conversation.enhancedNotificationEnabled) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsOff,
                            contentDescription = "已靜音增強通知",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }

                if (conversation.isGroupChat) {
                    Text(
                        text = "來自群組：${conversation.senderName}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = brand.listGroupSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("group_origin_label_$cardIndex"),
                    )
                }

                Text(
                    text = previewLine,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (hasUnreadHighlight) FontWeight.Medium else FontWeight.Normal,
                    color = when {
                        hasUnreadHighlight -> brand.listUnreadText
                        conversation.isGroupChat -> brand.listMessageText
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Right: Timestamp (top) + Unread Count Badge & Total Count (bottom)
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = formatLineChatTimestamp(conversation.latestTimestamp),
                    style = MonoTimestampStyle,
                    color = if (conversation.isGroupChat) {
                        brand.listGroupSecondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    when {
                        conversation.unreadCount > 0 -> {
                            Surface(
                                color = LineUnreadBadgeRed,
                                contentColor = Color.White,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("unread_badge_$cardIndex"),
                            ) {
                                Text(
                                    text = "${conversation.unreadCount}",
                                    style = MonoCounterStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        hasUnreadHighlight -> {
                            Surface(
                                color = brand.unreadAccent,
                                contentColor = Color.White,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("latest_unread_badge_$cardIndex"),
                            ) {
                                Text(
                                    text = "新",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                        else -> {
                            Surface(
                                color = if (conversation.isGroupChat) {
                                    brand.groupAccent.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                contentColor = if (conversation.isGroupChat) {
                                    brand.onGroupContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("read_badge_$cardIndex"),
                            ) {
                                Text(
                                    text = "0",
                                    style = MonoCounterStyle.copy(fontSize = 11.sp),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = "共 ${conversation.totalMessageCount} 則",
                        style = MonoCounterStyle.copy(fontSize = 11.sp),
                        color = if (conversation.isGroupChat) {
                            brand.listGroupSecondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.testTag("total_count_$cardIndex"),
                    )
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
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current

    Surface(
        modifier = modifier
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
                    "當朋友在 LINE 或 LINE WORKS 連傳多句訊息時，這裡與通知列都會依序記錄，點擊聯絡人即可閱讀完整對話。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (!isFilteredOrSearching) {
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

/**
 * 群組對話優先用「最新一則訊息的發送者」個人頭像。
 *
 * 取不到個人頭像時回傳 null（而非退回群組預設圖），
 * 讓 [SenderAvatar] 改顯示該成員的名稱首字母，方便辨識是誰送的訊息。
 */
private fun resolveConversationAvatarBitmap(
    conversation: ConversationSummary,
    avatarBitmaps: Map<String, Bitmap>,
): Bitmap? {
    if (!conversation.isGroupChat) {
        return avatarBitmaps[conversation.conversationKey]
    }
    val latestMember = conversation.stackedPreviewMessages
        .lastOrNull()
        ?.subSender
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: return avatarBitmaps[conversation.conversationKey]
    val memberKey = AvatarStore.buildMemberAvatarKey(conversation.conversationKey, latestMember)
    val memberAliasKey = MessageRepository.buildConversationKey(conversation.source, latestMember)
    return avatarBitmaps[memberKey]
        ?: avatarBitmaps[memberAliasKey]
}
