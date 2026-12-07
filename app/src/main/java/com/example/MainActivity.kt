package com.example

import android.Manifest
import android.content.Intent
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.NotificationsPaused
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.AppSource
import com.example.data.ReplaceSoundMode
import com.example.service.FloatingBubbleOverlayController
import com.example.service.LaunchChatResult
import com.example.data.ThemeMode
import com.example.service.PreviewNotificationManager
import com.example.ui.MainUiState
import com.example.ui.MainViewModel
import com.example.ui.components.HelpIconButton
import com.example.ui.components.InAppFloatingBubblesLayer
import com.example.ui.components.OnboardingGuide
import com.example.ui.components.OnboardingStep
import com.example.ui.screens.BubbleSettingsScreen
import com.example.ui.screens.ConversationDetailScreen
import com.example.ui.screens.ChatControlsScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LinePreviewTheme
import com.example.ui.theme.MonoCounterStyle
import kotlinx.coroutines.launch

private const val ROUTE_INBOX = "inbox"
private const val ROUTE_BUBBLE = "bubble"
private const val ROUTE_CHAT_CONTROLS = "chat_controls"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_DETAIL = "detail/{conversationKey}"

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val deepLinkConversationKey = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        deepLinkConversationKey.value = intent?.getStringExtra(EXTRA_CONVERSATION_KEY)

        setContent {
            // 主題模式：跟隨系統 / 固定淺色 / 固定深色
            val themeMode = viewModel.uiState.collectAsState().value.preferences.themeMode
            val useDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LinePreviewTheme(darkTheme = useDarkTheme) {
                LinePreviewRoot(
                    viewModel = viewModel,
                    pendingDeepLinkKey = deepLinkConversationKey.value,
                    onConsumeDeepLink = { deepLinkConversationKey.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val key = intent.getStringExtra(EXTRA_CONVERSATION_KEY)
        if (!key.isNullOrBlank()) {
            deepLinkConversationKey.value = key
        }
    }

    companion object {
        const val EXTRA_CONVERSATION_KEY = "extra_conversation_key"
    }
}

@Composable
fun LinePreviewRoot(
    viewModel: MainViewModel,
    pendingDeepLinkKey: String?,
    onConsumeDeepLink: () -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val inAppBubbles by viewModel.inAppBubbles.collectAsStateWithLifecycle()
    val bubbleFeedback by viewModel.bubbleFeedback.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // 首次安裝的權限導覽：未完成且尚未略過時顯示
    var onboardingStep by remember { mutableStateOf<OnboardingStep?>(null) }
    var onboardingStarted by remember { mutableStateOf(false) }

    // 必須等偏好設定載入完成（isLoading == false）才能判斷是否顯示導覽。
    // 否則 uiState 仍是 initialValue（preferences.onboardingCompleted 預設為 false），
    // 會誤判成「未完成」而反覆跳出導覽。
    LaunchedEffect(uiState.isLoading, uiState.preferences.onboardingCompleted) {
        if (uiState.isLoading) return@LaunchedEffect
        if (!onboardingStarted && !uiState.preferences.onboardingCompleted) {
            onboardingStarted = true
            onboardingStep = OnboardingStep.NOTIFICATION_ACCESS
        }
    }

    // 使用者只要完成任一步驟（或按「完成」／「略過」），就記住不再顯示導覽。
    // 若等到最後一步才記錄，使用者中途離開 App 後下次啟動會重新看到導覽。
    LaunchedEffect(onboardingStep) {
        if (onboardingStep != null) {
            viewModel.completeOnboarding()
        }
    }

    // 導覽一律跳到「第一個尚未完成的步驟」。
    //
    // 使用者若已經授予通知存取權／顯示通知／顯示在上層，進入導覽時會直接略過該步，
    // 不會停在已經授權的步驟上（例如已經全部授權卻卡在「切換到懸浮氣泡分頁」）。
    //
    // 「切換到懸浮氣泡分頁」是教學步驟而非權限步驟，只有在使用者按下「我知道了」
    // 後才會前進；因此計算下一步時需把它排除在「已完成」之外。
    LaunchedEffect(
        uiState.isLoading,
        onboardingStep,
        uiState.permissionStatus.notificationListenerGranted,
        uiState.permissionStatus.postNotificationsGranted,
        uiState.permissionStatus.overlayPermissionGranted,
    ) {
        if (uiState.isLoading) return@LaunchedEffect
        val perms = uiState.permissionStatus

        // 使用者已看過教學步驟（曾經停留在 BUBBLE_TAB）→ 直接跳到最後一個權限步驟。
        val alreadySeenBubbleStep = onboardingStep == OnboardingStep.BUBBLE_TAB ||
            onboardingStep == OnboardingStep.OVERLAY_PERMISSION

        val nextStep = OnboardingStep.nextStep(
            notificationListenerGranted = perms.notificationListenerGranted,
            postNotificationsGranted = perms.postNotificationsGranted,
            overlayPermissionGranted = perms.overlayPermissionGranted,
            alreadySeenBubbleStep = alreadySeenBubbleStep,
        )

        if (nextStep == null) {
            // 所有權限都已授予且教學步驟也看過 → 結束導覽。
            viewModel.completeOnboarding()
            onboardingStep = null
            return@LaunchedEffect
        }

        if (onboardingStep != nextStep) {
            onboardingStep = nextStep
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
        viewModel.markAllMessagesReadOnAppOpen()
    }

    LaunchedEffect(bubbleFeedback) {
        val msg = bubbleFeedback
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeBubbleFeedback()
        }
    }

    val postNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    val openListenerSettings = {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    val openOverlaySettings = {
        context.startActivity(FloatingBubbleOverlayController.buildOverlayPermissionIntent(context))
    }

    var activePreviewRingtone by remember { mutableStateOf<Ringtone?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activePreviewRingtone?.stop() }
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val pickedUri = result.data?.let { data ->
                IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            viewModel.setCustomSystemSoundUri(pickedUri?.toString())
            viewModel.setReplaceSoundMode(ReplaceSoundMode.SYSTEM_SOUND)
            val title = PreviewNotificationManager.resolveSoundTitle(context, pickedUri?.toString())
            scope.launch {
                snackbarHostState.showSnackbar(
                    if (title != null) "已更換通知音：$title" else "已設定系統通知音",
                )
            }
        }
    }

    val openSystemRingtonePicker = {
        val currentUri = uiState.preferences.customSystemSoundUri?.let {
            runCatching { Uri.parse(it) }.getOrNull()
        } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "選擇替換通知的系統提示音")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
        }
        ringtonePickerLauncher.launch(intent)
    }

    val previewReplaceSound = {
        val prefs = uiState.preferences
        val targetUriString = when (prefs.replaceSoundMode) {
            ReplaceSoundMode.FOLLOW_ORIGINAL_APP ->
                prefs.capturedLineSoundUri ?: prefs.capturedWorksSoundUri ?: prefs.customSystemSoundUri
            ReplaceSoundMode.SYSTEM_SOUND -> prefs.customSystemSoundUri
        }
        val uri = targetUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val played = runCatching {
            activePreviewRingtone?.stop()
            val ringtone = RingtoneManager.getRingtone(context, uri)
            if (ringtone != null) {
                activePreviewRingtone = ringtone
                ringtone.play()
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!played) {
            scope.launch {
                snackbarHostState.showSnackbar("無法在 App 內直接試聽此第三方音效，收到實際通知時將由系統播放")
            }
        }
    }

    val requestPostNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    val handleOpenExternalChat: (String, AppSource, String) -> Unit =
        { key, source, pkg ->
            when (val result = viewModel.openExternalChat(context, key, source, pkg)) {
                LaunchChatResult.OpenedDirectChat -> Unit
                is LaunchChatResult.OpenedAppHome -> {
                    scope.launch {
                        snackbarHostState.showSnackbar("已開啟 ${result.source.displayName}（此歷史對話直達捷徑已過期或未附帶，收到新訊息後即可直達該成員聊天室）")
                    }
                }
                is LaunchChatResult.AppNotInstalled -> {
                    scope.launch {
                        snackbarHostState.showSnackbar("此裝置尚未安裝 ${result.source.displayName}")
                    }
                }
            }
        }

    val openLeftDrawer = {
        scope.launch { drawerState.open() }
        Unit
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpandedLayout = maxWidth >= 600.dp

            if (isExpandedLayout) {
                var currentTab by rememberSaveable { mutableStateOf(ROUTE_INBOX) }
                var selectedConversationKey by rememberSaveable { mutableStateOf<String?>(null) }

                LaunchedEffect(pendingDeepLinkKey) {
                    if (!pendingDeepLinkKey.isNullOrBlank()) {
                        currentTab = ROUTE_INBOX
                        selectedConversationKey = pendingDeepLinkKey
                        viewModel.markConversationRead(pendingDeepLinkKey)
                        onConsumeDeepLink()
                    }
                }

                BackHandler(enabled = drawerState.isOpen) {
                    scope.launch { drawerState.close() }
                }
                BackHandler(enabled = !drawerState.isOpen && currentTab != ROUTE_INBOX) {
                    currentTab = ROUTE_INBOX
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        LeftAppDrawerContent(
                            uiState = uiState,
                            selectedRoute = currentTab,
                            onSelectRoute = { route ->
                                currentTab = route
                                scope.launch { drawerState.close() }
                            },
                            onToggleMasterEnabled = viewModel::setMasterEnabled,
                        )
                    },
                ) {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            when (currentTab) {
                                ROUTE_INBOX -> {
                                    val activeKey = selectedConversationKey
                                        ?: uiState.conversations.firstOrNull()?.conversationKey

                                    Row(modifier = Modifier.fillMaxSize()) {
                                        InboxScreen(
                                            uiState = uiState,
                                            selectedConversationKey = activeKey,
                                            onOpenLeftMenu = openLeftDrawer,
                                            onSelectConversation = { key ->
                                                if (activeKey != null && activeKey != key) {
                                                    viewModel.clearConversationUnreadHighlight(activeKey)
                                                }
                                                selectedConversationKey = key
                                                viewModel.markConversationRead(key)
                                            },
                                            onOpenExternalChat = { conv ->
                                                handleOpenExternalChat(conv.conversationKey, conv.source, conv.packageName)
                                            },
                                            onToggleChatEnhanced = { conv, enabled ->
                                                viewModel.setConversationEnhancedEnabled(
                                                    conversationKey = conv.conversationKey,
                                                    senderName = conv.senderName,
                                                    source = conv.source,
                                                    isGroupChat = conv.isGroupChat,
                                                    enabled = enabled,
                                                )
                                            },
                                            onDeleteConversation = { key ->
                                                viewModel.deleteConversation(key)
                                                if (selectedConversationKey == key) {
                                                    selectedConversationKey = null
                                                }
                                                scope.launch { snackbarHostState.showSnackbar("已刪除與該聯絡人的歷史訊息") }
                                            },
                                            onFilterChange = viewModel::setFilter,
                                            onSearchQueryChange = viewModel::setSearchQuery,
                                            onRequestNotificationAccess = openListenerSettings,
                                            onRequestPostNotification = requestPostNotifications,
                                            onTriggerSampleBursts = viewModel::triggerBothTestBursts,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                        )

                                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                        val detailMessages by remember(activeKey) {
                                            if (activeKey != null) {
                                                viewModel.observeConversationMessages(activeKey)
                                            } else {
                                                kotlinx.coroutines.flow.flowOf(emptyList())
                                            }
                                        }.collectAsStateWithLifecycle(initialValue = emptyList())

                                        val detailEnhanced by remember(activeKey) {
                                            if (activeKey != null) {
                                                viewModel.observeConversationEnhancedEnabled(activeKey)
                                            } else {
                                                kotlinx.coroutines.flow.flowOf(true)
                                            }
                                        }.collectAsStateWithLifecycle(initialValue = true)

                                        ConversationDetailScreen(
                                            messages = detailMessages,
                                            avatarBitmap = activeKey?.let { uiState.avatarBitmaps[it] },
                                            avatarBitmaps = uiState.avatarBitmaps,
                                            highlightedUnreadIds = uiState.highlightedUnreadIds,
                                            enhancedNotificationEnabled = detailEnhanced,
                                            showBackButton = false,
                                            applyBottomNavInsets = false,
                                            replyActionLabel = activeKey?.let {
                                                viewModel.replyActionFor(it)?.label
                                            },
                                            onSendDirectReply = { text ->
                                                activeKey?.let { key ->
                                                    viewModel.sendDirectReply(key, text)
                                                } ?: false
                                            },
                                            onBack = {},
                                            onToggleEnhancedNotification = { enabled ->
                                                val latest = detailMessages.lastOrNull()
                                                if (activeKey != null && latest != null) {
                                                    viewModel.setConversationEnhancedEnabled(
                                                        conversationKey = activeKey,
                                                        senderName = latest.senderName,
                                                        source = latest.source,
                                                        isGroupChat = detailMessages.any { it.isGroupChat || !it.subSender.isNullOrBlank() },
                                                        enabled = enabled,
                                                    )
                                                }
                                            },
                                            onDeleteConversation = {
                                                activeKey?.let { key ->
                                                    viewModel.deleteConversation(key)
                                                    selectedConversationKey = null
                                                }
                                            },
                                            onOpenExternalChat = { src, pkg ->
                                                activeKey?.let { key -> handleOpenExternalChat(key, src, pkg) }
                                            },
                                            onMessageCopied = {
                                                scope.launch { snackbarHostState.showSnackbar("已複製訊息") }
                                            },
                                            modifier = Modifier
                                                .weight(1.1f)
                                                .fillMaxHeight(),
                                        )
                                    }
                                }

                                ROUTE_BUBBLE -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 640.dp)
                                            .align(Alignment.Center),
                                    ) {
                                        BubbleSettingsScreen(
                                            bubblePrefs = uiState.preferences.bubble,
                                            masterEnabled = uiState.preferences.masterEnabled,
                                            hasOverlayPermission = uiState.permissionStatus.overlayPermissionGranted,
                                            onOpenLeftMenu = openLeftDrawer,
                                            onRequestOverlayPermission = openOverlaySettings,
                                            onToggleBubbleEnabled = viewModel::setBubbleEnabled,
                                            onToggleShowMessageContent = viewModel::setBubbleShowMessageContent,
                                            onMessageAutoHideSecondsChange = viewModel::setBubbleMessageAutoHideSeconds,
                                            onBubbleSizeChange = viewModel::setBubbleSizeDp,
                                            onOpacityChange = viewModel::setBubbleOpacityPercent,
                                            onFadeAfterSecondsChange = viewModel::setBubbleFadeAfterSeconds,
                                            onFadedOpacityChange = viewModel::setBubbleFadedOpacityPercent,
                                            onToggleEdgeDockEnabled = viewModel::setBubbleEdgeDockEnabled,
                                            onEdgeDockIdleSecondsChange = viewModel::setBubbleEdgeDockIdleSeconds,
                                            onDockedOpacityChange = viewModel::setBubbleDockedOpacityPercent,
                                            onDockedSizeChange = viewModel::setBubbleDockedSizeDp,
                                            onAutoHideSecondsChange = viewModel::setBubbleAutoHideSeconds,
                                            onToggleSeparatePerSender = viewModel::setBubbleSeparatePerSender,
                                            onTapActionChange = viewModel::setBubbleTapAction,
                                            onSwipeActionChange = viewModel::setBubbleSwipeAction,
                                            onTriggerSystemTestBubble = {
                                                viewModel.triggerBubbleTestPopup()
                                                scope.launch { snackbarHostState.showSnackbar("已彈出測試氣泡通知") }
                                            },
                                            onTriggerMultiSenderTestBubble = {
                                                viewModel.triggerMultiSenderBubbleTest()
                                                scope.launch { snackbarHostState.showSnackbar("已彈出雙發送者測試氣泡") }
                                            },
                                            onSandboxSwipeFeedback = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                        )
                                    }
                                }

                                ROUTE_CHAT_CONTROLS -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 640.dp)
                                            .align(Alignment.Center),
                                    ) {
                                        ChatControlsScreen(
                                            uiState = uiState,
                                            onOpenLeftMenu = openLeftDrawer,
                                            onToggleChatEnhanced = { control, enabled ->
                                                viewModel.setConversationEnhancedEnabled(
                                                    conversationKey = control.conversationKey,
                                                    senderName = control.senderName,
                                                    source = control.source,
                                                    isGroupChat = control.isGroupChat,
                                                    enabled = enabled,
                                                )
                                            },
                                            onDeleteConversation = { key ->
                                                viewModel.deleteConversation(key)
                                                scope.launch { snackbarHostState.showSnackbar("已刪除與該聯絡人的歷史訊息") }
                                            },
                                            onChatRetentionChange = { control, hours, maxMessages ->
                                                viewModel.setConversationRetention(
                                                    conversationKey = control.conversationKey,
                                                    hours = hours,
                                                    maxMessages = maxMessages,
                                                )
                                            },
                                        )
                                    }
                                }

                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 640.dp)
                                            .align(Alignment.Center),
                                    ) {
                                        SettingsScreen(
                                            uiState = uiState,
                                            onOpenLeftMenu = openLeftDrawer,
                                            onToggleCaptureLine = viewModel::setCaptureLineEnabled,
                                            onToggleCaptureLineWorks = viewModel::setCaptureLineWorksEnabled,
                                            onToggleCaptureGroups = viewModel::setCaptureGroupsEnabled,
                                            onToggleStackedNotification = viewModel::setShowStackedNotificationEnabled,
                                            onToggleQuietPreview = viewModel::setQuietPreviewEnabled,
                                            onToggleKeepOriginalNotification = viewModel::setKeepOriginalNotification,
                                            onToggleReplaceOriginalNotification = viewModel::setReplaceOriginalNotification,
                                            onToggleReplaceWithSound = viewModel::setReplaceWithSoundEnabled,
                                            onChangeReplaceSoundMode = viewModel::setReplaceSoundMode,
                                            onPickSystemNotificationSound = openSystemRingtonePicker,
                                            onResetSystemNotificationSound = {
                                                viewModel.setCustomSystemSoundUri(null)
                                                scope.launch { snackbarHostState.showSnackbar("已恢復為系統預設通知音") }
                                            },
                                            onRefreshCapturedSounds = {
                                                viewModel.refreshCapturedAppSounds()
                                                scope.launch { snackbarHostState.showSnackbar("已重新掃描通知列中的 LINE / WORKS 音效") }
                                            },
                                            onPreviewCurrentSound = previewReplaceSound,
                                            onHistoryRetentionChange = viewModel::setHistoryRetentionHours,
                                            onRetentionScopeChange = viewModel::setRetentionHoursFor,
                                            onMaxRetainedMessagesChange = viewModel::setMaxRetainedMessages,
                                            onMaxRetainedMessagesScopeChange = viewModel::setMaxRetainedMessagesFor,
                                            onPurgeExpiredNow = {
                                                viewModel.purgeExpiredNow()
                                                scope.launch { snackbarHostState.showSnackbar("已清理過期歷史訊息") }
                                            },
                                            onThemeModeChange = viewModel::setThemeMode,
                                            onRequestNotificationAccess = openListenerSettings,
                                            onRequestPostNotification = requestPostNotifications,
                                            onTriggerLineTestBurst = {
                                                viewModel.triggerLineTestBurst()
                                                scope.launch { snackbarHostState.showSnackbar("已發送 LINE 測試連環訊息") }
                                            },
                                            onTriggerWorksTestBurst = {
                                                viewModel.triggerLineWorksTestBurst()
                                                scope.launch { snackbarHostState.showSnackbar("已發送 LINE WORKS 測試訊息") }
                                            },
                                            onClearAllHistory = {
                                                viewModel.clearAllHistory()
                                                selectedConversationKey = null
                                                scope.launch { snackbarHostState.showSnackbar("已清除全部本機紀錄") }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val isTopLevelRoute = currentRoute == ROUTE_INBOX ||
                    currentRoute == ROUTE_BUBBLE ||
                    currentRoute == ROUTE_CHAT_CONTROLS ||
                    currentRoute == ROUTE_SETTINGS

                LaunchedEffect(pendingDeepLinkKey) {
                    if (!pendingDeepLinkKey.isNullOrBlank()) {
                        viewModel.markConversationRead(pendingDeepLinkKey)
                        val encoded = Uri.encode(pendingDeepLinkKey)
                        navController.navigate("detail/$encoded") {
                            launchSingleTop = true
                        }
                        onConsumeDeepLink()
                    }
                }

                BackHandler(enabled = drawerState.isOpen) {
                    scope.launch { drawerState.close() }
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = isTopLevelRoute,
                    drawerContent = {
                        LeftAppDrawerContent(
                            uiState = uiState,
                            selectedRoute = currentRoute ?: ROUTE_INBOX,
                            onSelectRoute = { targetRoute ->
                                scope.launch { drawerState.close() }
                                if (currentRoute != targetRoute) {
                                    navController.navigate(targetRoute) {
                                        popUpTo(ROUTE_INBOX) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            onToggleMasterEnabled = viewModel::setMasterEnabled,
                        )
                    },
                ) {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_INBOX,
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                composable(ROUTE_INBOX) {
                                    InboxScreen(
                                        uiState = uiState,
                                        selectedConversationKey = null,
                                        onOpenLeftMenu = openLeftDrawer,
                                        onSelectConversation = { key ->
                                            viewModel.markConversationRead(key)
                                            navController.navigate("detail/${Uri.encode(key)}")
                                        },
                                        onOpenExternalChat = { conv ->
                                            handleOpenExternalChat(conv.conversationKey, conv.source, conv.packageName)
                                        },
                                        onToggleChatEnhanced = { conv, enabled ->
                                            viewModel.setConversationEnhancedEnabled(
                                                conversationKey = conv.conversationKey,
                                                senderName = conv.senderName,
                                                source = conv.source,
                                                isGroupChat = conv.isGroupChat,
                                                enabled = enabled,
                                            )
                                        },
                                        onDeleteConversation = { key ->
                                            viewModel.deleteConversation(key)
                                            scope.launch { snackbarHostState.showSnackbar("已刪除與該聯絡人的歷史訊息") }
                                        },
                                        onFilterChange = viewModel::setFilter,
                                        onSearchQueryChange = viewModel::setSearchQuery,
                                        onRequestNotificationAccess = openListenerSettings,
                                        onRequestPostNotification = requestPostNotifications,
                                        onTriggerSampleBursts = viewModel::triggerBothTestBursts,
                                    )
                                }

                            composable(ROUTE_BUBBLE) {
                                BubbleSettingsScreen(
                                    bubblePrefs = uiState.preferences.bubble,
                                    masterEnabled = uiState.preferences.masterEnabled,
                                    hasOverlayPermission = uiState.permissionStatus.overlayPermissionGranted,
                                    onOpenLeftMenu = openLeftDrawer,
                                    onRequestOverlayPermission = openOverlaySettings,
                                    onToggleBubbleEnabled = viewModel::setBubbleEnabled,
                                    onToggleShowMessageContent = viewModel::setBubbleShowMessageContent,
                                    onMessageAutoHideSecondsChange = viewModel::setBubbleMessageAutoHideSeconds,
                                    onBubbleSizeChange = viewModel::setBubbleSizeDp,
                                    onOpacityChange = viewModel::setBubbleOpacityPercent,
                                    onFadeAfterSecondsChange = viewModel::setBubbleFadeAfterSeconds,
                                    onFadedOpacityChange = viewModel::setBubbleFadedOpacityPercent,
                                    onToggleEdgeDockEnabled = viewModel::setBubbleEdgeDockEnabled,
                                    onEdgeDockIdleSecondsChange = viewModel::setBubbleEdgeDockIdleSeconds,
                                    onDockedOpacityChange = viewModel::setBubbleDockedOpacityPercent,
                                    onDockedSizeChange = viewModel::setBubbleDockedSizeDp,
                                    onAutoHideSecondsChange = viewModel::setBubbleAutoHideSeconds,
                                    onToggleSeparatePerSender = viewModel::setBubbleSeparatePerSender,
                                    onTapActionChange = viewModel::setBubbleTapAction,
                                    onSwipeActionChange = viewModel::setBubbleSwipeAction,
                                    onTriggerSystemTestBubble = {
                                        viewModel.triggerBubbleTestPopup()
                                        scope.launch { snackbarHostState.showSnackbar("已彈出測試氣泡通知") }
                                    },
                                    onTriggerMultiSenderTestBubble = {
                                        viewModel.triggerMultiSenderBubbleTest()
                                        scope.launch { snackbarHostState.showSnackbar("已彈出雙發送者測試氣泡") }
                                    },
                                    onSandboxSwipeFeedback = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    },
                                )
                            }

                            composable(ROUTE_SETTINGS) {
                                SettingsScreen(
                                    uiState = uiState,
                                    onOpenLeftMenu = openLeftDrawer,
                                    onToggleCaptureLine = viewModel::setCaptureLineEnabled,
                                    onToggleCaptureLineWorks = viewModel::setCaptureLineWorksEnabled,
                                    onToggleCaptureGroups = viewModel::setCaptureGroupsEnabled,
                                    onToggleStackedNotification = viewModel::setShowStackedNotificationEnabled,
                                    onToggleQuietPreview = viewModel::setQuietPreviewEnabled,
                                    onToggleKeepOriginalNotification = viewModel::setKeepOriginalNotification,
                                    onToggleReplaceOriginalNotification = viewModel::setReplaceOriginalNotification,
                                    onToggleReplaceWithSound = viewModel::setReplaceWithSoundEnabled,
                                    onChangeReplaceSoundMode = viewModel::setReplaceSoundMode,
                                    onPickSystemNotificationSound = openSystemRingtonePicker,
                                    onResetSystemNotificationSound = {
                                        viewModel.setCustomSystemSoundUri(null)
                                        scope.launch { snackbarHostState.showSnackbar("已恢復為系統預設通知音") }
                                    },
                                    onRefreshCapturedSounds = {
                                        viewModel.refreshCapturedAppSounds()
                                        scope.launch { snackbarHostState.showSnackbar("已重新掃描通知列中的 LINE / WORKS 音效") }
                                    },
                                    onPreviewCurrentSound = previewReplaceSound,
                                    onHistoryRetentionChange = viewModel::setHistoryRetentionHours,
                                            onRetentionScopeChange = viewModel::setRetentionHoursFor,
                                            onMaxRetainedMessagesChange = viewModel::setMaxRetainedMessages,
                                            onMaxRetainedMessagesScopeChange = viewModel::setMaxRetainedMessagesFor,
                                    onPurgeExpiredNow = {
                                        viewModel.purgeExpiredNow()
                                        scope.launch { snackbarHostState.showSnackbar("已清理過期歷史訊息") }
                                    },
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onRequestNotificationAccess = openListenerSettings,
                                    onRequestPostNotification = requestPostNotifications,
                                    onTriggerLineTestBurst = {
                                        viewModel.triggerLineTestBurst()
                                        scope.launch { snackbarHostState.showSnackbar("已發送 LINE 測試連環訊息") }
                                    },
                                    onTriggerWorksTestBurst = {
                                        viewModel.triggerLineWorksTestBurst()
                                        scope.launch { snackbarHostState.showSnackbar("已發送 LINE WORKS 測試訊息") }
                                    },
                                    onClearAllHistory = {
                                        viewModel.clearAllHistory()
                                        scope.launch { snackbarHostState.showSnackbar("已清除全部本機紀錄") }
                                    },
                                )
                            }

                            composable(ROUTE_CHAT_CONTROLS) {
                                ChatControlsScreen(
                                    uiState = uiState,
                                    onOpenLeftMenu = openLeftDrawer,
                                    onToggleChatEnhanced = { control, enabled ->
                                        viewModel.setConversationEnhancedEnabled(
                                            conversationKey = control.conversationKey,
                                            senderName = control.senderName,
                                            source = control.source,
                                            isGroupChat = control.isGroupChat,
                                            enabled = enabled,
                                        )
                                    },
                                    onDeleteConversation = { key ->
                                        viewModel.deleteConversation(key)
                                        scope.launch { snackbarHostState.showSnackbar("已刪除與該聯絡人的歷史訊息") }
                                    },
                                    onChatRetentionChange = { control, hours, maxMessages ->
                                        viewModel.setConversationRetention(
                                            conversationKey = control.conversationKey,
                                            hours = hours,
                                            maxMessages = maxMessages,
                                        )
                                    },
                                )
                            }

                            composable(
                                route = ROUTE_DETAIL,
                                arguments = listOf(navArgument("conversationKey") { type = NavType.StringType }),
                            ) { entry ->
                                val encodedKey = entry.arguments?.getString("conversationKey").orEmpty()
                                val conversationKey = Uri.decode(encodedKey)
                                val detailMessages by remember(conversationKey) {
                                    viewModel.observeConversationMessages(conversationKey)
                                }.collectAsStateWithLifecycle(initialValue = emptyList())
                                val detailEnhanced by remember(conversationKey) {
                                    viewModel.observeConversationEnhancedEnabled(conversationKey)
                                }.collectAsStateWithLifecycle(initialValue = true)

                                BackHandler {
                                    viewModel.clearConversationUnreadHighlight(conversationKey)
                                    navController.popBackStack()
                                }

                                // 進入聊天室時標記為「正在瀏覽」，離開時清除。
                                // 這樣同一個對話的新訊息就不會再彈出多餘的懸浮氣泡。
                                androidx.compose.runtime.DisposableEffect(conversationKey) {
                                    viewModel.setActiveConversation(conversationKey)
                                    onDispose { viewModel.setActiveConversation(null) }
                                }

                                ConversationDetailScreen(
                                    messages = detailMessages,
                                    avatarBitmap = uiState.avatarBitmaps[conversationKey],
                                    avatarBitmaps = uiState.avatarBitmaps,
                                    highlightedUnreadIds = uiState.highlightedUnreadIds,
                                    enhancedNotificationEnabled = detailEnhanced,
                                    showBackButton = true,
                                    applyBottomNavInsets = false,
                                    replyActionLabel = viewModel.replyActionFor(conversationKey)?.label,
                                    onSendDirectReply = { text ->
                                        viewModel.sendDirectReply(conversationKey, text)
                                    },
                                    // 長按成員頭像 → 從相簿指派該成員的頭像
                                    onSetMemberAvatar = { memberName, bitmap ->
                                        viewModel.setMemberAvatar(
                                            conversationKey = conversationKey,
                                            memberName = memberName,
                                            bitmap = bitmap,
                                        )
                                    },
                                    // 長按訊息 → 功能框 → 刪除
                                    onDeleteMessage = { message ->
                                        viewModel.deleteMessage(message.id)
                                    },
                                    // 長按訊息 → 功能框 → 分享到其他 App
                                    onShareMessage = { text ->
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, text)
                                        }
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(sendIntent, "分享訊息"),
                                            )
                                        }
                                    },
                                    onBack = {
                                        viewModel.clearConversationUnreadHighlight(conversationKey)
                                        navController.popBackStack()
                                    },
                                    onToggleEnhancedNotification = { enabled ->
                                        val latest = detailMessages.lastOrNull()
                                        if (latest != null) {
                                            viewModel.setConversationEnhancedEnabled(
                                                conversationKey = conversationKey,
                                                senderName = latest.senderName,
                                                source = latest.source,
                                                isGroupChat = detailMessages.any { it.isGroupChat || !it.subSender.isNullOrBlank() },
                                                enabled = enabled,
                                            )
                                        }
                                    },
                                    onDeleteConversation = {
                                        viewModel.deleteConversation(conversationKey)
                                        navController.popBackStack()
                                    },
                                    onOpenExternalChat = { src, pkg ->
                                        handleOpenExternalChat(conversationKey, src, pkg)
                                    },
                                    onMessageCopied = {
                                        scope.launch { snackbarHostState.showSnackbar("已複製訊息") }
                                    },
                                )
                            }
                            }

                            // 首次安裝的權限導覽橫幅
                            val currentOnboardingStep = onboardingStep
                            if (currentOnboardingStep != null) {
                                OnboardingGuide(
                                    step = currentOnboardingStep,
                                    notificationAccessGranted = uiState.permissionStatus.notificationListenerGranted,
                                    postNotificationsGranted = uiState.permissionStatus.postNotificationsGranted,
                                    overlayPermissionGranted = uiState.permissionStatus.overlayPermissionGranted,
                                    onGrantNotificationAccess = openListenerSettings,
                                    onGrantPostNotifications = requestPostNotifications,
                                    onGoToBubbleTab = {
                                        navController.navigate(ROUTE_BUBBLE) {
                                            popUpTo(ROUTE_INBOX) { saveState = true }
                                            launchSingleTop = true
                                        }
                                        // 使用者已看過教學步驟 → 前進到最後的權限步驟
                                        onboardingStep = OnboardingStep.OVERLAY_PERMISSION
                                    },
                                    onGrantOverlayPermission = openOverlaySettings,
                                    onFinish = {
                                        viewModel.completeOnboarding()
                                        onboardingStep = null
                                    },
                                    onSkip = {
                                        viewModel.completeOnboarding()
                                        onboardingStep = null
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // In-App Floating Bubbles fallback (supports free-drag, edge-docking, and multi-sender independent bubbles)
        if (inAppBubbles.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                InAppFloatingBubblesLayer(
                    bubbles = inAppBubbles,
                    preferences = uiState.preferences.bubble,
                    onDragMoved = viewModel::handleInAppBubbleDrag,
                    onDragCommitted = viewModel::commitInAppBubblePosition,
                    onEdgeDock = viewModel::handleInAppBubbleEdgeDock,
                    onEdgeUndock = viewModel::handleInAppBubbleUndock,
                    onSwipeAction = { state, dir, action ->
                        viewModel.handleInAppBubbleSwipe(dir, action, state)
                    },
                    onTapBubble = viewModel::handleInAppBubbleTap,
                    onTapMessageText = viewModel::handleInAppBubbleMessageTextTap,
                    onAutoHidden = viewModel::dismissInAppBubble,
                )
            }
        }
    }
}

@Composable
private fun LeftAppDrawerContent(
    uiState: MainUiState,
    selectedRoute: String,
    onSelectRoute: (String) -> Unit,
    onToggleMasterEnabled: (Boolean) -> Unit,
) {
    val masterEnabled = uiState.preferences.masterEnabled
    val totalUnread = remember(uiState.conversations) {
        uiState.conversations.sumOf { it.unreadCount }
    }

    ModalDrawerSheet(
        modifier = Modifier
            .width(300.dp)
            .testTag("left_navigation_drawer"),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 16.dp),
        ) {
            // Drawer App Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "V${BuildConfig.VERSION_NAME} • 純本機運作 • 已儲存 ${uiState.totalMessageCount} / ${uiState.maxRetentionCount} 則",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // App Master Switch (moved into Left Drawer)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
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
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = if (masterEnabled) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsOff
                        },
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "App 總開關",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    HelpIconButton(
                        title = "App 總開關",
                        description = if (masterEnabled) {
                            "目前運作中：會正常接收並預覽 LINE / LINE WORKS 訊息與懸浮氣泡。"
                        } else {
                            "目前已停用：會暫停接收新訊息、不彈出通知列預覽與小氣泡，但仍可瀏覽歷史紀錄。"
                        },
                        tint = if (masterEnabled) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        testTag = "help_master_switch",
                    )
                    com.example.ui.components.CompactSwitch(
                        checked = masterEnabled,
                        onCheckedChange = onToggleMasterEnabled,
                        testTag = "master_switch",
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "功能選單",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )

            NavigationDrawerItem(
                selected = selectedRoute == ROUTE_INBOX,
                onClick = { onSelectRoute(ROUTE_INBOX) },
                icon = {
                    Icon(
                        imageVector = if (selectedRoute == ROUTE_INBOX) Icons.Rounded.Forum else Icons.Outlined.Forum,
                        contentDescription = stringResource(R.string.nav_inbox),
                    )
                },
                label = { Text(stringResource(R.string.nav_inbox)) },
                badge = if (totalUnread > 0) {
                    {
                        Text(
                            text = "$totalUnread",
                            style = MonoCounterStyle,
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("nav_inbox_tab"),
            )

            NavigationDrawerItem(
                selected = selectedRoute == ROUTE_BUBBLE,
                onClick = { onSelectRoute(ROUTE_BUBBLE) },
                icon = {
                    Icon(
                        imageVector = if (selectedRoute == ROUTE_BUBBLE) Icons.Rounded.BubbleChart else Icons.Outlined.BubbleChart,
                        contentDescription = stringResource(R.string.nav_bubble),
                    )
                },
                label = { Text(stringResource(R.string.nav_bubble)) },
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("nav_bubble_tab"),
            )

            NavigationDrawerItem(
                selected = selectedRoute == ROUTE_CHAT_CONTROLS,
                onClick = { onSelectRoute(ROUTE_CHAT_CONTROLS) },
                icon = {
                    Icon(
                        imageVector = if (selectedRoute == ROUTE_CHAT_CONTROLS) Icons.Rounded.NotificationsPaused else Icons.Outlined.NotificationsPaused,
                        contentDescription = stringResource(R.string.nav_chat_controls),
                    )
                },
                label = { Text(stringResource(R.string.nav_chat_controls)) },
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("nav_chat_controls_tab"),
            )

            NavigationDrawerItem(
                selected = selectedRoute == ROUTE_SETTINGS,
                onClick = { onSelectRoute(ROUTE_SETTINGS) },
                icon = {
                    Icon(
                        imageVector = if (selectedRoute == ROUTE_SETTINGS) Icons.Rounded.Tune else Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.nav_settings),
                    )
                },
                label = { Text(stringResource(R.string.nav_settings)) },
                modifier = Modifier
                    .padding(NavigationDrawerItemDefaults.ItemPadding)
                    .testTag("nav_settings_tab"),
            )

            Spacer(modifier = Modifier.weight(1f))

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "操作小技巧",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                HelpIconButton(
                    title = "操作小技巧",
                    description = "• 長按任一聊天室卡片可快速開啟 LINE、切換該聊天室的增強通知或刪除本機歷史紀錄。\n• 長按懸浮小氣泡約 1 秒（震動解鎖後），即可拖曳移動氣泡的位置，放開後會自動記住最後停放的位置。",
                    testTag = "help_drawer_tips",
                )
            }
        }
    }
}
