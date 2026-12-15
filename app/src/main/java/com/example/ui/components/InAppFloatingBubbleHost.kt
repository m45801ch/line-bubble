package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppSource
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.SwipeDirection
import com.example.service.ActiveBubbleState
import com.example.service.BubbleMessageLine
import com.example.service.BubbleHaptics
import com.example.service.BubbleSwipePhysics
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.ui.theme.BubbleSenderNameDark
import com.example.ui.theme.BubbleSenderNameLight
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun InAppFloatingBubblesLayer(
    bubbles: List<ActiveBubbleState>,
    preferences: BubblePreferences,
    onDragMoved: (conversationKey: String, offsetXDp: Float, offsetYDp: Float) -> Unit,
    onDragCommitted: (conversationKey: String, offsetXDp: Float, offsetYDp: Float) -> Unit = { _, _, _ -> },
    onEdgeDock: (conversationKey: String, dockRight: Boolean) -> Unit,
    onEdgeUndock: (conversationKey: String) -> Unit,
    onSwipeAction: (ActiveBubbleState, SwipeDirection, BubbleSwipeAction) -> Unit,
    onTapBubble: (ActiveBubbleState) -> Unit,
    onTapMessageText: (ActiveBubbleState) -> Unit,
    onAutoHidden: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (bubbles.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = maxWidth.value
        val maxH = maxHeight.value
        val density = LocalDensity.current
        val dockedSizePx = with(density) {
            preferences.dockedSizeDp.coerceIn(32, 80).dp.toPx().toInt()
        }
        val dockedGapPx = with(density) { 6.dp.toPx().toInt() }
        val maxDockY = with(density) {
            (maxHeight.toPx() - dockedSizePx).toInt().coerceAtLeast(0)
        }

        // 多個貼邊氣泡若 Y 相同會互相覆蓋，這裡統一算出彼此不重疊的 Y。
        val dockedIndices = bubbles.indices.filter { bubbles[it].isEdgeDocked }
        val resolvedDockYs: Map<Int, Int> = if (dockedIndices.size <= 1) {
            emptyMap()
        } else {
            val desired = dockedIndices.map { index ->
                with(density) {
                    bubbles[index].offsetYDp.dp.toPx().roundToInt().coerceIn(0, maxDockY)
                }
            }
            val resolved = EdgeDockGeometry.resolveNonOverlappingDockYs(
                desiredYsPx = desired,
                sizePx = dockedSizePx,
                minY = 0,
                maxY = maxDockY,
                gapPx = dockedGapPx,
            )
            dockedIndices.zip(resolved).toMap()
        }

        bubbles.forEachIndexed { index, state ->
            InteractiveFloatingBubble(
                state = state,
                preferences = preferences,
                maxContainerWidthDp = maxW,
                maxContainerHeightDp = maxH,
                dockedOffsetYOverridePx = resolvedDockYs[index],
                onPositionChanged = { xDp, yDp ->
                    onDragMoved(state.conversationKey, xDp, yDp)
                },
                onPositionCommitted = { xDp, yDp ->
                    onDragCommitted(state.conversationKey, xDp, yDp)
                },
                onEdgeDock = { dockRight ->
                    onEdgeDock(state.conversationKey, dockRight)
                },
                onTapEdgeHandle = {
                    onEdgeUndock(state.conversationKey)
                },
                onSwipeAction = { dir, action ->
                    onSwipeAction(state, dir, action)
                },
                onTapBubble = {
                    onTapBubble(state)
                },
                onTapMessageText = {
                    onTapMessageText(state)
                },
                onAutoHidden = {
                    onAutoHidden(state.conversationKey)
                },
            )
        }
    }
}

