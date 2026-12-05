package com.example.service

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
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.data.AppSource
import com.example.data.BubblePreferences
import com.example.data.BubbleSwipeAction
import com.example.data.SwipeDirection
import kotlin.math.abs
import kotlin.math.hypot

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
    val offsetXDp: Float = 24f,
    val offsetYDp: Float = 84f,
)

@SuppressLint("ViewConstructor")
class BubbleOverlayView(
    context: Context,
    private val onDragMoved: (dxPx: Float, dyPx: Float, isFinal: Boolean) -> Unit,
    private val onSwipePreviewOffset: (dxPx: Float, dyPx: Float, springBack: Boolean) -> Unit,
    private val onSwipeAction: (SwipeDirection, BubbleSwipeAction) -> Unit,
    private val onTapBubble: () -> Unit,
    private val onTapEdgeHandle: () -> Unit,
    private val onInteractionStart: () -> Unit,
    private val onInteractionCancel: () -> Unit,
) : FrameLayout(context) {

    private var currentPrefs = BubblePreferences()
    private var currentState: ActiveBubbleState? = null

    private val density = context.resources.displayMetrics.density
    private val swipeThresholdPx = 44f * density
    private val hintThresholdPx = 18f * density
    private val touchSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private val rootColumn: LinearLayout
    private val bubbleRow: LinearLayout
    private val avatarView: CircularAvatarView
    private val messageCard: LinearLayout
    private val senderTextView: TextView
    private val messageTextView: TextView
    private val actionHintView: TextView
    private val edgeHandleView: TextView

    private var downRawX = 0f
    private var downRawY = 0f
    private var downTimeMs = 0L
    private var isDragging = false
    private var isRepositionDrag = false

    init {
        clipChildren = false
        clipToPadding = false
        val pad = (12 * density).toInt()
        setPadding(pad, pad, pad, pad)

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
        }

        senderTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (isDark) 0xFFF1F5F9.toInt() else 0xFF0F172A.toInt())
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (210 * density).toInt()
        }

        messageTextView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTextColor(if (isDark) 0xFFCBD5E1.toInt() else 0xFF475569.toInt())
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (210 * density).toInt()
        }

        messageCard.addView(senderTextView)
        messageCard.addView(
            messageTextView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = (2 * density).toInt()
            },
        )

        bubbleRow.addView(
            messageCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                marginStart = (10 * density).toInt()
            },
        )

        edgeHandleView = TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            elevation = 6f * density
            visibility = View.GONE
            setOnClickListener {
                onTapEdgeHandle()
            }
        }

        rootColumn.addView(bubbleRow)
        addView(rootColumn)
        addView(
            edgeHandleView,
            LayoutParams((28 * density).toInt(), (56 * density).toInt()),
        )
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

        avatarView.update(
            source = state.source,
            senderName = state.senderName,
            unreadCount = state.unreadCount,
            bitmap = state.avatarBitmap,
        )

        if (state.isEdgeDocked) {
            rootColumn.visibility = View.GONE
            edgeHandleView.visibility = View.VISIBLE
            val dockedHeightDp = prefs.dockedSizeDp.coerceIn(32, 80)
            val dockedWidthDp = (dockedHeightDp * 0.56f).coerceIn(22f, 44f)
            val dockW = (dockedWidthDp * density).toInt()
            val dockH = (dockedHeightDp * density).toInt()
            val edgeLp = edgeHandleView.layoutParams as LayoutParams
            if (edgeLp.width != dockW || edgeLp.height != dockH) {
                edgeLp.width = dockW
                edgeLp.height = dockH
                edgeHandleView.layoutParams = edgeLp
            }
            edgeHandleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, (dockedHeightDp * 0.30f).coerceIn(11f, 22f))

            val accent = if (state.source == AppSource.LINE) {
                PreviewNotificationManager.COLOR_LINE_GREEN
            } else {
                PreviewNotificationManager.COLOR_WORKS_BLUE
            }
            val r = (dockedWidthDp * 0.65f) * density
            val radii = if (state.dockedRightEdge) {
                floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
            } else {
                floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
            }
            edgeHandleView.background = GradientDrawable().apply {
                cornerRadii = radii
                setColor(accent)
            }
            edgeHandleView.text = if (state.dockedRightEdge) "‹" else "›"
        } else {
            edgeHandleView.visibility = View.GONE
            rootColumn.visibility = View.VISIBLE

            val showMsg = (state.showMessageOverride ?: prefs.showMessageContent) && !state.isMessageAutoHidden
            messageCard.visibility = if (showMsg) View.VISIBLE else View.GONE

            val sourceDot = if (state.source == AppSource.LINE) "LINE" else "LINE WORKS"
            senderTextView.text = "${state.senderName} · $sourceDot"
            messageTextView.text = buildString {
                state.subSender?.let { append("$it：") }
                append(state.latestMessage)
            }
        }

        bubbleRow.translationX = 0f
        bubbleRow.translationY = 0f
        bubbleRow.scaleX = 1f
        bubbleRow.scaleY = 1f
        actionHintView.visibility = View.GONE
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (currentState?.isEdgeDocked == true) {
            return super.onTouchEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downTimeMs = System.currentTimeMillis()
                isDragging = false
                isRepositionDrag = false
                onInteractionStart()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                val dist = hypot(dx, dy)
                val elapsed = System.currentTimeMillis() - downTimeMs

                if (dist > touchSlopPx) {
                    isDragging = true
                }
                if (isDragging) {
                    if (elapsed >= 240L || isRepositionDrag) {
                        isRepositionDrag = true
                        actionHintView.visibility = View.GONE
                        bubbleRow.scaleX = 1.04f
                        bubbleRow.scaleY = 1.04f
                        onDragMoved(dx, dy, false)
                    } else {
                        val previewDx = (dx * 0.22f).coerceIn(-24f * density, 24f * density)
                        val previewDy = (dy * 0.22f).coerceIn(-24f * density, 24f * density)
                        onSwipePreviewOffset(previewDx, previewDy, false)
                        val direction = resolveDirection(dx, dy)
                        val action = currentPrefs.actionFor(direction)
                        if (dist >= hintThresholdPx && action != BubbleSwipeAction.NONE) {
                            actionHintView.text = "${direction.arrow} ${action.label}"
                            actionHintView.visibility = View.VISIBLE
                        } else {
                            actionHintView.visibility = View.GONE
                        }
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                val dist = hypot(dx, dy)
                val elapsed = System.currentTimeMillis() - downTimeMs

                actionHintView.visibility = View.GONE
                bubbleRow.scaleX = 1f
                bubbleRow.scaleY = 1f

                if (isRepositionDrag) {
                    onDragMoved(dx, dy, true)
                    onInteractionCancel()
                } else if (elapsed < 260L && dist >= swipeThresholdPx) {
                    val direction = resolveDirection(dx, dy)
                    val action = currentPrefs.actionFor(direction)
                    onSwipePreviewOffset(0f, 0f, true)
                    onSwipeAction(direction, action)
                } else if (!isDragging && dist < touchSlopPx) {
                    onSwipePreviewOffset(0f, 0f, true)
                    onTapBubble()
                } else if (dist >= touchSlopPx) {
                    onDragMoved(dx, dy, true)
                    onInteractionCancel()
                } else {
                    onSwipePreviewOffset(0f, 0f, true)
                    onInteractionCancel()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                actionHintView.visibility = View.GONE
                bubbleRow.scaleX = 1f
                bubbleRow.scaleY = 1f
                onSwipePreviewOffset(0f, 0f, true)
                onInteractionCancel()
                return true
            }
        }
        return super.onTouchEvent(event)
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
        ) {
            this.source = source
            this.initial = senderName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
            this.unreadCount = unreadCount
            this.avatarBitmap = bitmap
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

            val accent = if (source == AppSource.LINE) {
                PreviewNotificationManager.COLOR_LINE_GREEN
            } else {
                PreviewNotificationManager.COLOR_WORKS_BLUE
            }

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
}
