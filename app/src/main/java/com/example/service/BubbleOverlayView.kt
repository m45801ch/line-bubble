package com.example.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.View.OnTouchListener
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.data.AppSource
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.SwipeDirection
import kotlin.math.abs
import kotlin.math.hypot

data class BubbleMessageLine(
    val subSender: String?,
    val message: String,
)

/** 限制最大高度的 ScrollView；內容未超過時維持原高度，超過時可在框內滑動。 */
private class MaxHeightScrollView(
    context: Context,
    private val maxHeightProvider: () -> Int,
) : ScrollView(context) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val maxH = maxHeightProvider().coerceAtLeast(0)
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val size = MeasureSpec.getSize(heightMeasureSpec)
        val capped = when (mode) {
            MeasureSpec.UNSPECIFIED -> MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST)
            else -> MeasureSpec.makeMeasureSpec(minOf(size, maxH), mode)
        }
        super.onMeasure(widthMeasureSpec, capped)
    }
}

data class ActiveBubbleState(
    val conversationKey: String,
    val source: AppSource,
    val senderName: String,
    val packageName: String,
    val latestMessage: String,
    val subSender: String?,
    val unreadCount: Int,
    val avatarBitmap: Bitmap?,
    val timestamp: Long,
    val showMessageOverride: Boolean? = null,
    val isMessageAutoHidden: Boolean = false,
    val isEdgeDocked: Boolean = false,
    val dockedRightEdge: Boolean = false,
    val showMessageOnLeft: Boolean = false,
    val offsetXDp: Float = 24f,
    val offsetYDp: Float = 84f,
    val isGroupChat: Boolean = false,
    // 同批進來的訊息（依時間順序，最後一筆為最新訊息），用於一次顯示多則內容
    val recentMessages: List<BubbleMessageLine> = emptyList(),
)

