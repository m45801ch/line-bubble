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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.input.KeyboardType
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
import com.example.ui.components.CompactSwitch
import com.example.ui.components.CompactSlider
import com.example.ui.components.HelpIconButton
import com.example.ui.components.InteractiveFloatingBubble
import com.example.ui.components.ThreeDotsMenuButton
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle
import kotlin.math.roundToInt

@Composable
fun BubbleSettingsScreen(
    bubblePrefs: BubblePreferences,
    masterEnabled: Boolean = true,
    hasOverlayPermission: Boolean,
    onOpenLeftMenu: () -> Unit = {},
    onRequestOverlayPermission: () -> Unit,
    onToggleBubbleEnabled: (Boolean) -> Unit,
    onToggleShowMessageContent: (Boolean) -> Unit,
    /** 氣泡顯示最近未讀訊息則數（1～10）。 */
    onRecentMessageCountChange: (Int) -> Unit = {},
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
    /** 橫屏時是否不顯示氣泡。 */
    onToggleHideInLandscape: (Boolean) -> Unit = {},
    /** 不顯示氣泡的 App 套件集合變更。 */
    onExcludedPackagesChange: (Set<String>) -> Unit = {},
    /** 通知欄移除訊息時是否一併移除氣泡。 */
    onToggleDismissOnNotificationRemoved: (Boolean) -> Unit = {},
    /** 是否已取得「使用量存取」權限（偵測前景 App 所需）。 */
    hasUsageAccess: Boolean = false,
    /** 前往系統設定開啟「使用量存取」授權。 */
    onRequestUsageAccess: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val brand = LocalBrandColors.current
    // App 挑選對話框的狀態必須放在 LazyColumn 之外，
    // 否則 item recomposition 時 remember 會被重置，造成「按了沒反應」。
    var showAppPicker by remember { mutableStateOf(false) }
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

    // App 挑選對話框：放在 LazyColumn 之外，確保點擊狀態穩定不被 item 重組重置。
    // App 清單由對話框開啟時在 IO 執行緒自行載入，不由上層預先傳入。
    if (showAppPicker) {
        ExcludedAppsDialog(
            excludedPackages = bubblePrefs.excludedPackages,
            onConfirm = { chosen ->
                showAppPicker = false
                onExcludedPackagesChange(chosen)
            },
            onDismiss = { showAppPicker = false },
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
            .background(MaterialTheme.colorScheme.background)
            .testTag("bubble_settings_lazy_column"),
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
                    masterEnabled = masterEnabled,
                    onClick = onOpenLeftMenu,
                )
                Text(
                    text = stringResource(R.string.nav_bubble),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                HelpIconButton(
                    title = stringResource(R.string.nav_bubble),
                    description = "支援長按 1 秒震動後拖移位置、自訂大小、大頭貼切邊收合，以及同群組所有成員整合顯示於單一小氣泡。",
                    testTag = "help_bubble_overview",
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
                        modifier = Modifier.fillMaxWidth(),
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
                        Text(
                            text = if (hasOverlayPermission) {
                                "已授權「顯示在其他應用程式上層」"
                            } else {
                                "尚未授權懸浮視窗權限"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        HelpIconButton(
                            title = "懸浮視窗權限說明",
                            description = if (hasOverlayPermission) {
                                "收到 LINE / LINE WORKS 新訊息時，會在任何畫面彈出小氣泡。"
                            } else {
                                "開啟權限後，小氣泡就能在使用其他 App 時直接浮現於畫面上。"
                            },
                            tint = if (hasOverlayPermission) brand.onLineContainer else brand.onWarningContainer,
                            testTag = "help_overlay_permission",
                        )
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
            BubbleSectionCard(
                title = "即時氣泡互動預覽",
                helpDescription = "長按氣泡 1 秒並在震動提示後可拖移位置；快速輕撥可測試四向手勢；靠右時訊息自動改在左側，閒置後以大頭貼切邊收合。",
            ) {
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
                        .padding(vertical = 10.dp),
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
                            onTapMessageText = {
                                // 點擊訊息框文字 → 進入該 App 的訊息記錄介面
                                sandboxBubbleVisible = false
                                onSandboxSwipeFeedback("點擊訊息框文字觸發「${BubbleSwipeAction.OPEN_PREVIEW_APP.label}」")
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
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
                            .fillMaxHeight()
                            .minimumInteractiveComponentSize()
                            .testTag("trigger_bubble_test_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "單人氣泡測試",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                            .fillMaxHeight()
                            .minimumInteractiveComponentSize()
                            .testTag("trigger_multi_bubble_test_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = "雙發送者測試",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                        Text(
                            text = "收到 LINE 訊息時彈出小氣泡",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    HelpIconButton(
                        title = "收到 LINE 訊息時彈出小氣泡",
                        description = "顯示傳送人預設大頭貼與來源標記；來自同一群組的訊息會自動集中在同一個群組小氣泡中。",
                        testTag = "help_bubble_enabled",
                    )
                    CompactSwitch(
                        checked = bubblePrefs.bubbleEnabled,
                        onCheckedChange = onToggleBubbleEnabled,
                        testTag = "switch_bubble_enabled",
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "顯示傳入訊息內容",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "顯示傳入訊息內容",
                        description = "關閉後氣泡僅顯示大頭貼與未讀數，保護旁人窺視隱私。",
                        testTag = "help_show_message_content",
                    )
                    CompactSwitch(
                        checked = bubblePrefs.showMessageContent,
                        onCheckedChange = {
                            sandboxShowOverride = null
                            onToggleShowMessageContent(it)
                        },
                        testTag = "switch_bubble_show_message",
                    )
                }

                AnimatedVisibility(visible = bubblePrefs.showMessageContent) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        DurationSettingRow(
                            title = "訊息內容幾秒後自動隱藏",
                            currentSeconds = bubblePrefs.messageAutoHideSeconds,
                            helpDescription = "僅自動隱藏氣泡旁的文字訊息，圓形小氣泡會繼續保留（與整個氣泡隱藏分開設定）。最長可設定 1 小時，亦可選擇「永不」。",
                            helpTestTag = "help_message_auto_hide",
                            chipTagPrefix = "message_auto_hide",
                            onSecondsChange = { sec ->
                                sandboxResetKey++
                                onMessageAutoHideSecondsChange(sec)
                            },
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )

                        // 氣泡顯示最近幾則未讀訊息（1～10 則）
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "氣泡顯示最近未讀訊息則數",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            HelpIconButton(
                                title = "氣泡顯示最近未讀訊息則數",
                                description = "設定懸浮氣泡與 App 內氣泡一次顯示幾則最近的未讀訊息（1～10 則，預設 3 則）。每則訊息都會完整顯示；內容太長時可在訊息框內上下滑動查看。",
                                testTag = "help_recent_message_count",
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            for (count in BubblePreferences.MIN_RECENT_MESSAGE_COUNT..BubblePreferences.MAX_RECENT_MESSAGE_COUNT) {
                                FilterChip(
                                    selected = bubblePrefs.recentMessageCount == count,
                                    onClick = {
                                        sandboxResetKey++
                                        onRecentMessageCountChange(count)
                                    },
                                    label = { Text("$count 則") },
                                    modifier = Modifier.testTag("recent_message_count_$count"),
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
                ) {
                    Text(
                        text = "不同發送者各自顯示獨立小氣泡",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "不同發送者各自顯示獨立小氣泡",
                        description = "開啟時每位個人聯絡人或每個群組會各自擁有獨立氣泡（同一群組的所有成員訊息會集中在該群組的單一小氣泡上）；關閉時所有新進訊息共用單一氣泡並依序替換更新。",
                        testTag = "help_separate_per_sender",
                    )
                    CompactSwitch(
                        checked = bubblePrefs.separateBubblesPerSender,
                        onCheckedChange = onToggleSeparatePerSender,
                        testTag = "switch_separate_bubbles_per_sender",
                    )
                }
            }
        }

        // 4. Size, Opacity & Timed Fade / Edge Dock / Auto-Hide Settings
        item {
            BubbleSectionCard(
                title = "顯示範圍",
                helpDescription = "控制氣泡在哪些情況下不出現，避免遮住畫面或干擾正在使用的 App。",
            ) {
                // 橫屏時不顯示
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "切換成橫屏時不顯示氣泡",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "手機轉為橫向時停止顯示懸浮氣泡。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CompactSwitch(
                        checked = bubblePrefs.hideInLandscape,
                        onCheckedChange = onToggleHideInLandscape,
                        testTag = "switch_hide_in_landscape",
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 通知欄移除訊息時，一併移除氣泡
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "移除通知欄訊息時一併移除氣泡",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "在通知欄滑掉訊息後，對應的懸浮氣泡也一起消失。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CompactSwitch(
                        checked = bubblePrefs.dismissBubbleWhenNotificationRemoved,
                        onCheckedChange = onToggleDismissOnNotificationRemoved,
                        testTag = "switch_dismiss_bubble_on_notification_removed",
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 指定 App 不顯示
                // 已排除清單的標題取得也放在 IO 執行緒，避免在組譯時同步查詢 PackageManager。
                val excludedLabelsState = androidx.compose.runtime.produceState(
                    initialValue = bubblePrefs.excludedPackages.toList(),
                    key1 = bubblePrefs.excludedPackages,
                ) {
                    value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        bubblePrefs.excludedPackages.map { pkg ->
                            runCatching {
                                val appInfo = context.packageManager.getApplicationInfo(pkg, 0)
                                context.packageManager.getApplicationLabel(appInfo).toString()
                            }.getOrNull() ?: pkg
                        }
                    }
                }
                val excludedLabels = excludedLabelsState.value
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "在特定 App 不顯示氣泡",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = if (excludedLabels.isEmpty()) {
                                "尚未設定；點右側選擇要排除的 App。"
                            } else {
                                "已排除：${excludedLabels.joinToString("、")}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { showAppPicker = true },
                        modifier = Modifier.testTag("button_excluded_apps"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (excludedLabels.isEmpty()) "選擇" else "修改")
                    }
                }

                // 未取得「使用量存取」權限時，Android 10+ 無法得知前景 App，
                // 排除功能會失效，因此提示使用者前往授權。
                if (!hasUsageAccess) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "需要「使用量存取」權限才能偵測前景 App（Android 10 以上必要）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = onRequestUsageAccess,
                            modifier = Modifier.testTag("button_usage_access"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("前往授權")
                        }
                    }
                }
            }
        }

        // 5. Size, Opacity & Timed Fade / Edge Dock / Auto-Hide Settings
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
                CompactSlider(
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
                CompactSlider(
                    value = bubblePrefs.bubbleOpacityPercent.toFloat(),
                    onValueChange = { onOpacityChange((it / 5f).roundToInt() * 5) },
                    valueRange = 20f..100f,
                    modifier = Modifier.testTag("slider_bubble_opacity"),
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                // Fade After Custom Duration
                DurationSettingRow(
                    title = "顯示幾秒後變為透明",
                    currentSeconds = bubblePrefs.fadeAfterSeconds,
                    helpDescription = "設定氣泡顯示後等待多久轉為半透明；最長可設定 1 小時，亦可選擇「永不」。",
                    helpTestTag = "help_fade_after",
                    chipTagPrefix = "fade_after",
                    onSecondsChange = onFadeAfterSecondsChange,
                )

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
                        CompactSlider(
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
                ) {
                    Text(
                        text = "閒置時自動貼邊隱藏",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "閒置時自動貼邊隱藏",
                        description = "開啟後閒置一段時間會以原本大頭貼切邊收合到手機左右邊緣，點擊即可呼出。",
                        testTag = "help_edge_dock",
                    )
                    CompactSwitch(
                        checked = bubblePrefs.edgeDockEnabled,
                        onCheckedChange = onToggleEdgeDockEnabled,
                        testTag = "switch_edge_dock_enabled",
                    )
                }

                AnimatedVisibility(visible = bubblePrefs.edgeDockEnabled) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        DurationSettingRow(
                            title = "閒置多久後貼邊",
                            currentSeconds = bubblePrefs.edgeDockIdleSeconds,
                            helpDescription = "設定操作閒置多久後自動貼邊收合；最長可設定 1 小時，選擇「永不」則不會自動貼邊。",
                            helpTestTag = "help_edge_dock_timer",
                            chipTagPrefix = "edge_dock",
                            onSecondsChange = onEdgeDockIdleSecondsChange,
                        )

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
                        CompactSlider(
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
                        CompactSlider(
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

                // Auto Hide Entire Bubble After Custom Duration (completely independent from messageAutoHideSeconds)
                DurationSettingRow(
                    title = "小氣泡幾秒後完全關閉隱藏",
                    currentSeconds = bubblePrefs.autoHideSeconds,
                    helpDescription = "時間到後關閉整個小氣泡（與「訊息內容自動隱藏」獨立運作）；最長可設定 1 小時，亦可選擇「永不」。",
                    helpTestTag = "help_bubble_auto_hide",
                    chipTagPrefix = "bubble_auto_hide",
                    onSecondsChange = onAutoHideSecondsChange,
                )
            }
        }

        // 5. Tap + Four-Directional Swipe Gesture Customizer
        item {
            BubbleSectionCard(
                title = "點擊與四向滑動自訂操作",
                helpDescription = "可自由定製「點擊小氣泡」及上／下／左／右滑動時要執行的功能，點擊任一方向右側可更換動作。",
            ) {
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
            .padding(vertical = 8.dp)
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
            Text(
                text = direction.label,
                style = MaterialTheme.typography.titleSmall,
            )
        }

        HelpIconButton(
            title = "${direction.label}：${action.label}",
            description = action.description,
            testTag = "help_swipe_${direction.name.lowercase()}",
        )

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
            .padding(vertical = 8.dp)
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
            Text(
                text = "點擊小氣泡",
                style = MaterialTheme.typography.titleSmall,
            )
        }

        HelpIconButton(
            title = "點擊小氣泡：${action.label}",
            description = action.description,
            testTag = "help_tap_action",
        )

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

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DurationSettingRow(
    title: String,
    currentSeconds: Int,
    helpDescription: String,
    helpTestTag: String,
    chipTagPrefix: String,
    onSecondsChange: (Int) -> Unit,
) {
    var showPickerDialog by remember { mutableStateOf(false) }

    if (showPickerDialog) {
        DurationPickerDialog(
            title = title,
            initialSeconds = currentSeconds,
            onConfirm = { newSeconds ->
                onSecondsChange(newSeconds)
                showPickerDialog = false
            },
            onDismiss = { showPickerDialog = false },
        )
    }

    val statusLabel = if (currentSeconds == 0) {
        "永不"
    } else {
        "${BubblePreferences.formatDurationLabel(currentSeconds)}後"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            // 標題較長時（例如「小氣泡幾秒後完全關閉隱藏」）需可省略，
            // 否則會把右側的狀態文字與說明按鈕擠出畫面而顯示不完整。
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = statusLabel,
            style = MonoCounterStyle,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
        HelpIconButton(
            title = title,
            description = helpDescription,
            testTag = helpTestTag,
        )
    }

    Spacer(modifier = Modifier.height(6.dp))

    // 版面與其他時間設定（如「顯示幾秒後變為透明」、「閒置多久後貼邊」）完全一致：
    // 沿用原本的 horizontalScroll + Row 單行排列，不換行。
    //
    // Material 的 FilterChip 內部以 weight(1f, fill = false) 放置標籤，
    // 在受限寬度下會把標籤壓縮到最小寬度，導致「設定：0 小時 12 分 34 秒」
    // 這類文字溢出到畫面右側之外。為標籤設定最小寬度即可讓 chip 依內容
    // 取得完整寬度（約 144dp），在 360dp 寬的畫面中仍完整可見。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = currentSeconds == 0,
            onClick = { onSecondsChange(0) },
            label = { Text("永不") },
            modifier = Modifier.testTag("${chipTagPrefix}_never_chip"),
        )

        FilterChip(
            selected = currentSeconds > 0,
            onClick = { showPickerDialog = true },
            leadingIcon = {
                Icon(
                    imageVector = if (currentSeconds > 0) Icons.Rounded.Edit else Icons.Rounded.Schedule,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            },
            label = {
                Text(
                    if (currentSeconds > 0) {
                        val (h, m, s) = BubblePreferences.splitHms(currentSeconds)
                        "設定：$h 小時 $m 分 $s 秒"
                    } else {
                        // 使用與已設定時相同的前綴（「設定：」），
                        // 但文字保持簡短，避免 chip 過寬而擠出畫面右側。
                        // 原本的「自行輸入（時／分／秒）」自然寬度約 165dp，
                        // 加上「永不」chip 後會超出螢幕右緣。
                        "設定：自行輸入"
                    },
                    maxLines = 1,
                    // 防止 FilterChip 壓縮標籤導致文字溢出到畫面右側之外
                    modifier = Modifier.widthIn(min = 88.dp),
                )
            },
            modifier = Modifier.testTag("${chipTagPrefix}_custom_chip"),
        )
    }
}

@Composable
private fun DurationPickerDialog(
    title: String,
    initialSeconds: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val (initH, initM, initS) = remember(initialSeconds) { BubblePreferences.splitHms(initialSeconds) }
    var hoursText by remember(initialSeconds) { mutableStateOf(initH.toString()) }
    var minutesText by remember(initialSeconds) { mutableStateOf(initM.toString()) }
    var secondsText by remember(initialSeconds) { mutableStateOf(initS.toString()) }

    val parsedHours = (hoursText.toIntOrNull() ?: 0).coerceIn(0, 1)
    val parsedMinutes = if (parsedHours >= 1) 0 else (minutesText.toIntOrNull() ?: 0).coerceIn(0, 59)
    val parsedSeconds = if (parsedHours >= 1) 0 else (secondsText.toIntOrNull() ?: 0).coerceIn(0, 59)
    val computedTotal = BubblePreferences.combineHms(parsedHours, parsedMinutes, parsedSeconds)
    val overOneHourInput = ((hoursText.toIntOrNull() ?: 0) >= 1) &&
        (((minutesText.toIntOrNull() ?: 0) > 0) || ((secondsText.toIntOrNull() ?: 0) > 0) || (hoursText.toIntOrNull() ?: 0) > 1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "設定「$title」",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "請分別輸入小時、分鐘、秒（最長 1 小時 / 3600 秒；全為 0 即為「永不」）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 三個輸入欄位以 weight 平均分配，並移除重複的 suffix（「小時」label 已足夠），
                    // 避免 OutlinedTextField 的最小寬度導致整列溢出對話框與螢幕邊界。
                    // textStyle 使用 bodyMedium 讓輸入框高度與文字都更緊湊，
                    // 確保「秒」欄位的右側不會被切掉。
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(1)
                            val clamped = (digits.toIntOrNull() ?: 0).coerceIn(0, 1)
                            hoursText = if (digits.isEmpty()) "" else clamped.toString()
                            if (clamped >= 1) {
                                minutesText = "0"
                                secondsText = "0"
                            }
                        },
                        label = { Text("小時", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_hours_input"),
                    )

                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(2)
                            val clamped = (digits.toIntOrNull() ?: 0).coerceIn(0, 59)
                            minutesText = if (digits.isEmpty()) "" else clamped.toString()
                            if (clamped > 0 && parsedHours >= 1) {
                                hoursText = "0"
                            }
                        },
                        enabled = parsedHours == 0,
                        label = { Text("分鐘", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_minutes_input"),
                    )

                    OutlinedTextField(
                        value = secondsText,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(2)
                            val clamped = (digits.toIntOrNull() ?: 0).coerceIn(0, 59)
                            secondsText = if (digits.isEmpty()) "" else clamped.toString()
                            if (clamped > 0 && parsedHours >= 1) {
                                hoursText = "0"
                            }
                        },
                        enabled = parsedHours == 0,
                        label = { Text("秒", maxLines = 1) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duration_seconds_input"),
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = if (computedTotal == 0) {
                                "目前設定：永不"
                            } else {
                                "目前設定：${BubblePreferences.formatDurationLabel(computedTotal)}後（共 $computedTotal 秒）"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (overOneHourInput || computedTotal >= BubblePreferences.MAX_TIMER_SECONDS) {
                            Text(
                                text = "已達最長時間上限：1 小時（3600 秒）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onConfirm(0) },
                    modifier = Modifier.testTag("duration_dialog_never"),
                ) {
                    Text("設為永不")
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(computedTotal) },
                modifier = Modifier.testTag("duration_dialog_confirm"),
            ) {
                Text("確定")
            }
        },
    )
}
