package com.example.service

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.example.MainActivity
import com.example.data.AvatarStore
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.PreferencesRepository
import com.example.data.SwipeDirection
import com.example.ui.components.EdgeDockGeometry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class FloatingBubbleOverlayController(
    private val context: Context,
    private val messageRepository: MessageRepository,
    private val preferencesRepository: PreferencesRepository,
    private val pendingIntentStore: PendingIntentStore,
    private val previewNotificationManager: PreviewNotificationManager,
    private val avatarStore: AvatarStore,
) {
    private data class ManagedOverlayBubble(
        val key: String,
        val view: BubbleOverlayView,
        val layoutParams: WindowManager.LayoutParams,
        var state: ActiveBubbleState,
        var avatarX: Int = 0,
        var avatarY: Int = 0,
        var dragBaseAvatarX: Int = 0,
        var dragBaseY: Int = 0,
        var dragBaseWindowX: Int = layoutParams.x,
        var dragBaseWindowY: Int = layoutParams.y,
        var savedPreDockAvatarX: Int = 0,
        var savedPreDockY: Int = 0,
        var fadeRunnable: Runnable? = null,
        var messageHideRunnable: Runnable? = null,
        var dockRunnable: Runnable? = null,
        var hideRunnable: Runnable? = null,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _inAppBubbles = MutableStateFlow<List<ActiveBubbleState>>(emptyList())
    val inAppBubbles: StateFlow<List<ActiveBubbleState>> = _inAppBubbles.asStateFlow()

    private val _lastBubbleFeedback = MutableStateFlow<String?>(null)
    val lastBubbleFeedback: StateFlow<String?> = _lastBubbleFeedback.asStateFlow()

    private var overlayContext: Context? = null
    private var windowManager: WindowManager? = null
    private val activeSystemOverlays = ConcurrentHashMap<String, ManagedOverlayBubble>()
    private var activePrefs: BubblePreferences = BubblePreferences()

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun showBubbleForConversation(conversationKey: String) {
        scope.launch {
            showBubbleForConversationNow(conversationKey)
        }
    }

    suspend fun showBubbleForConversationNow(
        conversationKey: String,
        preloadedPrefs: BubblePreferences? = null,
    ) {
        val prefs = preloadedPrefs ?: preferencesRepository.preferencesFlow.first().bubble
        if (!prefs.bubbleEnabled) return

        val recent = messageRepository.getRecentMessagesForNotification(conversationKey, limit = 10)
        val latest = recent.lastOrNull() ?: return
        val unreadCount = messageRepository.getUnreadCountForConversation(conversationKey).coerceAtLeast(1)
        val isGroupChat = recent.any { it.isGroupChat || !it.subSender.isNullOrBlank() }
        val memberAvatar = latest.subSender
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { member ->
                avatarStore.get(AvatarStore.buildMemberAvatarKey(conversationKey, member))
                    ?: avatarStore.get(MessageRepository.buildConversationKey(latest.source, member))
            }

        val baseState = ActiveBubbleState(
            conversationKey = conversationKey,
            source = latest.source,
            senderName = latest.senderName,
            packageName = latest.packageName,
            latestMessage = latest.messageText,
            subSender = latest.subSender,
            unreadCount = unreadCount,
            avatarBitmap = memberAvatar ?: avatarStore.get(conversationKey),
            timestamp = latest.timestamp,
            isGroupChat = isGroupChat,
        )

        withContext(Dispatchers.Main.immediate) {
            activePrefs = prefs
            if (canDrawOverlays()) {
                _inAppBubbles.value = emptyList()
                showOrUpdateSystemOverlay(
                    conversationKey = conversationKey,
                    baseState = baseState,
                    prefs = prefs,
                )
            } else {
                updateInAppBubbleList(
                    conversationKey = conversationKey,
                    baseState = baseState,
                    prefs = prefs,
                )
            }
        }
    }

    fun dismissBubble(conversationKey: String) {
        mainHandler.post {
            _inAppBubbles.value = _inAppBubbles.value.filterNot { it.conversationKey == conversationKey }
            dismissSystemOverlay(conversationKey)
        }
    }

    fun dismissAllBubbles() {
        mainHandler.post {
            _inAppBubbles.value = emptyList()
            activeSystemOverlays.keys.toList().forEach { dismissSystemOverlay(it) }
        }
    }

    fun consumeFeedback() {
        _lastBubbleFeedback.value = null
    }

    fun handleInAppDrag(conversationKey: String, offsetXDp: Float, offsetYDp: Float) {
        _inAppBubbles.value = _inAppBubbles.value.map {
            if (it.conversationKey == conversationKey) {
                it.copy(offsetXDp = offsetXDp, offsetYDp = offsetYDp)
            } else {
                it
            }
        }
    }

    fun commitInAppPosition(conversationKey: String, offsetXDp: Float, offsetYDp: Float) {
        handleInAppDrag(conversationKey, offsetXDp, offsetYDp)
        activePrefs = activePrefs.copy(lastPositionXDp = offsetXDp, lastPositionYDp = offsetYDp)
        scope.launch {
            preferencesRepository.setBubbleLastPositionDp(offsetXDp, offsetYDp)
        }
    }

    fun handleInAppEdgeDock(conversationKey: String, dockRight: Boolean) {
        _inAppBubbles.value = _inAppBubbles.value.map {
            if (it.conversationKey == conversationKey) {
                it.copy(isEdgeDocked = true, dockedRightEdge = dockRight)
            } else {
                it
            }
        }
    }

    fun handleInAppUndock(conversationKey: String) {
        _inAppBubbles.value = _inAppBubbles.value.map {
            if (it.conversationKey == conversationKey) {
                it.copy(isEdgeDocked = false, timestamp = System.currentTimeMillis())
            } else {
                it
            }
        }
    }

    fun handleInAppSwipe(direction: SwipeDirection, action: BubbleSwipeAction, state: ActiveBubbleState) {
        executeSwipeAction(
            action = action,
            state = state,
            isSystemOverlay = false,
            onToggleMessage = {
                val currentlyShown = (state.showMessageOverride ?: activePrefs.showMessageContent) && !state.isMessageAutoHidden
                _inAppBubbles.value = _inAppBubbles.value.map {
                    if (it.conversationKey == state.conversationKey) {
                        it.copy(showMessageOverride = !currentlyShown, isMessageAutoHidden = false)
                    } else {
                        it
                    }
                }
            },
            onDismiss = {
                _inAppBubbles.value = _inAppBubbles.value.filterNot { it.conversationKey == state.conversationKey }
            },
        )
    }

    fun handleInAppTap(state: ActiveBubbleState) {
        executeSwipeAction(
            action = activePrefs.tapAction,
            state = state,
            isSystemOverlay = false,
            onToggleMessage = {
                val currentlyShown = (state.showMessageOverride ?: activePrefs.showMessageContent) && !state.isMessageAutoHidden
                _inAppBubbles.value = _inAppBubbles.value.map {
                    if (it.conversationKey == state.conversationKey) {
                        it.copy(showMessageOverride = !currentlyShown, isMessageAutoHidden = false)
                    } else {
                        it
                    }
                }
            },
            onDismiss = {
                _inAppBubbles.value = _inAppBubbles.value.filterNot { it.conversationKey == state.conversationKey }
            },
        )
    }

    /**
     * 點擊氣泡中的訊息框文字 → 進入該 App 的訊息記錄介面。
     */
    fun handleInAppMessageTextTap(state: ActiveBubbleState) {
        executeSwipeAction(
            action = BubbleSwipeAction.OPEN_SOURCE_APP,
            state = state,
            isSystemOverlay = false,
            onToggleMessage = {},
            onDismiss = {
                _inAppBubbles.value = _inAppBubbles.value.filterNot { it.conversationKey == state.conversationKey }
            },
        )
    }

    private fun updateInAppBubbleList(
        conversationKey: String,
        baseState: ActiveBubbleState,
        prefs: BubblePreferences,
    ) {
        val current = _inAppBubbles.value.toMutableList()
        val existingIndex = current.indexOfFirst { it.conversationKey == conversationKey }
        val savedX = prefs.lastPositionXDp ?: 24f
        val savedY = prefs.lastPositionYDp ?: 82f

        if (!prefs.separateBubblesPerSender) {
            val preserved = current.firstOrNull()
            val merged = if (preserved != null) {
                baseState.copy(
                    offsetXDp = preserved.offsetXDp,
                    offsetYDp = preserved.offsetYDp,
                    // 保留既有的貼邊狀態：氣泡已貼邊時，新訊息到達仍應維持沒入邊緣的效果。
                    isEdgeDocked = preserved.isEdgeDocked,
                    dockedRightEdge = preserved.dockedRightEdge,
                )
            } else {
                baseState.copy(offsetXDp = savedX, offsetYDp = savedY)
            }
            _inAppBubbles.value = listOf(merged)
            return
        }

        if (existingIndex >= 0) {
            val prev = current[existingIndex]
            current[existingIndex] = baseState.copy(
                offsetXDp = prev.offsetXDp,
                offsetYDp = prev.offsetYDp,
                // 保留既有的貼邊狀態：氣泡已貼邊時，新訊息到達仍應維持沒入邊緣的效果。
                isEdgeDocked = prev.isEdgeDocked,
                dockedRightEdge = prev.dockedRightEdge,
                showMessageOverride = prev.showMessageOverride,
            )
        } else {
            val slot = current.size
            val yOffset = savedY + (slot % 4) * (prefs.bubbleSizeDp + 22f)
            current.add(baseState.copy(offsetXDp = savedX, offsetYDp = yOffset))
        }
        _inAppBubbles.value = current
    }

    private fun resolveOverlayHost(): Pair<Context, WindowManager> {
        val cachedCtx = overlayContext
        val cachedWm = windowManager
        if (cachedCtx != null && cachedWm != null) {
            return cachedCtx to cachedWm
        }
        val hostCtx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
                val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
                if (display != null) {
                    context.createDisplayContext(display)
                        .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                } else {
                    context
                }
            }.getOrDefault(context)
        } else {
            context
        }
        val wm = (hostCtx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
            ?: (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
        overlayContext = hostCtx
        windowManager = wm
        return hostCtx to wm
    }

    private fun applyAvatarPositionAndMeasure(
        managed: ManagedOverlayBubble,
        targetAvatarX: Int,
        targetAvatarY: Int,
        prefs: BubblePreferences,
        hostContext: Context,
    ) {
        val density = hostContext.resources.displayMetrics.density
        val screenW = hostContext.resources.displayMetrics.widthPixels
        val screenH = hostContext.resources.displayMetrics.heightPixels
        val avatarSizePx = (prefs.bubbleSizeDp.coerceIn(44, 88) * density).toInt()
        val maxAvatarX = (screenW - avatarSizePx).coerceAtLeast(0)
        val minAvatarY = (24 * density).toInt().coerceAtMost((screenH - avatarSizePx).coerceAtLeast(0))
        val maxAvatarY = (screenH - avatarSizePx).coerceAtLeast(minAvatarY)

        val clampedAvatarX = targetAvatarX.coerceIn(0, maxAvatarX)
        val clampedAvatarY = targetAvatarY.coerceIn(minAvatarY, maxAvatarY)
        val messageOnLeft = (clampedAvatarX + avatarSizePx / 2) > (screenW / 2)

        if (managed.state.showMessageOnLeft != messageOnLeft) {
            managed.state = managed.state.copy(showMessageOnLeft = messageOnLeft)
            managed.view.bind(managed.state, prefs)
        }

        managed.view.measure(
            View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.AT_MOST),
        )
        val viewW = managed.view.measuredWidth.coerceAtLeast(avatarSizePx)
        val viewH = managed.view.measuredHeight.coerceAtLeast(avatarSizePx)
        val avatarLeftInView = managed.view.computeAvatarLeftOffsetInViewPx(screenW, screenH)

        managed.avatarX = clampedAvatarX
        managed.avatarY = clampedAvatarY
        managed.layoutParams.x = (clampedAvatarX - avatarLeftInView).coerceIn(0, (screenW - viewW).coerceAtLeast(0))
        managed.layoutParams.y = (clampedAvatarY - managed.view.paddingTop).coerceIn(0, (screenH - viewH).coerceAtLeast(0))
    }

    private fun showOrUpdateSystemOverlay(
        conversationKey: String,
        baseState: ActiveBubbleState,
        prefs: BubblePreferences,
    ) {
        val (hostContext, wm) = resolveOverlayHost()

        if (!prefs.separateBubblesPerSender) {
            activeSystemOverlays.keys
                .filter { it != conversationKey }
                .forEach { dismissSystemOverlay(it) }
        }

        val existing = activeSystemOverlays[conversationKey]
        if (existing != null) {
            if (existing.view.isAttachedToWindow) {
                val wasEdgeDocked = existing.state.isEdgeDocked
                val dockedRight = existing.state.dockedRightEdge
                existing.state = baseState.copy(
                    // 保留既有的貼邊狀態：氣泡已貼邊時，新訊息到達仍應維持沒入邊緣的效果。
                    isEdgeDocked = wasEdgeDocked,
                    dockedRightEdge = dockedRight,
                    isMessageAutoHidden = false,
                    showMessageOnLeft = existing.state.showMessageOnLeft,
                )
                existing.view.visibility = View.VISIBLE
                existing.view.bind(existing.state, prefs)
                if (wasEdgeDocked) {
                    // 已貼邊：重新套用貼邊位置，維持圓形一半沒入螢幕邊緣
                    dockSystemBubbleToNearestEdge(existing, keepExistingSide = true)
                } else {
                    applyAvatarPositionAndMeasure(
                        managed = existing,
                        targetAvatarX = existing.savedPreDockAvatarX,
                        targetAvatarY = existing.savedPreDockY,
                        prefs = prefs,
                        hostContext = hostContext,
                    )
                    existing.dragBaseAvatarX = existing.avatarX
                    existing.dragBaseY = existing.avatarY
                    existing.dragBaseWindowX = existing.layoutParams.x
                    existing.dragBaseWindowY = existing.layoutParams.y
                    try {
                        wm.updateViewLayout(existing.view, existing.layoutParams)
                    } catch (_: Exception) {
                    }
                }
                animateInAndScheduleTimers(existing, prefs)
                return
            } else {
                // View was detached by system while in background: clean up and re-add freshly
                activeSystemOverlays.remove(conversationKey)
                cancelTimers(existing)
            }
        }

        val density = hostContext.resources.displayMetrics.density
        val screenW = hostContext.resources.displayMetrics.widthPixels
        val screenH = hostContext.resources.displayMetrics.heightPixels
        val avatarSizePx = (prefs.bubbleSizeDp.coerceIn(44, 88) * density).toInt()
        val maxStartX = (screenW - avatarSizePx).coerceAtLeast(0)
        val minStartY = (24 * density).toInt().coerceAtMost((screenH - avatarSizePx).coerceAtLeast(0))
        val maxStartY = (screenH - avatarSizePx).coerceAtLeast(minStartY)

        val slot = activeSystemOverlays.size
        val baseSavedX = prefs.lastPositionXDp?.let { (it * density).toInt() } ?: (24 * density).toInt()
        val baseSavedY = prefs.lastPositionYDp?.let { (it * density).toInt() } ?: (120 * density).toInt()
        val startAvatarX = baseSavedX.coerceIn(0, maxStartX)
        val startAvatarY = (baseSavedY + (slot % 4) * ((prefs.bubbleSizeDp + 24) * density).toInt())
            .coerceIn(minStartY, maxStartY)
        val initialMessageOnLeft = (startAvatarX + avatarSizePx / 2) > (screenW / 2)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                // 允許視窗延伸到螢幕外，貼邊時圓形才能真的沒入螢幕邊緣一半。
                // 缺少此旗標時，系統會把 overlay 視窗裁切在螢幕邊界內，
                // 導致「即時預覽」看起來沒入、但真實懸浮氣泡卻沒有。
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startAvatarX
            y = startAvatarY
        }

        lateinit var managed: ManagedOverlayBubble

        val view = BubbleOverlayView(
            context = hostContext,
            onDragMoved = { dx, dy, isFinal ->
                val nextAvatarX = managed.dragBaseAvatarX + dx.toInt()
                val nextAvatarY = managed.dragBaseY + dy.toInt()
                applyAvatarPositionAndMeasure(
                    managed = managed,
                    targetAvatarX = nextAvatarX,
                    targetAvatarY = nextAvatarY,
                    prefs = activePrefs,
                    hostContext = hostContext,
                )
                if (isFinal) {
                    managed.dragBaseAvatarX = managed.avatarX
                    managed.dragBaseY = managed.avatarY
                    managed.dragBaseWindowX = managed.layoutParams.x
                    managed.dragBaseWindowY = managed.layoutParams.y
                    managed.savedPreDockAvatarX = managed.avatarX
                    managed.savedPreDockY = managed.avatarY
                    val savedXDp = managed.avatarX / density
                    val savedYDp = managed.avatarY / density
                    activePrefs = activePrefs.copy(lastPositionXDp = savedXDp, lastPositionYDp = savedYDp)
                    scope.launch {
                        preferencesRepository.setBubbleLastPositionDp(savedXDp, savedYDp)
                    }
                }
                try {
                    wm.updateViewLayout(managed.view, managed.layoutParams)
                } catch (_: Exception) {
                }
            },
            onSwipePreviewOffset = { _, _, _ -> },
            onSwipeAction = { _, action ->
                executeSwipeAction(
                    action = action,
                    state = managed.state,
                    isSystemOverlay = true,
                    onToggleMessage = {
                        val currentlyShown = (managed.state.showMessageOverride ?: activePrefs.showMessageContent) && !managed.state.isMessageAutoHidden
                        managed.state = managed.state.copy(
                            showMessageOverride = !currentlyShown,
                            isMessageAutoHidden = false,
                        )
                        managed.view.bind(managed.state, activePrefs)
                        applyAvatarPositionAndMeasure(
                            managed = managed,
                            targetAvatarX = managed.avatarX,
                            targetAvatarY = managed.avatarY,
                            prefs = activePrefs,
                            hostContext = hostContext,
                        )
                        managed.dragBaseWindowX = managed.layoutParams.x
                        managed.dragBaseWindowY = managed.layoutParams.y
                        try {
                            wm.updateViewLayout(managed.view, managed.layoutParams)
                        } catch (_: Exception) {
                        }
                        scheduleTimers(managed, activePrefs)
                    },
                    onDismiss = { dismissSystemOverlay(conversationKey) },
                )
            },
            onTapBubble = {
                executeSwipeAction(
                    action = activePrefs.tapAction,
                    state = managed.state,
                    isSystemOverlay = true,
                    onToggleMessage = {
                        val currentlyShown = (managed.state.showMessageOverride ?: activePrefs.showMessageContent) && !managed.state.isMessageAutoHidden
                        managed.state = managed.state.copy(
                            showMessageOverride = !currentlyShown,
                            isMessageAutoHidden = false,
                        )
                        managed.view.bind(managed.state, activePrefs)
                        applyAvatarPositionAndMeasure(
                            managed = managed,
                            targetAvatarX = managed.avatarX,
                            targetAvatarY = managed.avatarY,
                            prefs = activePrefs,
                            hostContext = hostContext,
                        )
                        managed.dragBaseWindowX = managed.layoutParams.x
                        managed.dragBaseWindowY = managed.layoutParams.y
                        try {
                            wm.updateViewLayout(managed.view, managed.layoutParams)
                        } catch (_: Exception) {
                        }
                        scheduleTimers(managed, activePrefs)
                    },
                    onDismiss = { dismissSystemOverlay(conversationKey) },
                )
            },
            onTapMessageText = {
                // 點擊訊息框文字 → 預設進入該 App 的訊息記錄介面
                executeSwipeAction(
                    action = BubbleSwipeAction.OPEN_SOURCE_APP,
                    state = managed.state,
                    isSystemOverlay = true,
                    onToggleMessage = {},
                    onDismiss = { dismissSystemOverlay(conversationKey) },
                )
            },
            onTapEdgeHandle = {
                undockSystemBubble(managed)
            },
            onInteractionStart = {
                cancelTimers(managed)
                managed.dragBaseAvatarX = managed.avatarX
                managed.dragBaseY = managed.avatarY
                managed.dragBaseWindowX = managed.layoutParams.x
                managed.dragBaseWindowY = managed.layoutParams.y
                managed.view.animate().alpha(activePrefs.bubbleOpacityPercent / 100f).setDuration(120L).start()
            },
            onInteractionCancel = {
                scheduleTimers(managed, activePrefs)
            },
        )

        val initialState = baseState.copy(showMessageOnLeft = initialMessageOnLeft)
        managed = ManagedOverlayBubble(
            key = conversationKey,
            view = view,
            layoutParams = params,
            state = initialState,
            avatarX = startAvatarX,
            avatarY = startAvatarY,
            dragBaseAvatarX = startAvatarX,
            dragBaseY = startAvatarY,
            savedPreDockAvatarX = startAvatarX,
            savedPreDockY = startAvatarY,
        )

        view.bind(initialState, prefs)
        applyAvatarPositionAndMeasure(
            managed = managed,
            targetAvatarX = startAvatarX,
            targetAvatarY = startAvatarY,
            prefs = prefs,
            hostContext = hostContext,
        )
        managed.dragBaseWindowX = params.x
        managed.dragBaseWindowY = params.y

        try {
            wm.addView(view, params)
            activeSystemOverlays[conversationKey] = managed
            animateInAndScheduleTimers(managed, prefs)
        } catch (_: Exception) {
            updateInAppBubbleList(conversationKey, baseState, prefs)
        }
    }

    private fun animateInAndScheduleTimers(managed: ManagedOverlayBubble, prefs: BubblePreferences) {
        managed.view.animate().cancel()
        val targetAlpha = (prefs.bubbleOpacityPercent / 100f).coerceIn(0.2f, 1f)
        // Start visible immediately so background battery/animation throttling never leaves alpha at 0f
        managed.view.visibility = View.VISIBLE
        managed.view.alpha = targetAlpha
        managed.view.scaleX = 0.88f
        managed.view.scaleY = 0.88f
        managed.view.animate()
            .alpha(targetAlpha)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180L)
            .start()
        scheduleTimers(managed, prefs)
    }

    private fun scheduleTimers(managed: ManagedOverlayBubble, prefs: BubblePreferences) {
        cancelTimers(managed)

        if (prefs.fadeAfterSeconds > 0 && !managed.state.isEdgeDocked) {
            val r = Runnable {
                val targetAlpha = (prefs.fadedOpacityPercent / 100f).coerceIn(0.1f, 1f)
                managed.view.animate().alpha(targetAlpha).setDuration(350L).start()
            }
            managed.fadeRunnable = r
            mainHandler.postDelayed(r, prefs.fadeAfterSeconds * 1000L)
        }

        val showMsg = (managed.state.showMessageOverride ?: prefs.showMessageContent) && !managed.state.isMessageAutoHidden
        if (prefs.messageAutoHideSeconds > 0 && showMsg && !managed.state.isEdgeDocked) {
            val r = Runnable {
                val hostCtx = overlayContext ?: context
                managed.state = managed.state.copy(isMessageAutoHidden = true)
                managed.view.bind(managed.state, activePrefs)
                applyAvatarPositionAndMeasure(
                    managed = managed,
                    targetAvatarX = managed.avatarX,
                    targetAvatarY = managed.avatarY,
                    prefs = activePrefs,
                    hostContext = hostCtx,
                )
                managed.dragBaseWindowX = managed.layoutParams.x
                managed.dragBaseWindowY = managed.layoutParams.y
                try {
                    windowManager?.updateViewLayout(managed.view, managed.layoutParams)
                } catch (_: Exception) {
                }
            }
            managed.messageHideRunnable = r
            mainHandler.postDelayed(r, prefs.messageAutoHideSeconds * 1000L)
        }

        if (prefs.edgeDockEnabled && prefs.edgeDockIdleSeconds > 0 && !managed.state.isEdgeDocked) {
            val r = Runnable {
                dockSystemBubbleToNearestEdge(managed)
            }
            managed.dockRunnable = r
            mainHandler.postDelayed(r, prefs.edgeDockIdleSeconds * 1000L)
        }

        if (prefs.autoHideSeconds > 0) {
            val r = Runnable { dismissSystemOverlay(managed.key) }
            managed.hideRunnable = r
            mainHandler.postDelayed(r, prefs.autoHideSeconds * 1000L)
        }
    }

    private fun cancelTimers(managed: ManagedOverlayBubble) {
        managed.fadeRunnable?.let { mainHandler.removeCallbacks(it) }
        managed.messageHideRunnable?.let { mainHandler.removeCallbacks(it) }
        managed.dockRunnable?.let { mainHandler.removeCallbacks(it) }
        managed.hideRunnable?.let { mainHandler.removeCallbacks(it) }
        managed.fadeRunnable = null
        managed.messageHideRunnable = null
        managed.dockRunnable = null
        managed.hideRunnable = null
    }

    /**
     * 將氣泡貼齊螢幕邊緣，讓圓形的一半沒入螢幕外。
     *
     * @param keepExistingSide 為 true 時保留既有的貼邊方向與還原位置
     *                          （用於新訊息到達時維持既有的貼邊狀態）。
     */
    private fun dockSystemBubbleToNearestEdge(
        managed: ManagedOverlayBubble,
        keepExistingSide: Boolean = false,
    ) {
        val wm = windowManager ?: return
        val hostCtx = overlayContext ?: context
        val screenW = hostCtx.resources.displayMetrics.widthPixels
        val screenH = hostCtx.resources.displayMetrics.heightPixels
        val density = hostCtx.resources.displayMetrics.density
        val avatarSizePx = (activePrefs.bubbleSizeDp.coerceIn(44, 88) * density).toInt()

        if (!keepExistingSide) {
            managed.savedPreDockAvatarX = managed.avatarX
            managed.savedPreDockY = managed.avatarY
        }

        val dockRight = if (keepExistingSide) {
            managed.state.dockedRightEdge
        } else {
            (managed.avatarX + avatarSizePx / 2) > (screenW / 2)
        }
        managed.state = managed.state.copy(isEdgeDocked = true, dockedRightEdge = dockRight)
        managed.view.bind(managed.state, activePrefs)
        managed.view.measure(
            View.MeasureSpec.makeMeasureSpec(screenW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(screenH, View.MeasureSpec.AT_MOST),
        )
        val dockW = managed.view.measuredWidth
        val dockH = managed.view.measuredHeight

        // 貼邊時讓圓形「一半」沒入螢幕邊界：
        // 視窗完整容納圓形（避免未貼邊那一側被裁切），
        // 再把視窗往螢幕外推，讓圓形中心落在螢幕邊緣上。
        // 與 App 內即時預覽共用同一套幾何計算（EdgeDockGeometry），
        // 確保「即時預覽所見即所得」與真實氣泡完全一致。
        //
        // 視窗寬度 = 圓形直徑 + 邊框寬度（見 BubbleOverlayView.desiredWidthPx），
        // 圓形繪製於視窗中央，因此以視窗寬度換算圓心位置即可對齊。
        managed.layoutParams.x = EdgeDockGeometry.dockedContainerOffsetX(
            containerWidthPx = dockW,
            screenWidthPx = screenW,
            dockRight = dockRight,
        )
        managed.layoutParams.y = managed.savedPreDockY.coerceIn(0, (screenH - dockH).coerceAtLeast(0))
        managed.view.alpha = (activePrefs.dockedOpacityPercent / 100f).coerceIn(0.15f, 1f)
        try {
            wm.updateViewLayout(managed.view, managed.layoutParams)
        } catch (_: Exception) {
        }
    }

    private fun undockSystemBubble(managed: ManagedOverlayBubble) {
        val wm = windowManager ?: return
        val hostCtx = overlayContext ?: context
        managed.state = managed.state.copy(isEdgeDocked = false)
        managed.view.bind(managed.state, activePrefs)
        applyAvatarPositionAndMeasure(
            managed = managed,
            targetAvatarX = managed.savedPreDockAvatarX,
            targetAvatarY = managed.savedPreDockY,
            prefs = activePrefs,
            hostContext = hostCtx,
        )
        managed.dragBaseAvatarX = managed.avatarX
        managed.dragBaseY = managed.avatarY
        managed.dragBaseWindowX = managed.layoutParams.x
        managed.dragBaseWindowY = managed.layoutParams.y
        try {
            wm.updateViewLayout(managed.view, managed.layoutParams)
        } catch (_: Exception) {
        }
        animateInAndScheduleTimers(managed, activePrefs)
    }

    private fun dismissSystemOverlay(conversationKey: String) {
        val managed = activeSystemOverlays.remove(conversationKey) ?: return
        cancelTimers(managed)
        managed.view.animate()
            .alpha(0f)
            .scaleX(0.8f)
            .scaleY(0.8f)
            .setDuration(180L)
            .withEndAction {
                try {
                    windowManager?.removeViewImmediate(managed.view)
                } catch (_: Exception) {
                }
            }
            .start()
    }

    private fun executeSwipeAction(
        action: BubbleSwipeAction,
        state: ActiveBubbleState,
        isSystemOverlay: Boolean,
        onToggleMessage: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        when (action) {
            BubbleSwipeAction.CLOSE_BUBBLE -> {
                onDismiss()
                _lastBubbleFeedback.value = "已關閉懸浮小氣泡"
            }

            BubbleSwipeAction.OPEN_CHAT -> {
                onDismiss()
                scope.launch { messageRepository.markConversationRead(state.conversationKey) }
                val result = ConversationLauncher.openConversation(
                    context = context,
                    pendingIntentStore = pendingIntentStore,
                    conversationKey = state.conversationKey,
                    source = state.source,
                    preferredPackageName = state.packageName,
                )
                if (result is LaunchChatResult.AppNotInstalled) {
                    _lastBubbleFeedback.value = "此裝置尚未安裝 ${result.source.displayName}，已改為開啟預覽"
                    openPreviewDetail(state.conversationKey)
                }
            }

            BubbleSwipeAction.OPEN_SOURCE_APP -> {
                onDismiss()
                scope.launch { messageRepository.markConversationRead(state.conversationKey) }
                previewNotificationManager.cancelConversationPreview(state.conversationKey)
                openPreviewDetail(state.conversationKey)
            }

            BubbleSwipeAction.OPEN_PREVIEW_APP -> {
                onDismiss()
                scope.launch { messageRepository.markConversationRead(state.conversationKey) }
                previewNotificationManager.cancelConversationPreview(state.conversationKey)
                openPreviewDetail(state.conversationKey)
            }

            BubbleSwipeAction.MARK_READ_AND_DISMISS -> {
                onDismiss()
                scope.launch { messageRepository.markConversationRead(state.conversationKey) }
                previewNotificationManager.cancelConversationPreview(state.conversationKey)
                _lastBubbleFeedback.value = "已將「${state.senderName}」標記為已讀"
            }

            BubbleSwipeAction.TOGGLE_MESSAGE_PREVIEW -> {
                onToggleMessage()
            }

            BubbleSwipeAction.NONE -> {
                if (isSystemOverlay) {
                    activeSystemOverlays[state.conversationKey]?.let { scheduleTimers(it, activePrefs) }
                }
            }
        }
    }

    private fun openPreviewDetail(conversationKey: String) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_CONVERSATION_KEY, conversationKey)
        }
        context.startActivity(intent)
    }

    companion object {
        fun buildOverlayPermissionIntent(context: Context): Intent {
            return Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