@SuppressLint("ViewConstructor")
class BubbleOverlayView(
    context: Context,
    private val onDragMoved: (dxPx: Float, dyPx: Float, isFinal: Boolean) -> Unit,
    private val onSwipePreviewOffset: (dxPx: Float, dyPx: Float, springBack: Boolean) -> Unit,
    private val onSwipeAction: (SwipeDirection, BubbleSwipeAction) -> Unit,
    private val onTapBubble: () -> Unit,
    private val onTapMessageText: () -> Unit,
    private val onTapEdgeHandle: () -> Unit,
    private val onInteractionStart: () -> Unit,
    private val onInteractionCancel: () -> Unit,
    /** 手指按住訊息文字時呼叫（暫停隱藏與變透明）。 */
    private val onMessageHoldStart: () -> Unit = {},
    /** 手指離開訊息文字時呼叫（恢復計時）。 */
    private val onMessageHoldEnd: () -> Unit = {},
) : FrameLayout(context) {

    private var currentPrefs = BubblePreferences()
    private var currentState: ActiveBubbleState? = null
    private var currentMessageOnLeft = false

    private val density = context.resources.displayMetrics.density
    private val normalPadPx = (16 * density).toInt()
    private val cardGapPx = (10 * density).toInt()
    private val swipeThresholdPx = 44f * density
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val holdCancelSlopPx = maxOf(touchSlopPx * 1.4f, 14f * density)

    private val rootColumn: LinearLayout
    private val bubbleRow: LinearLayout
    private val avatarView: CircularAvatarView
    private val messageCard: LinearLayout
    private val senderTextView: TextView
    private val historyContainer: LinearLayout
    private val messageTextView: TextView
    private val messageBody: LinearLayout
    private val messageScroll: MaxHeightScrollView

    // 手指按住訊息框時通知外層暫停計時；短按照常觸發點擊，長按放開則不觸發點擊。
    private var messageDownTimeMs = 0L
    private val holdTouchListener = OnTouchListener { v, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                messageDownTimeMs = System.currentTimeMillis()
                onMessageHoldStart()
                false
            }
            MotionEvent.ACTION_UP -> {
                onMessageHoldEnd()
                val longPress = System.currentTimeMillis() - messageDownTimeMs >= ViewConfiguration.getLongPressTimeout()
                if (longPress) {
                    v.isPressed = false
                }
                longPress
            }
            MotionEvent.ACTION_CANCEL -> {
                onMessageHoldEnd()
                false
            }
            else -> false
        }
    }
    private val actionHintView: TextView
    private val edgeAvatarView: DockedEdgeAvatarView

    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dragAnchorRawX = 0f
    private var dragAnchorRawY = 0f
    private var downTimeMs = 0L
    private var isDragging = false
    private var isDragUnlocked = false
    private var hasMovedPastHoldSlop = false
    private var swipeSpringAnimator: ValueAnimator? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val longPressUnlockRunnable = Runnable {
        if (!hasMovedPastHoldSlop && !isDragUnlocked) {
            isDragUnlocked = true
            dragAnchorRawX = lastRawX
            dragAnchorRawY = lastRawY
            swipeSpringAnimator?.cancel()
            swipeSpringAnimator = null
            bubbleRow.translationX = 0f
            bubbleRow.translationY = 0f
            BubbleHaptics.vibrateDragUnlocked(context, this)
            bubbleRow.animate().cancel()
            bubbleRow.animate().scaleX(1.06f).scaleY(1.06f).setDuration(100L).start()
            actionHintView.text = "已解鎖移動，可拖移位置"
            actionHintView.visibility = View.VISIBLE
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        setPadding(normalPadPx, normalPadPx, normalPadPx, normalPadPx)

        rootColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            clipChildren = false
            clipToPadding = false
        }

        actionHintView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding((12 * density).toInt(), (5 * density).toInt(), (12 * density).toInt(), (5 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 999f * density
                setColor(0xDD0F172A.toInt())
            }
            visibility = View.GONE
        }

        rootColumn.addView(
            actionHintView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = (6 * density).toInt()
            },
        )

        bubbleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        avatarView = CircularAvatarView(context)
        val initialSize = (60 * density).toInt()
        bubbleRow.addView(avatarView, LinearLayout.LayoutParams(initialSize, initialSize))

        val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        messageCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((13 * density).toInt(), (9 * density).toInt(), (13 * density).toInt(), (9 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 16f * density
                setColor(if (isDark) 0xF2131C28.toInt() else 0xF7FFFFFF.toInt())
                setStroke((1 * density).toInt(), if (isDark) 0xFF334155.toInt() else 0xFFE2E8F0.toInt())
            }
            elevation = 8f * density
            // 整張訊息卡都可點擊 → 進入本 App 的聊天記錄。
            // 沒有這裡的攔截時，點擊卡片空白處會冒泡到外層觸發 onTapBubble（開啟 LINE 聊天室）。
            isClickable = true
            setOnClickListener { onTapMessageText() }
            setOnTouchListener(holdTouchListener)
        }

        senderTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isDark) 0xFFF1F5F9.toInt() else 0xFF0F172A.toInt())
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (280 * density).toInt()
            // 點擊傳送者名稱同樣屬於「點擊訊息框」→ 進入本 App 的訊息記錄。
            // 若不攔截，事件會冒泡到外層觸發 onTapBubble（開啟 LINE 聊天室）。
            isClickable = true
            setOnClickListener { onTapMessageText() }
            setOnTouchListener(holdTouchListener)
        }

        messageTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(if (isDark) 0xFFE2E8F0.toInt() else 0xFF1E293B.toInt())
            // 不限制行數，超長訊息也能完整顯示；
            // 內容超過訊息框高度時可在框內上下滑動。
            maxLines = Int.MAX_VALUE
            ellipsize = null
            maxWidth = (280 * density).toInt()
            // 點擊訊息框文字 → 進入該 App 的訊息記錄（與點擊頭像/氣泡本體不同）
            isClickable = true
            setOnClickListener { onTapMessageText() }
            setOnTouchListener(holdTouchListener)
        }

        // 必須明確指定 WRAP_CONTENT：垂直 LinearLayout 的預設 LayoutParams 是
        // MATCH_PARENT，會讓發送者名稱在量測時被壓成訊息內容的寬度，
        // 訊息只有一個字元時名稱與內容都會被擠成一直線而顯示不全。
        messageCard.addView(
            senderTextView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        historyContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        messageBody = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        messageBody.addView(
            historyContainer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        messageBody.addView(
            messageTextView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = (2 * density).toInt()
            },
        )
        messageScroll = MaxHeightScrollView(context) {
            // 最多佔螢幕高度的 55%，超過時可在框內上下滑動查看完整內容。
            (resources.displayMetrics.heightPixels * 0.55f).toInt()
        }.apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            addView(
                messageBody,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        messageCard.addView(
            messageScroll,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        bubbleRow.addView(
            messageCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = cardGapPx
            },
        )

        edgeAvatarView = DockedEdgeAvatarView(context).apply {
            visibility = View.GONE
            setOnClickListener {
                onTapEdgeHandle()
            }
        }

        rootColumn.addView(bubbleRow)
        addView(rootColumn)
        addView(edgeAvatarView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
    }

    fun avatarBoxSizePx(): Int {
        val fromLp = avatarView.layoutParams?.width ?: 0
        return if (fromLp > 0) fromLp else (currentPrefs.bubbleSizeDp.coerceIn(44, 88) * density).toInt()
    }

    internal fun currentSwipeTranslationPx(): Pair<Float, Float> = bubbleRow.translationX to bubbleRow.translationY

    internal fun isSwipeHintVisible(): Boolean = actionHintView.visibility == View.VISIBLE

    fun computeAvatarLeftOffsetInViewPx(maxScreenW: Int, maxScreenH: Int): Int {
        if (currentState?.isEdgeDocked == true) return 0
        measure(
            MeasureSpec.makeMeasureSpec(maxScreenW, MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(maxScreenH, MeasureSpec.AT_MOST),
        )
        return if (currentMessageOnLeft) {
            (measuredWidth - paddingRight - avatarBoxSizePx()).coerceAtLeast(0)
        } else {
            paddingLeft
        }
    }

    private fun applyMessageSide(onLeft: Boolean) {
        if (currentMessageOnLeft == onLeft) return
        currentMessageOnLeft = onLeft
        rootColumn.gravity = if (onLeft) Gravity.END else Gravity.START

        bubbleRow.removeAllViews()
        val avatarLp = avatarView.layoutParams as? LinearLayout.LayoutParams
            ?: LinearLayout.LayoutParams(avatarBoxSizePx(), avatarBoxSizePx())
        val cardLp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        )
        if (onLeft) {
            cardLp.marginStart = 0
            cardLp.marginEnd = cardGapPx
            bubbleRow.addView(messageCard, cardLp)
            bubbleRow.addView(avatarView, avatarLp)
        } else {
            cardLp.marginStart = cardGapPx
            cardLp.marginEnd = 0
            bubbleRow.addView(avatarView, avatarLp)
            bubbleRow.addView(messageCard, cardLp)
        }
    }

    fun bind(state: ActiveBubbleState, prefs: BubblePreferences) {
        currentState = state
        currentPrefs = prefs

        val sizePx = (prefs.bubbleSizeDp.coerceIn(44, 88) * density).toInt()
        val lp = avatarView.layoutParams
        if (lp.width != sizePx || lp.height != sizePx) {
            lp.width = sizePx
            lp.height = sizePx
            avatarView.layoutParams = lp
        }

        val isGroupBubble = state.isGroupChat || !state.subSender.isNullOrBlank()
        avatarView.update(
            source = state.source,
            senderName = state.senderName,
            unreadCount = state.unreadCount,
            bitmap = state.avatarBitmap,
            isGroupChat = isGroupBubble,
        )

        if (state.isEdgeDocked) {
            setPadding(0, 0, 0, 0)
            rootColumn.visibility = View.GONE
            edgeAvatarView.visibility = View.VISIBLE
            edgeAvatarView.update(
                source = state.source,
                senderName = state.senderName,
                unreadCount = state.unreadCount,
                bitmap = state.avatarBitmap,
                dockRight = state.dockedRightEdge,
                dockedSizeDp = prefs.dockedSizeDp.coerceIn(32, 80),
                isGroupChat = isGroupBubble,
            )
            val edgeLp = edgeAvatarView.layoutParams as LayoutParams
            val targetW = edgeAvatarView.desiredWidthPx()
            val targetH = edgeAvatarView.desiredHeightPx()
            if (edgeLp.width != targetW || edgeLp.height != targetH) {
                edgeLp.width = targetW
                edgeLp.height = targetH
                edgeAvatarView.layoutParams = edgeLp
            }
        } else {
            setPadding(normalPadPx, normalPadPx, normalPadPx, normalPadPx)
            edgeAvatarView.visibility = View.GONE
            rootColumn.visibility = View.VISIBLE
            applyMessageSide(state.showMessageOnLeft)

            val showMsg = (state.showMessageOverride ?: prefs.showMessageContent) && !state.isMessageAutoHidden
            messageCard.visibility = if (showMsg) View.VISIBLE else View.GONE

            val sourceDot = if (state.source == AppSource.LINE) "LINE" else "LINE WORKS"
            val isGroupBubble = state.isGroupChat || !state.subSender.isNullOrBlank()
            senderTextView.text = if (isGroupBubble) {
                "${state.senderName} · 群組 · $sourceDot"
            } else {
                "${state.senderName} · $sourceDot"
            }
            val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            senderTextView.setTextColor(
                when {
                    isGroupBubble -> if (isDark) 0xFFC4B5FD.toInt() else 0xFF5B21B6.toInt()
                    state.source == AppSource.LINE -> if (isDark) 0xFF4ADE80.toInt() else 0xFF047857.toInt()
                    else -> if (isDark) 0xFF60A5FA.toInt() else 0xFF1D4ED8.toInt()
                },
            )
            // 同時收到多則訊息時，把較早的訊息依序列在最新訊息上方，
            // 讓使用者一次看到完整的對話內容，而不是只看得到最後一則。
            val historyLines = if (state.recentMessages.size > 1) {
                state.recentMessages.dropLast(1)
            } else {
                emptyList()
            }
            historyContainer.removeAllViews()
            historyContainer.visibility = if (historyLines.isEmpty()) View.GONE else View.VISIBLE
            historyLines.forEach { line ->
                val lineView = TextView(context).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(if (isDark) 0xFFE2E8F0.toInt() else 0xFF1E293B.toInt())
                    maxLines = Int.MAX_VALUE
                    ellipsize = null
                    maxWidth = (280 * density).toInt()
                    isClickable = true
                    setOnClickListener { onTapMessageText() }
                    setOnTouchListener(holdTouchListener)
                    text = styledMessageText(line.subSender, line.message, isDark)
                }
                historyContainer.addView(
                    lineView,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    ).apply {
                        topMargin = (2 * density).toInt()
                    },
                )
            }
            messageTextView.text = styledMessageText(state.subSender, state.latestMessage, isDark)
        }

        if (swipeSpringAnimator?.isRunning != true) {
            bubbleRow.translationX = 0f
            bubbleRow.translationY = 0f
        }
        bubbleRow.scaleX = 1f
        bubbleRow.scaleY = 1f
        actionHintView.visibility = View.GONE
    }

    // 群組訊息把「發送者名稱：」前綴以橘色標示，
    // 與後方訊息內容的深色文字明顯區隔，一眼分辨誰說的、說了什麼。
    private fun styledMessageText(subSender: String?, message: String, isDark: Boolean): CharSequence {
        val sub = subSender?.takeIf { it.isNotBlank() } ?: return message
        val prefix = "$sub："
        return android.text.SpannableString(prefix + message).apply {
            setSpan(
                android.text.style.ForegroundColorSpan(
                    if (isDark) 0xFFFB923C.toInt() else 0xFFC2410C.toInt(),
                ),
                0,
                prefix.length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            setSpan(
                android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                0,
                prefix.length,
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacks(longPressUnlockRunnable)
        swipeSpringAnimator?.cancel()
        swipeSpringAnimator = null
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (currentState?.isEdgeDocked == true) {
            return super.onTouchEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeSpringAnimator?.cancel()
                swipeSpringAnimator = null
                bubbleRow.translationX = 0f
                bubbleRow.translationY = 0f
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                dragAnchorRawX = event.rawX
                dragAnchorRawY = event.rawY
                downTimeMs = System.currentTimeMillis()
                isDragging = false
                isDragUnlocked = false
                hasMovedPastHoldSlop = false
                mainHandler.removeCallbacks(longPressUnlockRunnable)
                mainHandler.postDelayed(longPressUnlockRunnable, BubbleHaptics.LONG_PRESS_UNLOCK_MS)
                onInteractionStart()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                lastRawX = event.rawX
                lastRawY = event.rawY
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                val dist = hypot(dx, dy)

                if (isDragUnlocked) {
                    val dragDx = event.rawX - dragAnchorRawX
                    val dragDy = event.rawY - dragAnchorRawY
                    if (hypot(dragDx, dragDy) > touchSlopPx) {
                        isDragging = true
                        actionHintView.visibility = View.GONE
                    }
                    onDragMoved(dragDx, dragDy, false)
                    return true
                }

                if (dist > holdCancelSlopPx) {
                    hasMovedPastHoldSlop = true
                    mainHandler.removeCallbacks(longPressUnlockRunnable)
                }
                if (dist > touchSlopPx) {
                    isDragging = true
                }
                if (isDragging) {
                    swipeSpringAnimator?.cancel()
                    swipeSpringAnimator = null
                    val previewDx = BubbleSwipePhysics.computeTightPullOffsetPx(dx, density)
                    val previewDy = BubbleSwipePhysics.computeTightPullOffsetPx(dy, density)
                    bubbleRow.translationX = previewDx
                    bubbleRow.translationY = previewDy
                    actionHintView.visibility = View.GONE
                    onSwipePreviewOffset(previewDx, previewDy, false)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                mainHandler.removeCallbacks(longPressUnlockRunnable)
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                val dist = hypot(dx, dy)
                val elapsed = System.currentTimeMillis() - downTimeMs

                actionHintView.visibility = View.GONE
                bubbleRow.animate().cancel()
                bubbleRow.scaleX = 1f
                bubbleRow.scaleY = 1f

                if (isDragUnlocked) {
                    bubbleRow.translationX = 0f
                    bubbleRow.translationY = 0f
                    val dragDx = event.rawX - dragAnchorRawX
                    val dragDy = event.rawY - dragAnchorRawY
                    onDragMoved(dragDx, dragDy, true)
                    onInteractionCancel()
                } else if (isDragging && dist >= swipeThresholdPx) {
                    val direction = resolveDirection(dx, dy)
                    val action = currentPrefs.actionFor(direction)
                    springBackSwipePreview()
                    onSwipeAction(direction, action)
                } else if (!isDragging && dist < touchSlopPx && elapsed < 500L) {
                    springBackSwipePreview()
                    onTapBubble()
                } else {
                    springBackSwipePreview()
                    onInteractionCancel()
                }
                isDragUnlocked = false
                isDragging = false
                hasMovedPastHoldSlop = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                mainHandler.removeCallbacks(longPressUnlockRunnable)
                actionHintView.visibility = View.GONE
                bubbleRow.animate().cancel()
                bubbleRow.scaleX = 1f
                bubbleRow.scaleY = 1f
                isDragUnlocked = false
                isDragging = false
                hasMovedPastHoldSlop = false
                springBackSwipePreview()
                onInteractionCancel()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun springBackSwipePreview() {
        val startX = bubbleRow.translationX
        val startY = bubbleRow.translationY
        swipeSpringAnimator?.cancel()
        if (abs(startX) < 0.5f && abs(startY) < 0.5f) {
            bubbleRow.translationX = 0f
            bubbleRow.translationY = 0f
            swipeSpringAnimator = null
            onSwipePreviewOffset(0f, 0f, true)
            return
        }
        swipeSpringAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = BubbleSwipePhysics.SPRING_DURATION_MS
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val decay = BubbleSwipePhysics.underdampedSpringDecay(anim.animatedFraction)
                bubbleRow.translationX = startX * decay
                bubbleRow.translationY = startY * decay
            }
            start()
        }
        onSwipePreviewOffset(0f, 0f, true)
    }

    private fun resolveDirection(dx: Float, dy: Float): SwipeDirection {
        return if (abs(dx) >= abs(dy)) {
            if (dx < 0f) SwipeDirection.LEFT else SwipeDirection.RIGHT
        } else {
            if (dy < 0f) SwipeDirection.UP else SwipeDirection.DOWN
        }
    }

    private class CircularAvatarView(context: Context) : View(context) {
        private var source: AppSource = AppSource.LINE
        private var initial: String = "L"
        private var unreadCount: Int = 1
        private var avatarBitmap: Bitmap? = null
        private var isGroupChat: Boolean = false
        private val isDark: Boolean = (
            context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK
            ) == android.content.res.Configuration.UI_MODE_NIGHT_YES

        private val density = context.resources.displayMetrics.density
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f * density
        }
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val silhouettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }
        private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFEF4444.toInt()
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = 10f * density
        }
        private val initialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = 20f * density
        }
        private val dotBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }
        private val shaderMatrix = Matrix()

        fun update(
            source: AppSource,
            senderName: String,
            unreadCount: Int,
            bitmap: Bitmap?,
            isGroupChat: Boolean = false,
        ) {
            this.source = source
            this.initial = senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            this.unreadCount = unreadCount
            this.avatarBitmap = bitmap
            this.isGroupChat = isGroupChat
            if (bitmap != null && !bitmap.isRecycled) {
                bitmapPaint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            } else {
                bitmapPaint.shader = null
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val pad = 4f * density
            val cx = width / 2f
            val cy = height / 2f
            val radius = (minOf(width, height) / 2f) - pad
            if (radius <= 0f) return

            initialPaint.textSize = (radius * 0.72f).coerceAtLeast(12f * density)

            // 外框與來源圓點共用同一顏色：個人綠 / 群組淡紫 / LINE WORKS 水藍
            val accent = com.example.ui.components.BubbleAccentColor.argb(
                isGroup = isGroupChat,
                source = source,
                isDark = isDark,
            )

            bgPaint.color = accent
            canvas.drawCircle(cx, cy, radius, bgPaint)

            val bmp = avatarBitmap
            val shader = bitmapPaint.shader
            if (bmp != null && !bmp.isRecycled && shader != null) {
                val scale = maxOf((radius * 2f) / bmp.width, (radius * 2f) / bmp.height)
                shaderMatrix.reset()
                shaderMatrix.setScale(scale, scale)
                shaderMatrix.postTranslate(
                    cx - (bmp.width * scale) / 2f,
                    cy - (bmp.height * scale) / 2f,
                )
                shader.setLocalMatrix(shaderMatrix)
                canvas.drawCircle(cx, cy, radius - 1.5f * density, bitmapPaint)
            } else {
                silhouettePaint.alpha = 52
                canvas.drawCircle(cx, cy - radius * 0.18f, radius * 0.28f, silhouettePaint)
                val arcRect = RectF(
                    cx - radius * 0.56f,
                    cy + radius * 0.14f,
                    cx + radius * 0.56f,
                    cy + radius * 1.05f,
                )
                canvas.drawArc(arcRect, 180f, 180f, true, silhouettePaint)

                val baseline = cy - (initialPaint.descent() + initialPaint.ascent()) / 2f
                canvas.drawText(initial, cx, baseline, initialPaint)
            }

            ringPaint.color = accent
            canvas.drawCircle(cx, cy, radius, ringPaint)

            val dotR = (radius * 0.23f).coerceIn(5f * density, 8f * density)
            val dotCx = cx + radius * 0.68f
            val dotCy = cy + radius * 0.68f
            canvas.drawCircle(dotCx, dotCy, dotR + 1.5f * density, dotBorderPaint)
            bgPaint.color = accent
            canvas.drawCircle(dotCx, dotCy, dotR, bgPaint)

            if (unreadCount > 0) {
                val badgeR = (radius * 0.30f).coerceIn(7f * density, 10f * density)
                val badgeCx = cx + radius * 0.68f
                val badgeCy = cy - radius * 0.68f
                canvas.drawCircle(badgeCx, badgeCy, badgeR + 1.5f * density, dotBorderPaint)
                canvas.drawCircle(badgeCx, badgeCy, badgeR, badgePaint)
                val label = if (unreadCount > 99) "99" else unreadCount.toString()
                val textY = badgeCy - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
                canvas.drawText(label, badgeCx, textY, badgeTextPaint)
            }
        }
    }

    /**
     * Renders the sender's original circular avatar partially tucked against the left or right
     * edge of the screen so it appears cleanly clipped at the screen border when edge-docked.
     */
    private class DockedEdgeAvatarView(context: Context) : View(context) {
        private var source: AppSource = AppSource.LINE
        private var initial: String = "L"
        private var unreadCount: Int = 1
        private var avatarBitmap: Bitmap? = null
        private var dockRight: Boolean = false
        private var dockedSizeDp: Int = 46
        private var isGroupChat: Boolean = false
        private val isDark: Boolean = (
            context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK
            ) == android.content.res.Configuration.UI_MODE_NIGHT_YES

        private val density = context.resources.displayMetrics.density
        private val edgePadPx = 3f * density
        private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.2f * density
        }
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val silhouettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }
        private val initialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFEF4444.toInt()
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        private val dotBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }
        private val shaderMatrix = Matrix()

        fun update(
            source: AppSource,
            senderName: String,
            unreadCount: Int,
            bitmap: Bitmap?,
            dockRight: Boolean,
            dockedSizeDp: Int,
            isGroupChat: Boolean = false,
        ) {
            this.source = source
            this.initial = senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            this.unreadCount = unreadCount
            this.avatarBitmap = bitmap
            this.dockRight = dockRight
            this.dockedSizeDp = dockedSizeDp.coerceIn(32, 80)
            this.isGroupChat = isGroupChat
            if (bitmap != null && !bitmap.isRecycled) {
                bitmapPaint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            } else {
                bitmapPaint.shader = null
            }
            requestLayout()
            invalidate()
        }

        fun desiredWidthPx(): Int {
            val diameterPx = dockedSizeDp * density
            val radiusPx = diameterPx / 2f - ringPaint.strokeWidth / 2f
            // 未讀徽章位於圓形的 45° 方向（邊緣線上），其外緣會超出圓形；
            // 視窗必須額外留出空間，否則徽章會被視窗邊界裁切而顯示不完整。
            val badgeRoom = if (unreadCount > 0) {
                val badgeR = (radiusPx * 0.32f).coerceIn(8f * density, 14f * density)
                radiusPx * 0.7071f + badgeR + 1.6f * density + 2f * density
            } else {
                0f
            }
            val circleHalf = diameterPx / 2f + ringPaint.strokeWidth / 2f
            val half = maxOf(circleHalf, badgeRoom)
            return (half * 2f).toInt().coerceAtLeast((32 * density).toInt())
        }

        fun desiredHeightPx(): Int {
            val diameterPx = dockedSizeDp * density
            val radiusPx = diameterPx / 2f - ringPaint.strokeWidth / 2f
            // 同理，垂直方向也需為徽章預留空間
            val badgeRoom = if (unreadCount > 0) {
                val badgeR = (radiusPx * 0.32f).coerceIn(8f * density, 14f * density)
                radiusPx * 0.7071f + badgeR + 1.6f * density + 2f * density
            } else {
                0f
            }
            val circleHalf = diameterPx / 2f + ringPaint.strokeWidth / 2f
            val half = maxOf(circleHalf, badgeRoom)
            return (half * 2f).toInt().coerceAtLeast((36 * density).toInt())
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(desiredWidthPx(), desiredHeightPx())
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val diameterPx = dockedSizeDp * density
            val strokeHalf = ringPaint.strokeWidth / 2f
            val radius = (diameterPx / 2f) - strokeHalf
            if (radius <= 0f) return

            val cy = height / 2f
            // 圓形中心置於視窗中央：視窗本身已往螢幕外偏移半個圓形，
            // 因此圓心恰好落在螢幕邊緣上，圓形的一半沒入螢幕外，
            // 而未貼邊那一側的圓弧因視窗完整容納圓形而不會被裁切。
            val cx = width / 2f
            // 外框與來源圓點共用同一顏色：個人綠 / 群組淡紫 / LINE WORKS 水藍
            val accent = com.example.ui.components.BubbleAccentColor.argb(
                isGroup = isGroupChat,
                source = source,
                isDark = isDark,
            )

            bgPaint.color = accent
            canvas.drawCircle(cx, cy, radius, bgPaint)

            val bmp = avatarBitmap
            val shader = bitmapPaint.shader
            if (bmp != null && !bmp.isRecycled && shader != null) {
                val scale = maxOf((radius * 2f) / bmp.width, (radius * 2f) / bmp.height)
                shaderMatrix.reset()
                shaderMatrix.setScale(scale, scale)
                shaderMatrix.postTranslate(
                    cx - (bmp.width * scale) / 2f,
                    cy - (bmp.height * scale) / 2f,
                )
                shader.setLocalMatrix(shaderMatrix)
                canvas.drawCircle(cx, cy, (radius - strokeHalf).coerceAtLeast(1f), bitmapPaint)
            } else {
                silhouettePaint.alpha = 52
                canvas.drawCircle(cx, cy - radius * 0.18f, radius * 0.28f, silhouettePaint)
                val arcRect = RectF(
                    cx - radius * 0.56f,
                    cy + radius * 0.14f,
                    cx + radius * 0.56f,
                    cy + radius * 1.05f,
                )
                canvas.drawArc(arcRect, 180f, 180f, true, silhouettePaint)

                initialPaint.textSize = (radius * 0.72f).coerceAtLeast(11f * density)
                val textCenterX = if (dockRight) cx - radius * 0.22f else cx + radius * 0.22f
                val baseline = cy - (initialPaint.descent() + initialPaint.ascent()) / 2f
                canvas.drawText(initial, textCenterX, baseline, initialPaint)
            }

            ringPaint.color = accent
            canvas.drawCircle(cx, cy, radius, ringPaint)

            if (unreadCount > 0) {
                // 貼邊時未讀數字：
                // 1) 放在大頭貼「圓形邊緣線上」，一半在圓外、一半在圓內，不遮擋頭像；
                // 2) 位置依貼邊方向調整：靠右貼邊 → 左上；靠左貼邊 → 右上。
                val badgeR = (radius * 0.32f).coerceIn(8f * density, 14f * density)
                // 徽章中心落在圓形邊緣線上（距離圓心 = radius）
                val badgeCx = if (dockRight) {
                    cx - radius * 0.7071f
                } else {
                    cx + radius * 0.7071f
                }
                val badgeCy = cy - radius * 0.7071f
                canvas.drawCircle(badgeCx, badgeCy, badgeR + 1.6f * density, dotBorderPaint)
                canvas.drawCircle(badgeCx, badgeCy, badgeR, badgePaint)
                val label = if (unreadCount > 99) "99" else unreadCount.toString()
                badgeTextPaint.textSize = (badgeR * 1.05f).coerceAtLeast(8f * density)
                val textY = badgeCy - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
                canvas.drawText(label, badgeCx, textY, badgeTextPaint)
            }
        }
    }
}
