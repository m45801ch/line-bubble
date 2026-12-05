package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppSource
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.SwipeDirection
import com.example.service.ActiveBubbleState
import com.example.ui.components.InteractiveFloatingBubble
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle
import kotlin.math.roundToInt

@Composable
fun BubbleSettingsScreen(
    bubblePrefs: BubblePreferences,
    hasOverlayPermission: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onToggleBubbleEnabled: (Boolean) -> Unit,
    onToggleShowMessageContent: (Boolean) -> Unit,
    onMessageAutoHideSecondsChange: (Int) -> Unit,
    onBubbleSizeChange: (Int) -> Unit,
    onOpacityChange: (Int) -> Unit,
    onFadeAfterSecondsChange: (Int) -> Unit,
    onFadedOpacityChange: (Int) -> Unit,
    onToggleEdgeDockEnabled: (Boolean) -> Unit,
    onEdgeDockIdleSecondsChange: (Int) -> Unit,
    onDockedOpacityChange: (Int) -> Unit,
    onDockedSizeChange: (Int) -> Unit,
    onAutoHideSecondsChange: (Int) -> Unit,
    onToggleSeparatePerSender: (Boolean) -> Unit,
    onTapActionChange: (BubbleSwipeAction) -> Unit,
    onSwipeActionChange: (SwipeDirection, BubbleSwipeAction) -> Unit,
    onTriggerSystemTestBubble: () -> Unit,
    onTriggerMultiSenderTestBubble: () -> Unit,
    onSandboxSwipeFeedback: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    var editingDirection by remember { mutableStateOf<SwipeDirection?>(null) }
    var editingTapAction by remember { mutableStateOf(false) }
    var sandboxBubbleVisible by remember { mutableStateOf(true) }
    var sandboxShowOverride by remember { mutableStateOf<Boolean?>(null) }
    var sandboxOffsetXDp by remember { mutableStateOf(28f) }
    var sandboxOffsetYDp by remember { mutableStateOf(44f) }
    var sandboxEdgeDocked by remember { mutableStateOf(false) }
    var sandboxDockedRight by remember { mutableStateOf(false) }
    var sandboxResetKey by remember { mutableIntStateOf(0) }

    val sandboxState = remember(
        sandboxResetKey,
        sandboxShowOverride,
        sandboxOffsetXDp,
        sandboxOffsetYDp,
        sandboxEdgeDocked,
        sandboxDockedRight,
    ) {
        ActiveBubbleState(
            conversationKey = "SANDBOX:林小安",
            source = AppSource.LINE,
            senderName = "林小安",
            packageName = AppSource.LINE.primaryPackageName,
            latestMessage = "我穿藍色外套，在二號出口等你！",
            subSender = null,
            unreadCount = 3,
            avatarBitmap = null,
            timestamp = 1_700_000_000_000L + sandboxResetKey,
            showMessageOverride = sandboxShowOverride,
            offsetXDp = sandboxOffsetXDp,
            offsetYDp = sandboxOffsetYDp,
            isEdgeDocked = sandboxEdgeDocked,
            dockedRightEdge = sandboxDockedRight,
        )
    }

    editingDirection?.let { direction ->
        ActionPickerDialog(
            title = "${direction.arrow} 設定「${direction.label}」功能",
            currentAction = bubblePrefs.actionFor(direction),
            onSelect = { chosen ->
                onSwipeActionChange(direction, chosen)
                editingDirection = null
            },
            onDismiss = { editingDirection = null },
        )
    }

    if (editingTapAction) {
        ActionPickerDialog(
            title = "設定「點擊小氣泡」功能",
            currentAction = bubblePrefs.tapAction,
            onSelect = { chosen ->
                onTapActionChange(chosen)
                editingTapAction = false
            },
            onDismiss = { editingTapAction = false },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.nav_bubble),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "支援自由拖拽位置、自訂大小、閒置貼邊隱藏與多發送者獨立氣泡",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 1. Overlay Permission Status Card
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = if (hasOverlayPermission) {
                            brand.lineAccent.copy(alpha = 0.45f)
                        } else {
                            brand.onWarningContainer.copy(alpha = 0.25f)
                        },
                        shape = RoundedCornerShape(18.dp),
                    ),
                color = if (hasOverlayPermission) brand.lineContainer else brand.warningContainer,
                contentColor = if (hasOverlayPermission) brand.onLineContainer else brand.onWarningContainer,
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (hasOverlayPermission) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Layers
                            },
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasOverlayPermission) {
                                    "已授權「顯示在其他應用程式上層」"
                                } else {
                                    "尚未授權懸浮視窗權限"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (hasOverlayPermission) {
                                    "收到 LINE / LINE WORKS 新訊息時，會在任何畫面彈出小氣泡。"
                                } else {
                                    "開啟權限後，小氣泡就能在使用其他 App 時直接浮現於畫面上。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    if (!hasOverlayPermission) {
                        Button(
                            onClick = onRequestOverlayPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("grant_overlay_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.action_grant_overlay))
                        }
                    }
                }
            }
        }

        // 2. Live Interactive Bubble Sandbox
        item {
            BubbleSectionCard(title = "即時氣泡互動預覽") {
                Text(
                    text = "按住拖移可自由擺放到任意位置；快速輕撥可測試四向滑動動作；閒置後會貼近螢幕邊緣，點擊邊緣提示即可呼出。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(12.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f))
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(16.dp),
                        )
                        .padding(10.dp),
                ) {
                    val containerW = maxWidth.value
                    val containerH = maxHeight.value

                    if (sandboxBubbleVisible) {
                        InteractiveFloatingBubble(
                            state = sandboxState,
                            preferences = bubblePrefs,
                            maxContainerWidthDp = containerW,
                            maxContainerHeightDp = containerH,
                            onPositionChanged = { xDp, yDp ->
                                sandboxOffsetXDp = xDp
                                sandboxOffsetYDp = yDp
                            },
                            onEdgeDock = { dockRight ->
                                sandboxDockedRight = dockRight
                                sandboxEdgeDocked = true
                            },
                            onTapEdgeHandle = {
                                sandboxEdgeDocked = false
                                sandboxResetKey++
                            },
                            onSwipeAction = { dir, action ->
                                when (action) {
                                    BubbleSwipeAction.CLOSE_BUBBLE,
                                    BubbleSwipeAction.MARK_READ_AND_DISMISS,
                                    BubbleSwipeAction.OPEN_CHAT,
                                    BubbleSwipeAction.OPEN_SOURCE_APP,
                                    BubbleSwipeAction.OPEN_PREVIEW_APP,
                                    -> {
                                        sandboxBubbleVisible = false
                                        onSandboxSwipeFeedback("${dir.label}觸發「${action.label}」")
                                    }

                                    BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW -> {
                                        val cur = sandboxShowOverride ?: bubblePrefs.showMessageContent
                                        sandboxShowOverride = !cur
                                        onSandboxSwipeFeedback("${dir.label}已切換訊息預覽顯示")
                                    }

                                    BubbleSwipeAction.NONE -> {
                                        onSandboxSwipeFeedback("${dir.label}目前設為無動作")
                                    }
                                }
                            },
                            onTapBubble = {
                                when (val tapAct = bubblePrefs.tapAction) {
                                    BubbleSwipeAction.CLOSE_BUBBLE,
                                    BubbleSwipeAction.MARK_READ_AND_DISMISS,
                                    BubbleSwipeAction.OPEN_CHAT,
                                    BubbleSwipeAction.OPEN_SOURCE_APP,
                                    BubbleSwipeAction.OPEN_PREVIEW_APP,
                                    -> {
                                        sandboxBubbleVisible = false
                                        onSandboxSwipeFeedback("點擊氣泡觸發「${tapAct.label}」")
                                    }

                                    BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW -> {
                                        val cur = sandboxShowOverride ?: bubblePrefs.showMessageContent
                                        sandboxShowOverride = !cur
                                        onSandboxSwipeFeedback("點擊氣泡已切換訊息預覽顯示")
                                    }

                                    BubbleSwipeAction.NONE -> {
                                        onSandboxSwipeFeedback("點擊氣泡目前設為無動作")
                                    }
                                }
                            },
                            onAutoHidden = {
                                sandboxBubbleVisible = false
                            },
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "預覽氣泡已隱藏或關閉",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    sandboxShowOverride = null
                                    sandboxEdgeDocked = false
                                    sandboxOffsetXDp = 28f
                                    sandboxOffsetYDp = 44f
                                    sandboxResetKey++
                                    sandboxBubbleVisible = true
                                },
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Text("重新顯示預覽氣泡")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            sandboxShowOverride = null
                            sandboxEdgeDocked = false
                            sandboxOffsetXDp = 28f
                            sandboxOffsetYDp = 44f
                            sandboxResetKey++
                            sandboxBubbleVisible = true
                            onTriggerSystemTestBubble()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("trigger_bubble_test_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("單人氣泡測試", style = MaterialTheme.typography.labelMedium)
                    }

                    OutlinedButton(
                        onClick = {
                            sandboxEdgeDocked = false
                            sandboxResetKey++
                            sandboxBubbleVisible = true
                            onTriggerMultiSenderTestBubble()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("trigger_multi_bubble_test_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("雙發送者測試", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        sandboxBubbleVisible = true
                        sandboxDockedRight = (sandboxOffsetXDp > 120f)
                        sandboxEdgeDocked = !sandboxEdgeDocked
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("toggle_sandbox_dock_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = if (sandboxEdgeDocked) "從邊緣呼出預覽氣泡" else "預覽貼邊收合外觀（大小與透明度）",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        // 3. Basic Display & Message Content Toggles
        item {
            BubbleSectionCard(title = "顯示與內容設定") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BubbleChart,
                            contentDescription = null,
                            tint = brand.lineAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "收到 LINE 訊息時彈出小氣泡",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "顯示傳送人預設大頭貼與來源標記",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Switch(
                        checked = bubblePrefs.bubbleEnabled,
                        onCheckedChange = onToggleBubbleEnabled,
                        modifier = Modifier.testTag("switch_bubble_enabled"),
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "顯示傳入訊息內容",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "關閉後氣泡僅顯示大頭貼與未讀數，保護旁人窺視隱私",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = bubblePrefs.showMessageContent,
                        onCheckedChange = {
                            sandboxShowOverride = null
                            onToggleShowMessageContent(it)
                        },
                        modifier = Modifier.testTag("switch_bubble_show_message"),
                    )
                }

                AnimatedVisibility(visible = bubblePrefs.showMessageContent) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "訊息內容幾秒後自動隱藏",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (bubblePrefs.messageAutoHideSeconds == 0) {
                                    "持續顯示"
                                } else {
                                    "${bubblePrefs.messageAutoHideSeconds} 秒後"
                                },
                                style = MonoCounterStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = "僅自動隱藏氣泡旁的文字訊息，圓形小氣泡會繼續保留（與整個氣泡隱藏分開設定）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(0, 3, 5, 8, 12, 15).forEach { sec ->
                                FilterChip(
                                    selected = bubblePrefs.messageAutoHideSeconds == sec,
                                    onClick = {
                                        sandboxResetKey++
                                        onMessageAutoHideSecondsChange(sec)
                                    },
                                    label = {
                                        Text(if (sec == 0) "不隱藏訊息" else "${sec} 秒")
                                    },
                                    modifier = Modifier.testTag("message_auto_hide_chip_$sec"),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "不同發送者各自顯示獨立小氣泡",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (bubblePrefs.separateBubblesPerSender) {
                                "每位傳訊聯絡人或群組會各自擁有獨立氣泡，互不覆蓋"
                            } else {
                                "所有新進訊息共用單一氣泡並依序替換更新"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = bubblePrefs.separateBubblesPerSender,
                        onCheckedChange = onToggleSeparatePerSender,
                        modifier = Modifier.testTag("switch_separate_bubbles_per_sender"),
                    )
                }
            }
        }

        // 4. Size, Opacity & Timed Fade / Edge Dock / Auto-Hide Settings
        item {
            BubbleSectionCard(title = "大小、透明度與閒置貼邊／隱藏") {
                // Bubble Size Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "氣泡大小",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "${bubblePrefs.bubbleSizeDp} dp",
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = bubblePrefs.bubbleSizeDp.toFloat(),
                    onValueChange = { onBubbleSizeChange((it / 4f).roundToInt() * 4) },
                    valueRange = 44f..88f,
                    modifier = Modifier.testTag("slider_bubble_size"),
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                // Base Opacity Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "氣泡不透明度",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "${bubblePrefs.bubbleOpacityPercent}%",
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = bubblePrefs.bubbleOpacityPercent.toFloat(),
                    onValueChange = { onOpacityChange((it / 5f).roundToInt() * 5) },
                    valueRange = 20f..100f,
                    modifier = Modifier.testTag("slider_bubble_opacity"),
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                // Fade After N Seconds
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "顯示幾秒後變為透明",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (bubblePrefs.fadeAfterSeconds == 0) "不變透明" else "${bubblePrefs.fadeAfterSeconds} 秒後",
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0, 2, 4, 6, 10).forEach { sec ->
                        FilterChip(
                            selected = bubblePrefs.fadeAfterSeconds == sec,
                            onClick = { onFadeAfterSecondsChange(sec) },
                            label = {
                                Text(if (sec == 0) "不變透明" else "${sec} 秒")
                            },
                        )
                    }
                }

                AnimatedVisibility(visible = bubblePrefs.fadeAfterSeconds > 0) {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "變透明後的不透明度",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${bubblePrefs.fadedOpacityPercent}%",
                                style = MonoCounterStyle,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Slider(
                            value = bubblePrefs.fadedOpacityPercent.toFloat(),
                            onValueChange = { onFadedOpacityChange((it / 5f).roundToInt() * 5) },
                            valueRange = 10f..80f,
                            modifier = Modifier.testTag("slider_faded_opacity"),
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                // Independent Idle Edge-Dock Toggle + Idle Timer + Docked Opacity & Size
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "閒置時自動貼邊隱藏",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "開啟後閒置一段時間會收合到手機左右邊緣，點擊邊緣提示可呼出",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = bubblePrefs.edgeDockEnabled,
                        onCheckedChange = onToggleEdgeDockEnabled,
                        modifier = Modifier.testTag("switch_edge_dock_enabled"),
                    )
                }

                AnimatedVisibility(visible = bubblePrefs.edgeDockEnabled) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "閒置幾秒後貼邊",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${bubblePrefs.edgeDockIdleSeconds} 秒後",
                                style = MonoCounterStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            listOf(1, 3, 6, 10, 15, 20).forEach { sec ->
                                FilterChip(
                                    selected = bubblePrefs.edgeDockIdleSeconds == sec,
                                    onClick = { onEdgeDockIdleSecondsChange(sec) },
                                    label = { Text("${sec} 秒") },
                                    modifier = Modifier.testTag("edge_dock_chip_$sec"),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Docked Opacity Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "貼邊後的不透明度",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${bubblePrefs.dockedOpacityPercent}%",
                                style = MonoCounterStyle,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Slider(
                            value = bubblePrefs.dockedOpacityPercent.toFloat(),
                            onValueChange = { onDockedOpacityChange((it / 5f).roundToInt() * 5) },
                            valueRange = 15f..100f,
                            modifier = Modifier.testTag("slider_docked_opacity"),
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        // Docked Tab Size Slider
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "貼邊後的大小",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${bubblePrefs.dockedSizeDp} dp",
                                style = MonoCounterStyle,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                        Slider(
                            value = bubblePrefs.dockedSizeDp.toFloat(),
                            onValueChange = { onDockedSizeChange((it / 4f).roundToInt() * 4) },
                            valueRange = 32f..80f,
                            modifier = Modifier.testTag("slider_docked_size"),
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                // Auto Hide Entire Bubble After N Seconds (completely independent from messageAutoHideSeconds)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "小氣泡幾秒後完全關閉隱藏",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = if (bubblePrefs.autoHideSeconds == 0) "持續顯示" else "${bubblePrefs.autoHideSeconds} 秒後",
                        style = MonoCounterStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = "時間到後關閉整個小氣泡（與「訊息內容自動隱藏」獨立運作）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0, 5, 10, 15, 20, 30).forEach { sec ->
                        FilterChip(
                            selected = bubblePrefs.autoHideSeconds == sec,
                            onClick = { onAutoHideSecondsChange(sec) },
                            label = {
                                Text(if (sec == 0) "不自動關閉" else "${sec} 秒")
                            },
                            modifier = Modifier.testTag("bubble_auto_hide_chip_$sec"),
                        )
                    }
                }
            }
        }

        // 5. Tap + Four-Directional Swipe Gesture Customizer
        item {
            BubbleSectionCard(title = "點擊與四向滑動自訂操作") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Swipe,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "可自由定製「點擊小氣泡」及上／下／左／右滑動時要執行的功能",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                TapActionConfigRow(
                    action = bubblePrefs.tapAction,
                    onClick = { editingTapAction = true },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SwipeDirection.entries.forEachIndexed { index, direction ->
                    val currentAction = bubblePrefs.actionFor(direction)
                    SwipeDirectionRow(
                        direction = direction,
                        action = currentAction,
                        onClick = { editingDirection = direction },
                    )
                    if (index < SwipeDirection.entries.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleSectionCard(
    title: String,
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
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwipeDirectionRow(
    direction: SwipeDirection,
    action: BubbleSwipeAction,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag("swipe_config_${direction.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = direction.arrow,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = direction.label,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = action.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun TapActionConfigRow(
    action: BubbleSwipeAction,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
            .testTag("tap_config_row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "點擊小氣泡",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = action.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ActionPickerDialog(
    title: String,
    currentAction: BubbleSwipeAction,
    onSelect: (BubbleSwipeAction) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BubbleSwipeAction.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(option) }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = option == currentAction,
                            onClick = { onSelect(option) },
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成")
            }
        },
    )
}
