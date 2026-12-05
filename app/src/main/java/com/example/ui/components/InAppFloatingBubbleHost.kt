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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.AppSource
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.SwipeDirection
import com.example.service.ActiveBubbleState
import com.example.ui.theme.LocalBrandColors
import com.example.ui.theme.MonoCounterStyle
import kotlinx.coroutines.delay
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
    onAutoHidden: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (bubbles.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val maxW = maxWidth.value
        val maxH = maxHeight.value

        bubbles.forEach { state ->
            InteractiveFloatingBubble(
                state = state,
                preferences = preferences,
                maxContainerWidthDp = maxW,
                maxContainerHeightDp = maxH,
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
    onAutoHidden: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brand = LocalBrandColors.current
    val density = LocalDensity.current
    val bubbleSizeDp = preferences.bubbleSizeDp.coerceIn(44, 88)
    val swipeThresholdPx = with(density) { 44.dp.toPx() }
    val hintThresholdPx = with(density) { 16.dp.toPx() }

    var dragX by remember(state.conversationKey, state.timestamp) { mutableFloatStateOf(0f) }
    var dragY by remember(state.conversationKey, state.timestamp) { mutableFloatStateOf(0f) }
    var dragStartTimeMs by remember(state.conversationKey, state.timestamp) { mutableLongStateOf(0L) }
    var isDragging by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var isRepositioning by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var isMessageHiddenByTimer by remember(
        state.conversationKey,
        state.timestamp,
        state.showMessageOverride,
        preferences.showMessageContent,
    ) { mutableStateOf(false) }
    var isFaded by remember(state.conversationKey, state.timestamp) { mutableStateOf(false) }
    var timerResetTick by remember { mutableIntStateOf(0) }
    var measuredWidthPx by remember { mutableIntStateOf(0) }
    var measuredHeightPx by remember { mutableIntStateOf(0) }

    val baseShowMsg = state.showMessageOverride ?: preferences.showMessageContent
    val showMsg = baseShowMsg && !isMessageHiddenByTimer && !state.isMessageAutoHidden

    val maxContainerWidthPx = with(density) { maxContainerWidthDp.dp.toPx() }
    val maxContainerHeightPx = with(density) { maxContainerHeightDp.dp.toPx() }
    val fallbackSizePx = with(density) { (bubbleSizeDp + 8).dp.toPx() }
    val effectiveWidthPx = if (measuredWidthPx > 0) measuredWidthPx.toFloat() else fallbackSizePx
    val effectiveHeightPx = if (measuredHeightPx > 0) measuredHeightPx.toFloat() else fallbackSizePx
    val maxOffsetXPx = (maxContainerWidthPx - effectiveWidthPx).coerceAtLeast(0f)
    val maxOffsetYPx = (maxContainerHeightPx - effectiveHeightPx).coerceAtLeast(0f)
    val maxXDp = with(density) { maxOffsetXPx.toDp().value }
    val maxYDp = with(density) { maxOffsetYPx.toDp().value }

    val clampedX = state.offsetXDp.coerceIn(0f, maxXDp)
    val clampedY = state.offsetYDp.coerceIn(0f, maxYDp)

    val maxFlickPx = with(density) { 24.dp.toPx() }
    val animatedFlickX by animateFloatAsState(
        targetValue = if (isDragging && !isRepositioning) (dragX * 0.22f).coerceIn(-maxFlickPx, maxFlickPx) else 0f,
        animationSpec = spring(),
        label = "bubbleFlickX",
    )
    val animatedFlickY by animateFloatAsState(
        targetValue = if (isDragging && !isRepositioning) (dragY * 0.22f).coerceIn(-maxFlickPx, maxFlickPx) else 0f,
        animationSpec = spring(),
        label = "bubbleFlickY",
    )

    // Timed fade
    LaunchedEffect(
        state.conversationKey,
        state.timestamp,
        state.isEdgeDocked,
        preferences.fadeAfterSeconds,
        timerResetTick,
    ) {
        isFaded = false
        if (!state.isEdgeDocked && preferences.fadeAfterSeconds > 0) {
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
    ) {
        isMessageHiddenByTimer = false
        if (!state.isEdgeDocked && baseShowMsg && preferences.messageAutoHideSeconds > 0) {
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
    ) {
        if (preferences.edgeDockEnabled && !state.isEdgeDocked && preferences.edgeDockIdleSeconds > 0) {
            delay(preferences.edgeDockIdleSeconds * 1000L)
            val dockRight = (clampedX + bubbleSizeDp / 2f) > (maxContainerWidthDp / 2f)
            onEdgeDock(dockRight)
        }
    }

    // Timed auto hide for the ENTIRE bubble
    LaunchedEffect(
        state.conversationKey,
        state.timestamp,
        preferences.autoHideSeconds,
        timerResetTick,
    ) {
        if (preferences.autoHideSeconds > 0) {
            delay(preferences.autoHideSeconds * 1000L)
            onAutoHidden()
        }
    }

    val targetAlpha = when {
        state.isEdgeDocked -> (preferences.dockedOpacityPercent / 100f).coerceIn(0.15f, 1f)
        isDragging -> (preferences.bubbleOpacityPercent / 100f).coerceIn(0.2f, 1f)
        isFaded -> (preferences.fadedOpacityPercent / 100f).coerceIn(0.1f, 0.9f)
        else -> (preferences.bubbleOpacityPercent / 100f).coerceIn(0.2f, 1f)
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 350),
        label = "bubbleAlpha",
    )

    val activeDirectionHint = remember(dragX, dragY, isDragging, isRepositioning, preferences) {
        if (!isDragging || isRepositioning || hypot(dragX, dragY) < hintThresholdPx) {
            null
        } else {
            val dir = resolveSwipeDirection(dragX, dragY)
            val action = preferences.actionFor(dir)
            if (action == BubbleSwipeAction.NONE) null else (dir to action)
        }
    }

    val accent = if (state.source == AppSource.LINE) brand.lineAccent else brand.worksAccent

    if (state.isEdgeDocked) {
        val dockedHeightDp = preferences.dockedSizeDp.coerceIn(32, 80)
        val dockedWidthDp = (dockedHeightDp * 0.56f).roundToInt().coerceIn(22, 44)
        val cornerRadiusDp = (dockedWidthDp * 0.65f).roundToInt().dp
        val dockX = if (state.dockedRightEdge) (maxContainerWidthDp - dockedWidthDp).coerceAtLeast(0f) else 0f
        val shape = if (state.dockedRightEdge) {
            RoundedCornerShape(topStart = cornerRadiusDp, bottomStart = cornerRadiusDp)
        } else {
            RoundedCornerShape(topEnd = cornerRadiusDp, bottomEnd = cornerRadiusDp)
        }

        Surface(
            modifier = modifier
                .offset {
                    IntOffset(
                        with(density) { dockX.dp.toPx() }.roundToInt(),
                        with(density) { clampedY.dp.toPx() }.roundToInt(),
                    )
                }
                .width(dockedWidthDp.dp)
                .height(dockedHeightDp.dp)
                .alpha(animatedAlpha)
                .shadow(6.dp, shape)
                .clip(shape)
                .clickable(onClick = onTapEdgeHandle)
                .testTag("edge_dock_handle"),
            color = accent,
            contentColor = Color.White,
            shape = shape,
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (state.dockedRightEdge) {
                        Icons.Rounded.ChevronLeft
                    } else {
                        Icons.Rounded.ChevronRight
                    },
                    contentDescription = "展開隱藏的小氣泡",
                    modifier = Modifier.size((dockedWidthDp * 0.68f).dp),
                )
                if (state.unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .size((dockedWidthDp * 0.22f).coerceIn(5f, 9f).dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            }
        }
        return
    }

    val baseOffsetXPx = with(density) { clampedX.dp.toPx() }
    val baseOffsetYPx = with(density) { clampedY.dp.toPx() }

    Column(
        modifier = modifier
            .onSizeChanged { size ->
                measuredWidthPx = size.width
                measuredHeightPx = size.height
            }
            .offset {
                IntOffset(
                    (baseOffsetXPx + animatedFlickX).coerceIn(0f, maxOffsetXPx).roundToInt(),
                    (baseOffsetYPx + animatedFlickY).coerceIn(0f, maxOffsetYPx).roundToInt(),
                )
            }
            .alpha(animatedAlpha)
            .pointerInput(state.conversationKey, state.timestamp, preferences) {
                detectTapGestures(
                    onTap = {
                        timerResetTick++
                        onTapBubble()
                    },
                )
            }
            .pointerInput(state.conversationKey, state.timestamp, preferences, maxContainerWidthDp, maxContainerHeightDp) {
                var startXDp = clampedX
                var startYDp = clampedY
                var latestXDp = clampedX
                var latestYDp = clampedY
                detectDragGestures(
                    onDragStart = {
                        isDragging = true
                        isRepositioning = false
                        isFaded = false
                        dragX = 0f
                        dragY = 0f
                        startXDp = state.offsetXDp
                        startYDp = state.offsetYDp
                        latestXDp = startXDp
                        latestYDp = startYDp
                        dragStartTimeMs = System.currentTimeMillis()
                    },
                    onDragEnd = {
                        val dist = hypot(dragX, dragY)
                        val elapsed = System.currentTimeMillis() - dragStartTimeMs
                        if (isRepositioning) {
                            onPositionCommitted(latestXDp, latestYDp)
                        } else if (elapsed < 260L && dist >= swipeThresholdPx) {
                            val dir = resolveSwipeDirection(dragX, dragY)
                            val action = preferences.actionFor(dir)
                            onSwipeAction(dir, action)
                        }
                        dragX = 0f
                        dragY = 0f
                        isDragging = false
                        isRepositioning = false
                        timerResetTick++
                    },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                        isDragging = false
                        isRepositioning = false
                        timerResetTick++
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                        val elapsed = System.currentTimeMillis() - dragStartTimeMs
                        if (elapsed >= 240L || isRepositioning) {
                            isRepositioning = true
                            val dxDp = with(density) { dragX.toDp().value }
                            val dyDp = with(density) { dragY.toDp().value }
                            latestXDp = (startXDp + dxDp).coerceIn(0f, maxXDp)
                            latestYDp = (startYDp + dyDp).coerceIn(0f, maxYDp)
                            onPositionChanged(latestXDp, latestYDp)
                        }
                    },
                )
            }
            .testTag("interactive_floating_bubble"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AnimatedVisibility(
            visible = activeDirectionHint != null,
            enter = fadeIn(tween(100)) + scaleIn(tween(100)),
            exit = fadeOut(tween(100)) + scaleOut(tween(100)),
        ) {
            activeDirectionHint?.let { (dir, action) ->
                Surface(
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = "${dir.arrow} ${action.label}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Circular Sender Avatar (Dynamic Size)
            val outerSize = (bubbleSizeDp + 4).dp
            Box(modifier = Modifier.size(outerSize)) {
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
                            imageVector = Icons.Rounded.Person,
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

            // Optional Message Preview Pill
            AnimatedVisibility(visible = showMsg) {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 220.dp)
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
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = "${state.senderName} · ${state.source.displayName}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = buildString {
                                state.subSender?.let { append("$it：") }
                                append(state.latestMessage)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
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