@Composable
fun InteractiveFloatingBubble(
    state: ActiveBubbleState,
    preferences: BubblePreferences,
    maxContainerWidthDp: Float = 360f,
    maxContainerHeightDp: Float = 720f,
    onPositionChanged: (offsetXDp: Float, offsetYDp: Float) -> Unit = { _, _ -> },
    onPositionCommitted: (offsetXDp: Float, offsetYDp: Float) -> Unit = { _, _ -> },
    onEdgeDock: (dockRight: Boolean) -> Unit = {},
    onTapEdgeHandle: () -> Unit = {},
    onSwipeAction: (SwipeDirection, BubbleSwipeAction) -> Unit,
    onTapBubble: () -> Unit,
    onTapMessageText: () -> Unit,
    onAutoHidden: () -> Unit,
    /**
     * 貼邊時的 Y 位置（px）。由外層統一計算，確保多個貼邊氣泡彼此不重疊；
     * 傳 null 時退回依自身位置計算。
     */
    dockedOffsetYOverridePx: Int? = null,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val context = LocalContext.current
    val hostView = LocalView.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val bubbleSizeDp = preferences.bubbleSizeDp.coerceIn(44, 88)
    val outerSizeDp = bubbleSizeDp + 4
    val touchSlopPx = with(density) { 8.dp.toPx() }
    val holdSlopPx = with(density) { 14.dp.toPx() }
    val swipeThresholdPx = with(density) { 44.dp.toPx() }

    var dragX by remember(state.conversationKey, state.timestamp) { mutableFloatStateOf(0f) }
    var dragY by remember(state.conversationKey, state.timestamp) { mutableFloatStateOf(0f) }
    var isDragging by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var isRepositioning by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var isHoldingLockedHint by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var isTouching by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var isMessageHiddenByTimer by remember(
        state.conversationKey,
        state.timestamp,
        state.showMessageOverride,
        preferences.showMessageContent,
    ) { mutableStateOf(false) }
    var isFaded by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var isHoldingMessage by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var timerResetTick by remember { mutableIntStateOf(0) }
    var measuredWidthPx by remember { mutableIntStateOf(0) }
    var measuredHeightPx by remember { mutableIntStateOf(0) }
    var measuredMessageCardWidthPx by remember { mutableIntStateOf(0) }
    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    val baseShowMsg = state.showMessageOverride ?: preferences.showMessageContent
    val showMsg = baseShowMsg && !isMessageHiddenByTimer && !state.isMessageAutoHidden

    val maxContainerWidthPx = with(density) { maxContainerWidthDp.dp.toPx() }
    val maxContainerHeightPx = with(density) { maxContainerHeightDp.dp.toPx() }
    val outerSizePx = with(density) { outerSizeDp.dp.toPx() }
    val gapPx = with(density) { 10.dp.toPx() }
    val effectiveWidthPx = if (measuredWidthPx > 0) measuredWidthPx.toFloat() else outerSizePx
    val effectiveHeightPx = if (measuredHeightPx > 0) measuredHeightPx.toFloat() else outerSizePx

    // Avatar coordinates stay freely draggable across the entire container width [0 .. containerW - outerSize]
    val maxAvatarXDp = (maxContainerWidthDp - outerSizeDp).coerceAtLeast(0f)
    val maxAvatarYDp = (maxContainerHeightDp - outerSizeDp).coerceAtLeast(0f)
    val maxWindowOffsetXPx = (maxContainerWidthPx - effectiveWidthPx).coerceAtLeast(0f)
    val maxWindowOffsetYPx = (maxContainerHeightPx - effectiveHeightPx).coerceAtLeast(0f)

    val clampedX = state.offsetXDp.coerceIn(0f, maxAvatarXDp)
    val clampedY = state.offsetYDp.coerceIn(0f, maxAvatarYDp)
    val avatarCenterXDp = clampedX + outerSizeDp / 2f
    val showMessageOnLeft = avatarCenterXDp > (maxContainerWidthDp / 2f)

    val flickTargetX = if (isDragging && !isRepositioning) {
        BubbleSwipePhysics.computeTightPullOffsetPx(dragX, density.density)
    } else {
        0f
    }
    val flickTargetY = if (isDragging && !isRepositioning) {
        BubbleSwipePhysics.computeTightPullOffsetPx(dragY, density.density)
    } else {
        0f
    }
    val animatedFlickX by animateFloatAsState(
        targetValue = flickTargetX,
        animationSpec = spring(
            dampingRatio = BubbleSwipePhysics.SPRING_DAMPING_RATIO,
            stiffness = BubbleSwipePhysics.SPRING_STIFFNESS,
        ),
        label = "bubbleFlickX",
    )
    val animatedFlickY by animateFloatAsState(
        targetValue = flickTargetY,
        animationSpec = spring(
            dampingRatio = BubbleSwipePhysics.SPRING_DAMPING_RATIO,
            stiffness = BubbleSwipePhysics.SPRING_STIFFNESS,
        ),
        label = "bubbleFlickY",
    )

    // Timed fade
    LaunchedEffect(
        state.conversationKey,
        state.timestamp,
        state.isEdgeDocked,
        preferences.fadeAfterSeconds,
        timerResetTick,
        isHoldingMessage,
    ) {
        isFaded = false
        if (!isHoldingMessage && !state.isEdgeDocked && preferences.fadeAfterSeconds > 0) {
            delay(preferences.fadeAfterSeconds * 1000L)
            isFaded = true
        }
    }

    // Independent timed auto-hide for ONLY the message content (keeps bubble avatar visible)
    LaunchedEffect(
        state.conversationKey,
        state.timestamp,
        state.isEdgeDocked,
        baseShowMsg,
        preferences.messageAutoHideSeconds,
        timerResetTick,
        isHoldingMessage,
    ) {
        isMessageHiddenByTimer = false
        if (!isHoldingMessage && !state.isEdgeDocked && baseShowMsg && preferences.messageAutoHideSeconds > 0) {
            delay(preferences.messageAutoHideSeconds * 1000L)
            isMessageHiddenByTimer = true
        }
    }

    // Timed edge dock (only when edgeDockEnabled is true)
    LaunchedEffect(
        state.conversationKey,
        state.timestamp,
        state.isEdgeDocked,
        preferences.edgeDockEnabled,
        preferences.edgeDockIdleSeconds,
        timerResetTick,
        isHoldingMessage,
    ) {
        if (!isHoldingMessage && preferences.edgeDockEnabled && !state.isEdgeDocked && preferences.edgeDockIdleSeconds > 0) {
            delay(preferences.edgeDockIdleSeconds * 1000L)
            val dockRight = (clampedX + outerSizeDp / 2f) > (maxContainerWidthDp / 2f)
            onEdgeDock(dockRight)
        }
    }

    // Timed auto hide for the ENTIRE bubble
    LaunchedEffect(
        state.conversationKey,
        state.timestamp,
        preferences.autoHideSeconds,
        timerResetTick,
        isHoldingMessage,
    ) {
        if (!isHoldingMessage && preferences.autoHideSeconds > 0) {
            delay(preferences.autoHideSeconds * 1000L)
            onAutoHidden()
        }
    }

    val targetAlpha = when {
        state.isEdgeDocked -> (preferences.dockedOpacityPercent / 100f).coerceIn(0.15f, 1f)
        isDragging || isTouching || isRepositioning || isHoldingMessage -> (preferences.bubbleOpacityPercent / 100f).coerceIn(0.2f, 1f)
        isFaded -> (preferences.fadedOpacityPercent / 100f).coerceIn(0.1f, 0.9f)
        else -> (preferences.bubbleOpacityPercent / 100f).coerceIn(0.2f, 1f)
    }

    val animatedScale by animateFloatAsState(
        targetValue = if (isRepositioning) 1.06f else 1f,
        animationSpec = spring(),
        label = "bubbleDragScale",
    )

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 350),
        label = "bubbleAlpha",
    )

    val isGroupBubble = state.isGroupChat || !state.subSender.isNullOrBlank()
    // 外框與來源圓點共用同一個顏色：個人綠 / 群組淡紫 / LINE WORKS 水藍
    val accent = BubbleAccentColor.color(
        isGroup = isGroupBubble,
        source = state.source,
    )

    if (state.isEdgeDocked) {
        val dockedSizeDp = preferences.dockedSizeDp.coerceIn(32, 80)
        // 貼邊時的 X/Y 位置在此獨立計算（此分支不會走下方的 Column 佈局）：
        // 讓圓形圓心精確落在螢幕邊界上，圓形的一半沒入螢幕外、一半留在螢幕內。
        val circleDiameterPx = with(density) { dockedSizeDp.dp.toPx() }.toInt()
        val dockedOffsetX = EdgeDockGeometry.dockedContainerOffsetX(
            containerWidthPx = circleDiameterPx,
            screenWidthPx = maxContainerWidthPx.toInt(),
            dockRight = state.dockedRightEdge,
        )
        val dockedOffsetY = dockedOffsetYOverridePx ?: with(density) {
            clampedY.dp.toPx().roundToInt()
                .coerceIn(0, (maxContainerHeightPx - circleDiameterPx).toInt().coerceAtLeast(0))
        }

        Box(
            modifier = modifier
                .offset {
                    IntOffset(dockedOffsetX, dockedOffsetY)
                }
                // 容器寬度足夠容納整個圓形，避免未貼邊那一側被裁切
                .width(dockedSizeDp.dp)
                .height(dockedSizeDp.dp)
                .alpha(animatedAlpha)
                .clickable(onClick = onTapEdgeHandle)
                .testTag("edge_dock_handle"),
        ) {
            Box(
                modifier = Modifier
                    .requiredSize(dockedSizeDp.dp)
                    // 圓形置中於容器，容器中心即圓形中心（落在螢幕邊緣上）
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(accent, accent.copy(alpha = 0.80f)),
                        ),
                    )
                    .border(2.2.dp, accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (state.avatarBitmap != null && !state.avatarBitmap.isRecycled) {
                    Image(
                        bitmap = state.avatarBitmap.asImageBitmap(),
                        contentDescription = "展開隱藏的小氣泡",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .requiredSize((dockedSizeDp - 4).dp)
                            .clip(CircleShape),
                    )
                } else {
                    val shiftDp = (dockedSizeDp * 0.16f).dp
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = if (state.dockedRightEdge) 0.dp else shiftDp,
                                end = if (state.dockedRightEdge) shiftDp else 0.dp,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.28f),
                            modifier = Modifier.size((dockedSizeDp * 0.58f).dp),
                        )
                        Text(
                            text = state.senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                            fontSize = (dockedSizeDp * 0.36f).coerceIn(12f, 26f).sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }

            if (state.unreadCount > 0) {
                // 貼邊時未讀數字：
                // 1) 放在大頭貼「圓形邊緣線上」，一半在圓外、一半在圓內，不遮擋頭像；
                // 2) 位置依貼邊方向調整：靠右貼邊 → 左上；靠左貼邊 → 右上。
                val badgeSizeDp = (dockedSizeDp * 0.40f).coerceIn(16f, 30f).dp
                val badgeText = if (state.unreadCount > 99) "99" else state.unreadCount.toString()
                // 圓心位於容器中央，邊緣線半徑 = 容器半徑；徽章中心落在邊緣線上
                val badgeOffset = (dockedSizeDp * 0.5f).dp - (badgeSizeDp / 2f)
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(
                            x = if (state.dockedRightEdge) -badgeOffset else badgeOffset,
                            y = -badgeOffset,
                        )
                        .size(badgeSizeDp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                        .border(1.6.dp, MaterialTheme.colorScheme.surface, CircleShape)
                        .testTag("edge_dock_unread_badge"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeText,
                        color = Color.White,
                        fontSize = (dockedSizeDp * 0.21f).coerceIn(9f, 14f).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
        return
    }

    val baseOffsetXPx = with(density) { clampedX.dp.toPx() }
    val baseOffsetYPx = with(density) { clampedY.dp.toPx() }
    val leadingCardWidthPx = if (showMessageOnLeft && showMsg && measuredMessageCardWidthPx > 0) {
        measuredMessageCardWidthPx + gapPx
    } else {
        0f
    }

    val latestState by rememberUpdatedState(state)
    val latestPrefs by rememberUpdatedState(preferences)
    val latestMaxAvatarXDp by rememberUpdatedState(maxAvatarXDp)
    val latestMaxAvatarYDp by rememberUpdatedState(maxAvatarYDp)
    val latestOnPositionChanged by rememberUpdatedState(onPositionChanged)
    val latestOnPositionCommitted by rememberUpdatedState(onPositionCommitted)
    val latestOnSwipeAction by rememberUpdatedState(onSwipeAction)
    val latestOnTapBubble by rememberUpdatedState(onTapBubble)

    Column(
        modifier = modifier
            .onGloballyPositioned { coords ->
                rootCoords = coords
            }
            .onSizeChanged { size ->
                measuredWidthPx = size.width
                measuredHeightPx = size.height
            }
            .offset {
                val clampedBaseX = (if (showMessageOnLeft) {
                    baseOffsetXPx - leadingCardWidthPx
                } else {
                    baseOffsetXPx
                }).coerceIn(0f, maxWindowOffsetXPx)
                val clampedBaseY = baseOffsetYPx.coerceIn(0f, maxWindowOffsetYPx)
                IntOffset(
                    (clampedBaseX + animatedFlickX).roundToInt(),
                    (clampedBaseY + animatedFlickY).roundToInt(),
                )
            }
            .scale(animatedScale)
            .alpha(animatedAlpha)
            .pointerInput(state.conversationKey, state.timestamp) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downWindowPos = rootCoords?.localToWindow(down.position) ?: down.position
                    val startXDp = latestState.offsetXDp.coerceIn(0f, latestMaxAvatarXDp)
                    val startYDp = latestState.offsetYDp.coerceIn(0f, latestMaxAvatarYDp)
                    var latestXDp = startXDp
                    var latestYDp = startYDp
                    val downTimeMs = System.currentTimeMillis()
                    var rawAccumX = 0f
                    var rawAccumY = 0f
                    var anchorAccumX = 0f
                    var anchorAccumY = 0f
                    var hasMovedPastHoldSlop = false
                    var unlocked = false

                    isTouching = true
                    isDragging = false
                    isRepositioning = false
                    isHoldingLockedHint = false
                    isFaded = false
                    dragX = 0f
                    dragY = 0f

                    val longPressJob = coroutineScope.launch {
                        delay(BubbleHaptics.LONG_PRESS_UNLOCK_MS)
                        if (!hasMovedPastHoldSlop) {
                            unlocked = true
                            isRepositioning = true
                            isHoldingLockedHint = true
                            anchorAccumX = rawAccumX
                            anchorAccumY = rawAccumY
                            dragX = 0f
                            dragY = 0f
                            BubbleHaptics.vibrateDragUnlocked(context, hostView)
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null) break

                            if (!change.pressed) {
                                longPressJob.cancel()
                                val elapsed = System.currentTimeMillis() - downTimeMs
                                val totalDist = hypot(rawAccumX, rawAccumY)
                                if (unlocked) {
                                    latestOnPositionCommitted(latestXDp, latestYDp)
                                } else if (isDragging && totalDist >= swipeThresholdPx) {
                                    val dir = resolveSwipeDirection(rawAccumX, rawAccumY)
                                    val action = latestPrefs.actionFor(dir)
                                    latestOnSwipeAction(dir, action)
                                } else if (!isDragging && totalDist < touchSlopPx && elapsed < 500L) {
                                    latestOnTapBubble()
                                }
                                break
                            }

                            val delta = change.positionChange()
                            if (delta.x != 0f || delta.y != 0f) {
                                change.consume()
                                val curWindowPos = rootCoords?.localToWindow(change.position) ?: change.position
                                rawAccumX = curWindowPos.x - downWindowPos.x
                                rawAccumY = curWindowPos.y - downWindowPos.y

                                if (unlocked) {
                                    val moveDx = rawAccumX - anchorAccumX
                                    val moveDy = rawAccumY - anchorAccumY
                                    if (hypot(moveDx, moveDy) > touchSlopPx) {
                                        isDragging = true
                                        isHoldingLockedHint = false
                                    }
                                    val dxDp = with(density) { moveDx.toDp().value }
                                    val dyDp = with(density) { moveDy.toDp().value }
                                    latestXDp = (startXDp + dxDp).coerceIn(0f, latestMaxAvatarXDp)
                                    latestYDp = (startYDp + dyDp).coerceIn(0f, latestMaxAvatarYDp)
                                    latestOnPositionChanged(latestXDp, latestYDp)
                                } else {
                                    val dist = hypot(rawAccumX, rawAccumY)
                                    if (dist > holdSlopPx) {
                                        hasMovedPastHoldSlop = true
                                        longPressJob.cancel()
                                    }
                                    if (dist > touchSlopPx) {
                                        isDragging = true
                                    }
                                    dragX = rawAccumX
                                    dragY = rawAccumY
                                }
                            }
                        }
                    } finally {
                        longPressJob.cancel()
                        dragX = 0f
                        dragY = 0f
                        isTouching = false
                        isDragging = false
                        isRepositioning = false
                        isHoldingLockedHint = false
                        timerResetTick++
                    }
                }
            }
            .testTag("interactive_floating_bubble"),
        horizontalAlignment = if (showMessageOnLeft) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedVisibility(
            visible = isHoldingLockedHint,
            enter = fadeIn(tween(100)) + scaleIn(tween(100)),
            exit = fadeOut(tween(100)) + scaleOut(tween(100)),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                contentColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = "已解鎖移動，可拖移位置",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val renderMessageCard: @Composable () -> Unit = {
                AnimatedVisibility(visible = showMsg) {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .onSizeChanged { size ->
                                measuredMessageCardWidthPx = size.width
                            }
                            .shadow(6.dp, RoundedCornerShape(16.dp))
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(16.dp),
                            ),
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 13.dp, vertical = 9.dp)
                                // 整張訊息卡（含傳送者名稱與訊息內容）都可點擊，
                                // 點擊後進入本 App 的聊天記錄，而不是跳回 LINE 聊天室。
                                .clickable(onClick = onTapMessageText)
                                .pointerInput(state.conversationKey, state.timestamp) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        isHoldingMessage = true
                                        try {
                                            waitForUpOrCancellation()
                                        } finally {
                                            isHoldingMessage = false
                                        }
                                    }
                                },
                        ) {
                            Text(
                                text = if (isGroupBubble) {
                                    "${state.senderName} · 群組 · ${state.source.displayName}"
                                } else {
                                    "${state.senderName} · ${state.source.displayName}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isGroupBubble) brand.groupSecondaryText else accent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            // 同時收到多則訊息時，依序顯示最近未讀的每一則（最後一則為最新訊息），
                            // 讓氣泡內容與實際訊息一致，不會只看得到部分內容。
                            val messageLines = state.recentMessages.ifEmpty {
                                listOf(BubbleMessageLine(subSender = state.subSender, message = state.latestMessage))
                            }
                            val senderNameColor = if (isSystemInDarkTheme()) {
                                BubbleSenderNameDark
                            } else {
                                BubbleSenderNameLight
                            }
                            // 訊息內容超過高度上限時可在框內上下滑動，不截斷。
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                messageLines.forEachIndexed { index, line ->
                                    if (index > 0) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                    }
                                    // 群組訊息把「發送者名稱：」前綴以橘色標示，
                                    // 與後方訊息內容的深色文字明顯區隔，一眼分辨誰說的、說了什麼。
                                    Text(
                                        text = buildBubbleMessageText(
                                            subSender = line.subSender,
                                            message = line.message,
                                            senderNameColor = senderNameColor,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = Int.MAX_VALUE,
                                        overflow = TextOverflow.Clip,
                                        modifier = if (index == messageLines.lastIndex) {
                                            Modifier.testTag("bubble_message_text")
                                        } else {
                                            Modifier
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val renderAvatar: @Composable () -> Unit = {
                Box(modifier = Modifier.size(outerSizeDp.dp)) {
                    Box(
                        modifier = Modifier
                            .size(bubbleSizeDp.dp)
                            .align(Alignment.Center)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(accent, accent.copy(alpha = 0.78f)),
                                ),
                            )
                            .border(2.5.dp, accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.avatarBitmap != null && !state.avatarBitmap.isRecycled) {
                            Image(
                                bitmap = state.avatarBitmap.asImageBitmap(),
                                contentDescription = state.senderName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size((bubbleSizeDp - 4).dp).clip(CircleShape),
                            )
                        } else {
                            Icon(
                                imageVector = if (isGroupBubble) Icons.Rounded.Groups else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.28f),
                                modifier = Modifier.size((bubbleSizeDp * 0.68f).dp),
                            )
                            Text(
                                text = state.senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                            )
                        }
                    }

                    // Bottom-right App Source Dot
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }

                    // Top-right Unread Count Badge
                    if (state.unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                                .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = if (state.unreadCount > 99) "99+" else "${state.unreadCount}",
                                style = MonoCounterStyle,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            if (showMessageOnLeft) {
                renderMessageCard()
                renderAvatar()
            } else {
                renderAvatar()
                renderMessageCard()
            }
        }
    }
}

private fun resolveSwipeDirection(dx: Float, dy: Float): SwipeDirection {
    return if (abs(dx) >= abs(dy)) {
        if (dx < 0f) SwipeDirection.LEFT else SwipeDirection.RIGHT
    } else {
        if (dy < 0f) SwipeDirection.UP else SwipeDirection.DOWN
    }
}
