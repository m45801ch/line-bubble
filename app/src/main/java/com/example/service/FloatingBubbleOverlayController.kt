package com.example.service

import android.animation.ValueAnimator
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
import android.view.animation.DecelerateInterpolator
import com.example.MainActivity
import com.example.data.AvatarStore
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.MessageRepository
import com.example.data.PendingIntentStore
import com.example.data.PreferencesRepository
import com.example.data.SwipeDirection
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
        var dragBaseX: Int = layoutParams.x,
        var dragBaseY: Int = layoutParams.y,
        var savedPreDockX: Int = layoutParams.x,
        var savedPreDockY: Int = layoutParams.y,
        var fadeRunnable: Runnable? = null,
        var messageHideRunnable: Runnable? = null,
        var dockRunnable: Runnable? = null,
        var hideRunnable: Runnable? = null,
        var springAnimator: ValueAnimator? = null,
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
        val unreadCount = recent.count { !it.isRead }.coerceAtLeast(1)

        val baseState = ActiveBubbleState(
            conversationKey = conversationKey,
            source = latest.source,
            senderName = latest.senderName,
            packageName = latest.packageName,
            latestMessage = latest.messageText,
            subSender = latest.subSender,
            unreadCount = unreadCount,
            avatarBitmap = avatarStore.get(conversationKey),
            timestamp = latest.timestamp,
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
                    isEdgeDocked = false,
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
                isEdgeDocked = false,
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
                existing.state = baseState.copy(isEdgeDocked = false, isMessageAutoHidden = false)
                existing.layoutParams.x = existing.savedPreDockX
                existing.layoutParams.y = existing.savedPreDockY
                existing.dragBaseX = existing.layoutParams.x
                existing.dragBaseY = existing.layoutParams.y
                existing.view.visibility = View.VISIBLE
                existing.view.bind(existing.state, prefs)
                try {
                    wm.updateViewLayout(existing.view, existing.layoutParams)
                } catch (_: Exception) {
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
        val minSizePx = (prefs.bubbleSizeDp * density).toInt()
        val maxStartX = (screenW - minSizePx).coerceAtLeast(0)
        val minStartY = (24 * density).toInt().coerceAtMost((screenH - minSizePx).coerceAtLeast(0))
        val maxStartY = (screenH - minSizePx).coerceAtLeast(minStartY)

        val slot = activeSystemOverlays.size
        val baseSavedX = prefs.lastPositionXDp?.let { (it * density).toInt() } ?: (24 * density).toInt()
        val baseSavedY = prefs.lastPositionYDp?.let { (it * density).toInt() } ?: (120 * density).toInt()
        val startX = baseSavedX.coerceIn(0, maxStartX)
        val startY = (baseSavedY + (slot % 4) * ((prefs.bubbleSizeDp + 24) * density).toInt())
            .coerceIn(minStartY, maxStartY)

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
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        lateinit var managed: ManagedOverlayBubble

        val view = BubbleOverlayView(
            context = hostContext,
            onDragMoved = { dx, dy, isFinal ->
                managed.springAnimator?.cancel()
                managed.springAnimator = null
                val curScreenW = hostContext.resources.displayMetrics.widthPixels
                val curScreenH = hostContext.resources.displayMetrics.heightPixels
                val maxX = (curScreenW - managed.view.width.coerceAtLeast((prefs.bubbleSizeDp * density).toInt())).coerceAtLeast(0)
                val maxY = (curScreenH - managed.view.height.coerceAtLeast((prefs.bubbleSizeDp * density).toInt())).coerceAtLeast(0)
                val nextX = (managed.dragBaseX + dx.toInt()).coerceIn(0, maxX)
                val nextY = (managed.dragBaseY + dy.toInt()).coerceIn((24 * density).toInt().coerceAtMost(maxY), maxY)
                managed.layoutParams.x = nextX
                managed.layoutParams.y = nextY
                if (isFinal) {
                    managed.dragBaseX = nextX
                    managed.dragBaseY = nextY
                    managed.savedPreDockX = nextX
                    managed.savedPreDockY = nextY
                    val savedXDp = nextX / density
                    val savedYDp = nextY / density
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
            onSwipePreviewOffset = { dx, dy, springBack ->
                val screenW = context.resources.displayMetrics.widthPixels
                val screenH = context.resources.displayMetrics.heightPixels
                val maxX = (screenW - managed.view.width.coerceAtLeast((prefs.bubbleSizeDp * density).toInt())).coerceAtLeast(0)
                val maxY = (screenH - managed.view.height.coerceAtLeast((prefs.bubbleSizeDp * density).toInt())).coerceAtLeast(0)
                val minY = (24 * density).toInt().coerceAtMost(maxY)

                if (!springBack) {
                    managed.springAnimator?.cancel()
                    managed.springAnimator = null
                    managed.layoutParams.x = (managed.dragBaseX + dx.toInt()).coerceIn(0, maxX)
                    managed.layoutParams.y = (managed.dragBaseY + dy.toInt()).coerceIn(minY, maxY)
                    try {
                        wm.updateViewLayout(managed.view, managed.layoutParams)
                    } catch (_: Exception) {
                    }
                } else {
                    val fromX = managed.layoutParams.x
                    val fromY = managed.layoutParams.y
                    val toX = managed.dragBaseX.coerceIn(0, maxX)
                    val toY = managed.dragBaseY.coerceIn(minY, maxY)
                    if (fromX == toX && fromY == toY) return@BubbleOverlayView

                    managed.springAnimator?.cancel()
                    managed.springAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 180L
                        interpolator = DecelerateInterpolator()
                        addUpdateListener { anim ->
                            if (!activeSystemOverlays.containsKey(conversationKey)) return@addUpdateListener
                            val f = anim.animatedValue as Float
                            managed.layoutParams.x = (fromX + (toX - fromX) * f).toInt()
                            managed.layoutParams.y = (fromY + (toY - fromY) * f).toInt()
                            try {
                                wm.updateViewLayout(managed.view, managed.layoutParams)
                            } catch (_: Exception) {
                            }
                        }
                        start()
                    }
                }
            },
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
                        scheduleTimers(managed, activePrefs)
                    },
                    onDismiss = { dismissSystemOverlay(conversationKey) },
                )
            },
            onTapEdgeHandle = {
                undockSystemBubble(managed)
            },
            onInteractionStart = {
                managed.springAnimator?.cancel()
                managed.springAnimator = null
                cancelTimers(managed)
                managed.dragBaseX = managed.layoutParams.x
                managed.dragBaseY = managed.layoutParams.y
                managed.view.animate().alpha(activePrefs.bubbleOpacityPercent / 100f).setDuration(120L).start()
            },
            onInteractionCancel = {
                scheduleTimers(managed, activePrefs)
            },
        )

        managed = ManagedOverlayBubble(
            key = conversationKey,
            view = view,
            layoutParams = params,
            state = baseState,
            dragBaseX = startX,
            dragBaseY = startY,
            savedPreDockX = startX,
            savedPreDockY = startY,
        )

        try {
            wm.addView(view, params)
            activeSystemOverlays[conversationKey] = managed
            view.bind(baseState, prefs)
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
                managed.state = managed.state.copy(isMessageAutoHidden = true)
                managed.view.bind(managed.state, activePrefs)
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

    private fun dockSystemBubbleToNearestEdge(managed: ManagedOverlayBubble) {
        val wm = windowManager ?: return
        val screenW = context.resources.displayMetrics.widthPixels
        val density = context.resources.displayMetrics.density
        val dockedWidthDp = (activePrefs.dockedSizeDp.coerceIn(32, 80) * 0.56f).coerceIn(22f, 44f)
        val tabWidthPx = (dockedWidthDp * density).toInt()

        managed.savedPreDockX = managed.layoutParams.x
        managed.savedPreDockY = managed.layoutParams.y

        val dockRight = managed.layoutParams.x + (managed.view.width / 2) > (screenW / 2)
        managed.state = managed.state.copy(isEdgeDocked = true, dockedRightEdge = dockRight)
        managed.view.bind(managed.state, activePrefs)

        managed.layoutParams.x = if (dockRight) (screenW - tabWidthPx).coerceAtLeast(0) else 0
        managed.view.alpha = (activePrefs.dockedOpacityPercent / 100f).coerceIn(0.15f, 1f)
        try {
            wm.updateViewLayout(managed.view, managed.layoutParams)
        } catch (_: Exception) {
        }
    }

    private fun undockSystemBubble(managed: ManagedOverlayBubble) {
        val wm = windowManager ?: return
        managed.state = managed.state.copy(isEdgeDocked = false)
        managed.layoutParams.x = managed.savedPreDockX
        managed.layoutParams.y = managed.savedPreDockY
        managed.dragBaseX = managed.savedPreDockX
        managed.dragBaseY = managed.savedPreDockY
        managed.view.bind(managed.state, activePrefs)
        try {
            wm.updateViewLayout(managed.view, managed.layoutParams)
        } catch (_: Exception) {
        }
        animateInAndScheduleTimers(managed, activePrefs)
    }

    private fun dismissSystemOverlay(conversationKey: String) {
        val managed = activeSystemOverlays.remove(conversationKey) ?: return
        managed.springAnimator?.cancel()
        managed.springAnimator = null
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
