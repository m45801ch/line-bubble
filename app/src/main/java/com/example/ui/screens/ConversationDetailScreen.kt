package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ripple
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSource
import com.example.data.AttachmentKind
import com.example.data.AvatarStore
import com.example.data.MessageRecord
import com.example.data.MessageRepository
import com.example.ui.components.AttachmentViewerDialog
import com.example.ui.components.CompactSwitch
import com.example.ui.components.DirectReplyBar
import com.example.ui.components.MessageAttachmentBubble
import com.example.ui.components.MessageLinkText
import com.example.ui.components.SenderAvatar
import com.example.ui.components.SourceBadge
import com.example.ui.components.rememberAttachmentFile
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoTimestampStyle
import com.example.ui.theme.appSpatialSpec
import java.text.SimpleDateFormat
import java.io.File
import java.util.Calendar
import java.util.Date
import java.util.Locale

private class LineIncomingBubbleShape(
    private val showTail: Boolean,
) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val tailWidth = if (showTail) with(density) { 7.dp.toPx() } else 0f
        val radius = with(density) { 18.dp.toPx() }
            .coerceAtMost(minOf((size.width - tailWidth) / 2f, size.height / 2f))
        val topLeftRadius = if (showTail) with(density) { 4.dp.toPx() } else radius

        val path = Path().apply {
            val left = tailWidth
            val right = size.width
            val top = 0f
            val bottom = size.height

            if (showTail) {
                moveTo(0f, with(density) { 3.dp.toPx() })
                quadraticTo(
                    tailWidth * 0.55f,
                    0f,
                    left + topLeftRadius,
                    top,
                )
            } else {
                moveTo(left + topLeftRadius, top)
            }

            lineTo(right - radius, top)
            arcTo(
                rect = Rect(right - 2 * radius, top, right, top + 2 * radius),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(right, bottom - radius)
            arcTo(
                rect = Rect(right - 2 * radius, bottom - 2 * radius, right, bottom),
                startAngleDegrees = 0f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(left + radius, bottom)
            arcTo(
                rect = Rect(left, bottom - 2 * radius, left + 2 * radius, bottom),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            if (showTail) {
                lineTo(left, with(density) { 12.dp.toPx() })
                quadraticTo(
                    tailWidth * 0.35f,
                    with(density) { 8.dp.toPx() },
                    0f,
                    with(density) { 3.dp.toPx() },
                )
            } else {
                lineTo(left, top + topLeftRadius)
                arcTo(
                    rect = Rect(left, top, left + 2 * topLeftRadius, top + 2 * topLeftRadius),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 90f,
                    forceMoveTo = false,
                )
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ConversationDetailScreen(
    messages: List<MessageRecord>,
    avatarBitmap: Bitmap? = null,
    avatarBitmaps: Map<String, Bitmap> = emptyMap(),
    highlightedUnreadIds: Set<Long> = emptySet(),
    enhancedNotificationEnabled: Boolean,
    showBackButton: Boolean,
    applyBottomNavInsets: Boolean,
    onBack: () -> Unit,
    onToggleEnhancedNotification: (Boolean) -> Unit,
    onDeleteConversation: () -> Unit,
    onOpenExternalChat: (AppSource, String) -> Unit,
    onMessageCopied: () -> Unit,
    replyActionLabel: String? = null,
    onSendDirectReply: ((String) -> Boolean)? = null,
    /**
     * 手動指派群組成員頭像。
     *
     * LINE 的群組通知不保證附帶成員個人頭像，因此提供手動設定：
     * 長按成員頭像（或上方成員 chip）即可從相簿選圖。
     */
    onSetMemberAvatar: ((memberName: String, bitmap: Bitmap) -> Unit)? = null,
    /** 刪除單一則訊息（長按訊息 → 功能框 → 刪除）。 */
    onDeleteMessage: ((MessageRecord) -> Unit)? = null,
    /** 分享訊息文字到其他 App（長按訊息 → 功能框 → 分享）。 */
    onShareMessage: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clipboard = LocalClipboardManager.current
    val brand = LocalBrandColors.current
    val listState = rememberLazyListState()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var viewerAttachment by remember { mutableStateOf<Pair<File, MessageRecord>?>(null) }

    val latest = messages.lastOrNull()
    val conversationKey = latest?.conversationKey
    val groupMembers = remember(messages) {
        messages.mapNotNull { it.subSender?.trim()?.takeIf { s -> s.isNotEmpty() } }.distinct()
    }
    val isGroup = messages.any { it.isGroupChat } || groupMembers.isNotEmpty()
    var selectedMember by remember(conversationKey) { mutableStateOf<String?>(null) }
    val activeMemberFilter = selectedMember?.takeIf { it in groupMembers }

    // ---- 長按訊息功能框（複製／截圖／刪除）----
    var actionMessage by remember { mutableStateOf<MessageRecord?>(null) }
    var deleteTargetMessage by remember { mutableStateOf<MessageRecord?>(null) }
    var screenshotSelection by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var listOriginInWindow by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var listSizeInWindow by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var capturingScreenshot by remember { mutableStateOf(false) }
    val rootView = androidx.compose.ui.platform.LocalView.current.rootView
    val screenshotScope = androidx.compose.runtime.rememberCoroutineScope()
    val screenshotContext = androidx.compose.ui.platform.LocalContext.current

    // 手動指派成員頭像：記錄「正在等待選圖」的成員，選圖後解碼並存檔。
    val appContext = androidx.compose.ui.platform.LocalContext.current
    var pendingAvatarMember by remember { mutableStateOf<String?>(null) }
    val avatarPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val member = pendingAvatarMember
        pendingAvatarMember = null
        if (uri != null && member != null && onSetMemberAvatar != null) {
            val bmp = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    android.graphics.BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()
            if (bmp != null) {
                onSetMemberAvatar.invoke(member, bmp)
            }
        }
    }
    val launchAvatarPicker: (String) -> Unit = { member ->
        if (onSetMemberAvatar != null) {
            pendingAvatarMember = member
            avatarPickerLauncher.launch(
                androidx.activity.result.PickVisualMediaRequest(
                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        }
    }
    val displayedMessages = remember(messages, activeMemberFilter) {
        if (activeMemberFilter == null) {
            messages
        } else {
            messages.filter { it.subSender?.trim() == activeMemberFilter }
        }
    }

    val canvasColor = if (isGroup) brand.chatCanvasGroup else brand.chatCanvasPersonal

    LaunchedEffect(displayedMessages.size, activeMemberFilter) {
        if (displayedMessages.isNotEmpty()) {
            listState.animateScrollToItem(displayedMessages.lastIndex)
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("刪除此對話的本機紀錄？") },
            text = { Text("這只會清除儲存在本機的預覽歷史，不會影響 LINE 或 LINE WORKS 內的原始聊天室。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteConversation()
                    },
                ) {
                    Text("刪除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消")
                }
            },
        )
    }

    // 長按訊息後的功能框：複製 / 截圖 / 分享 / 刪除
    val messageForActions = actionMessage
    if (messageForActions != null) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { actionMessage = null },
        ) {
            com.example.ui.components.MessageActionsCard(
                onCopy = {
                    clipboard.setText(AnnotatedString(messageForActions.messageText))
                    onMessageCopied()
                    actionMessage = null
                },
                onScreenshot = {
                    val inset = 16f
                    screenshotSelection = androidx.compose.ui.geometry.Rect(
                        inset,
                        inset,
                        (listSizeInWindow.width.toFloat() - inset).coerceAtLeast(inset + 120f),
                        (listSizeInWindow.height.toFloat() - inset).coerceAtLeast(inset + 120f),
                    )
                    actionMessage = null
                },
                onShare = {
                    onShareMessage?.invoke(messageForActions.messageText)
                    actionMessage = null
                },
                onDelete = {
                    deleteTargetMessage = messageForActions
                    actionMessage = null
                },
            )
        }
    }

    // 刪除單則訊息的確認
    val deleteTarget = deleteTargetMessage
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteTargetMessage = null },
            title = { Text("刪除這則訊息？") },
            text = {
                Text("只會從本機的預覽紀錄移除，不會影響 LINE 或 LINE WORKS 內的原始訊息。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTargetMessage = null
                        onDeleteMessage?.invoke(deleteTarget)
                    },
                    modifier = Modifier.testTag("confirm_delete_message"),
                ) {
                    Text("刪除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetMessage = null }) {
                    Text("取消")
                }
            },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(canvasColor),
    ) {
        // LINE-style Chatroom Top Bar
        // 群組頂欄使用不透明底色 + 底部分隔線，避免與聊天畫布的顏色混在一起。
        Surface(
            color = if (isGroup) {
                brand.groupContainer
            } else {
                canvasColor.copy(alpha = 0.94f)
            },
            tonalElevation = 0.dp,
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("detail_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = if (isGroup) brand.onGroupContainer else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    if (latest != null) {
                        SenderAvatar(
                            bitmap = avatarBitmap,
                            senderName = latest.senderName,
                            source = latest.source,
                            isGroupChat = isGroup,
                            size = 40.dp,
                            modifier = Modifier.testTag("detail_sender_avatar"),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = latest?.senderName ?: "對話預覽",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isGroup) {
                                    // 頂欄底色是群組容器（非氣泡底），使用專用的高對比文字色
                                    brand.detailHeaderTitle
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (latest != null && !isGroup) {
                                SourceBadge(source = latest.source)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isGroup && latest != null) {
                                Surface(
                                    color = brand.groupSecondaryContainer,
                                    contentColor = brand.detailHeaderTitle,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.border(
                                        width = 0.8.dp,
                                        color = brand.groupBorder,
                                        shape = RoundedCornerShape(6.dp),
                                    ),
                                ) {
                                    Text(
                                        text = "群組",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Text(
                                text = if (isGroup && latest != null) {
                                    if (activeMemberFilter != null) {
                                        "${activeMemberFilter}：${displayedMessages.size} 則（共 ${messages.size} 則）"
                                    } else {
                                        // 群組名稱已在標題顯示，這裡只顯示目前訊息數量
                                        "共 ${messages.size} 則"
                                    }
                                } else {
                                    "共 ${messages.size} 則"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isGroup) {
                                    brand.detailHeaderSecondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (latest != null) {
                        // 「增強通知」開關已統一至左側選單的「個別聊天控制」頁，
                        // 此處僅顯示目前狀態（唯讀），不再重複提供設定入口。
                        if (!enhancedNotificationEnabled) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .testTag("detail_enhanced_off_badge"),
                            ) {
                                Text(
                                    text = "增強已關閉",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }

                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("detail_delete_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_delete_conversation),
                                tint = if (isGroup) brand.detailHeaderSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (isGroup && groupMembers.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Groups,
                            contentDescription = null,
                            tint = brand.detailHeaderSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "群組成員：",
                            style = MaterialTheme.typography.labelSmall,
                            color = brand.detailHeaderSecondary,
                        )
                        Surface(
                            color = if (activeMemberFilter == null) brand.groupAccent else brand.groupSecondaryContainer,
                            contentColor = if (activeMemberFilter == null) Color.White else brand.groupSecondaryText,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .border(
                                    width = 0.8.dp,
                                    color = if (activeMemberFilter == null) brand.groupAccent else brand.groupBorder,
                                    shape = RoundedCornerShape(999.dp),
                                )
                                .clickable { selectedMember = null }
                                .testTag("member_filter_all"),
                        ) {
                            Text(
                                text = "全部",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (activeMemberFilter == null) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        groupMembers.forEach { member ->
                            val isMemberSelected = activeMemberFilter == member
                            val memberChipBitmap = latest?.let {
                                com.example.ui.components.resolveGroupMemberAvatar(
                                    avatarBitmaps = avatarBitmaps,
                                    conversationKey = it.conversationKey,
                                    source = it.source,
                                    memberName = member,
                                )
                            }
                            Surface(
                                color = if (isMemberSelected) brand.groupAccent else brand.groupSecondaryContainer,
                                contentColor = if (isMemberSelected) Color.White else brand.groupSecondaryText,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .border(
                                        width = 0.8.dp,
                                        color = if (isMemberSelected) brand.groupAccent else brand.groupBorder,
                                        shape = RoundedCornerShape(999.dp),
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            selectedMember = if (isMemberSelected) null else member
                                        },
                                        // 長按成員 chip → 從相簿指派該成員的頭像
                                        onLongClick = { launchAvatarPicker(member) },
                                    )
                                    .testTag("member_filter_$member"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        start = if (memberChipBitmap != null) 5.dp else 9.dp,
                                        end = 9.dp,
                                        top = 3.dp,
                                        bottom = 3.dp,
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    if (memberChipBitmap != null && !memberChipBitmap.isRecycled) {
                                        Image(
                                            bitmap = memberChipBitmap.asImageBitmap(),
                                            contentDescription = member,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape),
                                        )
                                    }
                                    Text(
                                        text = member,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isMemberSelected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = if (isGroup) 1.2.dp else 0.7.dp,
                    color = if (isGroup) {
                        brand.groupBorder
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    },
                )
            }
        }

        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "請從左側選擇一筆對話以檢視完整訊息紀錄",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val source = latest!!.source
            val accent = when {
                isGroup -> brand.groupAccent
                source == AppSource.LINE -> brand.lineAccent
                else -> brand.worksAccent
            }
            val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

            // 訊息列表外層 Box：同時承載「截圖選取框」覆蓋層，
            // 並記錄列表在視窗中的位置，供截圖時換算擷取區域。
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        listOriginInWindow = it.positionInWindow()
                        listSizeInWindow = it.size
                    },
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasColor),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    items = displayedMessages,
                    key = { _, msg -> msg.id },
                ) { index, msg ->
                    val prev = displayedMessages.getOrNull(index - 1)
                    val isNewDay = prev == null || !isSameDay(prev.timestamp, msg.timestamp)
                    val currentAuthor = msg.subSender?.takeIf { it.isNotBlank() } ?: msg.senderName
                    val prevAuthor = prev?.let { it.subSender?.takeIf { s -> s.isNotBlank() } ?: it.senderName }
                    val isFirstInBurst = isNewDay ||
                        prevAuthor != currentAuthor ||
                        (msg.timestamp - prev.timestamp) > 120_000L

                    val isMsgUnread = !msg.isRead || msg.id in highlightedUnreadIds
                    val isMsgGroup = msg.isGroupChat || !msg.subSender.isNullOrBlank() || isGroup

                    if (isNewDay) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                color = Color(0xB31E1B2E),
                                contentColor = Color.White,
                                shape = RoundedCornerShape(999.dp),
                            ) {
                                Text(
                                    text = formatDateDivider(msg.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    val rowMemberName = msg.subSender?.trim()?.takeIf { it.isNotEmpty() }
                    // 群組成員優先顯示個人大頭貼；抓不到時「不」退回群組預設圖，
                    // 而是留空讓 SenderAvatar 改顯示成員名稱首字母，避免所有成員長得一樣。
                    val rowAvatarBitmap = if (isMsgGroup && rowMemberName != null) {
                        com.example.ui.components.resolveGroupMemberAvatar(
                            avatarBitmaps = avatarBitmaps,
                            conversationKey = msg.conversationKey,
                            source = msg.source,
                            memberName = rowMemberName,
                        )
                    } else {
                        avatarBitmap
                    }

                    val rowAttachmentFile = rememberAttachmentFile(msg.attachmentPath)

                    LineChatBubbleRow(
                        msg = msg,
                        avatarBitmap = rowAvatarBitmap,
                        isGroup = isMsgGroup,
                        isFirstInBurst = isFirstInBurst,
                        isMsgUnread = isMsgUnread,
                        formattedTime = timeFormatter.format(Date(msg.timestamp)),
                        // 長按訊息 → 顯示功能框（複製文字／截圖／刪除）
                        onRequestActions = { actionMessage = msg },
                        onOpenAttachment = if (rowAttachmentFile != null) {
                            { viewerAttachment = rowAttachmentFile to msg }
                        } else {
                            null
                        },
                        // 長按成員頭像 → 從相簿指派該成員的頭像
                        onLongPressAvatar = if (isMsgGroup && rowMemberName != null) {
                            { launchAvatarPicker(rowMemberName) }
                        } else {
                            null
                        },
                    )
                }
            }

                // 截圖選取框覆蓋層（擷取瞬間會暫時隱藏，避免被拍進圖片）
                val selection = screenshotSelection
                if (selection != null && !capturingScreenshot) {
                    com.example.ui.components.ScreenshotSelectionOverlay(
                        initialRect = selection,
                        onCancel = { screenshotSelection = null },
                        onConfirm = { rect ->
                            capturingScreenshot = true
                            screenshotScope.launch {
                                // 等兩個 frame，確保覆蓋層已從畫面移除再擷取
                                androidx.compose.runtime.withFrameNanos { }
                                androidx.compose.runtime.withFrameNanos { }
                                val origin = listOriginInWindow
                                val region = android.graphics.Rect(
                                    (origin.x + rect.left).toInt(),
                                    (origin.y + rect.top).toInt(),
                                    (origin.x + rect.right).toInt(),
                                    (origin.y + rect.bottom).toInt(),
                                )
                                val bmp = com.example.ui.components.MessageScreenshot
                                    .captureRegion(rootView, region)
                                val saved = bmp?.let {
                                    com.example.ui.components.MessageScreenshot
                                        .saveToGallery(screenshotContext, it)
                                }
                                screenshotSelection = null
                                capturingScreenshot = false
                                android.widget.Toast.makeText(
                                    screenshotContext,
                                    if (saved != null) "截圖已儲存" else "截圖失敗",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Direct Reply Bar (only when the source notification provides a reply action)
            if (replyActionLabel != null && onSendDirectReply != null) {
                DirectReplyBar(
                    accentColor = accent,
                    replyActionLabel = replyActionLabel,
                    enabled = true,
                    onSend = { text ->
                        val ok = onSendDirectReply(text)
                        if (!ok) {
                            onMessageCopied()
                        }
                    },
                    modifier = Modifier.then(
                        if (applyBottomNavInsets) Modifier.navigationBarsPadding() else Modifier,
                    ),
                )
            }

            // Bottom CTA Bar to Jump into LINE / LINE WORKS
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (applyBottomNavInsets) Modifier.navigationBarsPadding() else Modifier)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Button(
                            onClick = { onOpenExternalChat(source, latest.packageName) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("open_external_chat_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = Color.White,
                            ),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                text = if (source == AppSource.LINE) {
                                    stringResource(R.string.action_open_line)
                                } else {
                                    stringResource(R.string.action_open_works)
                                },
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    viewerAttachment?.let { (file, _) ->
        AttachmentViewerDialog(
            file = file,
            onDismiss = { viewerAttachment = null },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LineChatBubbleRow(
    msg: MessageRecord,
    avatarBitmap: Bitmap?,
    isGroup: Boolean,
    isFirstInBurst: Boolean,
    isMsgUnread: Boolean,
    formattedTime: String,
    onRequestActions: () -> Unit,
    onOpenAttachment: (() -> Unit)? = null,
    /** 長按成員頭像 → 手動指派該成員的頭像（僅群組成員可用）。 */
    onLongPressAvatar: (() -> Unit)? = null,
) {
    val brand = LocalBrandColors.current
    val bubbleShape = remember(isFirstInBurst) { LineIncomingBubbleShape(showTail = isFirstInBurst) }
    val bubbleBackground = when {
        isMsgUnread -> brand.unreadMessageContainer
        isGroup -> brand.groupMessageBubble
        else -> brand.chatBubbleIncoming
    }
    val bubbleTextColor = when {
        isMsgUnread -> brand.onUnreadContainer
        isGroup -> brand.groupMessageText
        else -> brand.chatBubbleOnIncoming
    }
    val avatarSlotSize = 36.dp

    // 按壓回饋：氣泡輕微縮放（Material 3 Expressive scale-feedback 規範）
    val bubbleInteractionSource = remember { MutableInteractionSource() }
    val bubblePressed by bubbleInteractionSource.collectIsPressedAsState()
    val bubblePressScale by animateFloatAsState(
        targetValue = if (bubblePressed) 0.97f else 1f,
        animationSpec = appSpatialSpec(fast = true),
        label = "chatBubblePressScale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (isFirstInBurst) 6.dp else 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Left: Avatar shown ONLY on first bubble of consecutive burst (just like LINE!)
        // Inside a group chat, show the individual member's personal avatar (never the group icon) when sender is known.
        if (isFirstInBurst) {
            val memberName = msg.subSender?.trim()?.takeIf { it.isNotEmpty() }
            val showPersonalStyleAvatar = !isGroup || memberName != null
            val avatarModifier = if (onLongPressAvatar != null && memberName != null) {
                Modifier
                    .testTag("chat_row_avatar_${msg.id}")
                    .combinedClickable(
                        onClick = {},
                        onLongClick = onLongPressAvatar,
                    )
            } else {
                Modifier.testTag("chat_row_avatar_${msg.id}")
            }
            SenderAvatar(
                bitmap = avatarBitmap,
                senderName = memberName ?: msg.senderName,
                source = msg.source,
                isGroupChat = !showPersonalStyleAvatar,
                size = avatarSlotSize,
                modifier = avatarModifier,
            )
        } else {
            Spacer(modifier = Modifier.width(avatarSlotSize))
        }

        Spacer(modifier = Modifier.width(6.dp))

        Column(
            modifier = Modifier.weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (isGroup && isFirstInBurst) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    if (!msg.subSender.isNullOrBlank()) {
                        Text(
                            text = msg.subSender,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = brand.groupSecondaryText,
                        )
                    }
                    Surface(
                        color = brand.groupSecondaryContainer,
                        contentColor = brand.groupSecondaryText,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .border(0.7.dp, brand.groupBorder, RoundedCornerShape(999.dp))
                            .testTag("detail_group_origin_badge"),
                    ) {
                        Text(
                            text = "來自群組：${msg.senderName}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                val attachmentFile = rememberAttachmentFile(msg.attachmentPath)
                val isStickerAttachment = msg.attachmentKind == AttachmentKind.STICKER &&
                    attachmentFile != null
                val hidesPlaceholderText = attachmentFile != null &&
                    msg.messageText.trim() in attachmentPlaceholderTexts

                if (isStickerAttachment) {
                    // Stickers keep their transparency: no bubble background, no border.
                    Box(
                        modifier = Modifier
                            .combinedClickable(
                                onClick = {},
                                onLongClick = onRequestActions,
                            )
                            .testTag("chat_bubble_${msg.id}"),
                    ) {
                        MessageAttachmentBubble(
                            msg = msg,
                            file = attachmentFile,
                            onOpen = { onOpenAttachment?.invoke() },
                            modifier = Modifier.testTag("chat_attachment_${msg.id}"),
                        )
                    }
                } else {
                    // LINE-style Speech Bubble
                    Box(
                        modifier = Modifier
                            .widthIn(max = 264.dp)
                            .graphicsLayer { scaleX = bubblePressScale; scaleY = bubblePressScale }
                            .shadow(elevation = 1.2.dp, shape = bubbleShape, clip = false)
                            .clip(bubbleShape)
                            .background(bubbleBackground)
                            .then(
                                when {
                                    isMsgUnread -> Modifier.border(1.dp, brand.unreadBorder, bubbleShape)
                                    isGroup -> Modifier.border(1.dp, brand.groupBorder, bubbleShape)
                                    // 個人氣泡也加上淡綠邊框，讓白色氣泡在淡綠畫布上清晰可辨
                                    else -> Modifier.border(
                                        0.8.dp,
                                        brand.groupBorder.copy(alpha = 0.5f),
                                        bubbleShape,
                                    )
                                },
                            )
                            .combinedClickable(
                                interactionSource = bubbleInteractionSource,
                                indication = ripple(),
                                // 點擊處理交由內層 MessageLinkText 統一負責
                                //（點連結開瀏覽器、點其餘或長按皆複製），
                                // 外層不攔截，避免兩層手勢互相搶奪。
                                onClick = {},
                                onLongClick = onRequestActions,
                            )
                            .padding(
                                start = if (isFirstInBurst) 19.dp else 13.dp,
                                end = 13.dp,
                                top = 8.dp,
                                bottom = 8.dp,
                            )
                            .testTag("chat_bubble_${msg.id}"),
                    ) {
                        if (attachmentFile != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                MessageAttachmentBubble(
                                    msg = msg,
                                    file = attachmentFile,
                                    onOpen = { onOpenAttachment?.invoke() },
                                    modifier = Modifier.testTag("chat_attachment_${msg.id}"),
                                )
                                if (!hidesPlaceholderText && msg.messageText.isNotBlank()) {
                                    MessageLinkText(
                                        text = msg.messageText,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 15.sp,
                                            lineHeight = 21.sp,
                                        ),
                                        color = bubbleTextColor,
                                        linkColor = brand.linkText,
                                        onLongPressText = onRequestActions,
                                        modifier = Modifier.testTag("chat_bubble_text_${msg.id}"),
                                    )
                                }
                            }
                        } else {
                            MessageLinkText(
                                text = msg.messageText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp,
                                ),
                                color = bubbleTextColor,
                                linkColor = brand.linkText,
                                onLongPressText = onRequestActions,
                                modifier = Modifier.testTag("chat_bubble_text_${msg.id}"),
                            )
                        }
                    }
                }

                // Bottom-right Timestamp (and unread indicator above time, mirroring LINE's layout)
                Column(
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    modifier = Modifier.padding(bottom = 2.dp),
                ) {
                    if (isMsgUnread) {
                        Text(
                            text = "最新",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = brand.unreadAccent,
                        )
                    }
                    Text(
                        text = formattedTime,
                        style = MonoTimestampStyle.copy(fontSize = 11.sp),
                        color = if (isGroup) {
                            brand.groupSecondaryText.copy(alpha = 0.88f)
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        },
                    )
                }
            }
        }
    }
}

private val attachmentPlaceholderTexts = setOf(
    "照片",
    "圖片",
    "相片",
    "影像",
    "貼圖",
    "表情貼",
    "Photo",
    "Image",
    "Sticker",
)

private fun isSameDay(t1: Long, t2: Long): Boolean {    val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
    val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

private fun formatDateDivider(timestamp: Long): String {
    val msgCal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val nowCal = Calendar.getInstance()
    val sameDay = msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) &&
        msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
    if (sameDay) {
        return "今天"
    }
    return SimpleDateFormat("M月d日 (E)", Locale.TRADITIONAL_CHINESE).format(Date(timestamp))
}
