package com.timeprice.app.service

import android.animation.ValueAnimator
import android.graphics.Color
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.timeprice.app.domain.recognition.StatusPresentation
import com.timeprice.app.domain.recognition.StatusTone
import com.timeprice.app.domain.recognition.LiveRecognitionState
import kotlin.math.abs
import kotlin.math.max

/**
 * A small, app-owned semantic status ball. It is separate from the price cover
 * and never hides the system's screen-cast security indicator.
 */
class StatusBallController(
    private val context: Context,
    initialX: Int,
    initialY: Int,
    private val listener: Listener
) {
    interface Listener {
        fun onStatusBallTap()
        fun onStatusBallMoved(x: Int, y: Int)
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val root = LinearLayout(context)
    private val dot = TextView(context)
    private val stateText = TextView(context)
    private val detailText = TextView(context)
    private var attached = false
    private var visible = false
    private var x = initialX
    private var y = initialY
    private var positioned = initialX >= 0 && initialY >= 0
    private var opacity = 0.94f
    private var lastSignature: Int? = null
    private var lastTone = StatusTone.ACTIVE
    private var expanded = false
    private var currentPresentation = StatusPresentation(
        LiveRecognitionState.SEARCHING, "正在识别", null, StatusTone.ACTIVE
    )

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        alpha = opacity
    }

    init {
        root.orientation = LinearLayout.HORIZONTAL
        root.gravity = Gravity.CENTER
        root.setPadding(dp(9), dp(6), dp(11), dp(6))
        root.minimumWidth = dp(62)
        root.minimumHeight = dp(44)
        root.elevation = dp(7).toFloat()
        root.isClickable = true
        dot.gravity = Gravity.CENTER
        dot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        dot.setTextColor(Color.rgb(255, 240, 194))
        dot.setPadding(0, 0, dp(6), 0)
        stateText.setTextColor(Color.rgb(255, 249, 234))
        stateText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        stateText.gravity = Gravity.START
        stateText.maxLines = 1
        detailText.setTextColor(Color.rgb(191, 220, 205))
        detailText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        detailText.gravity = Gravity.START
        detailText.maxLines = 5
        detailText.maxWidth = dp(248)
        val textColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(stateText)
            addView(detailText)
        }
        root.addView(dot, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER_VERTICAL })
        root.addView(textColumn, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER_VERTICAL })
        root.setOnClickListener {
            if (currentPresentation.state == LiveRecognitionState.AMBIGUOUS) {
                expanded = !expanded
                renderPresentation()
                if (visible) refreshWindowWithoutAdding()
            } else {
                listener.onStatusBallTap()
            }
        }
        root.setOnTouchListener(DragListener())
        setPresentation(currentPresentation)
    }

    /** Call from main thread when the user enabled/disabled status display. */
    fun setEnabled(enabled: Boolean) {
        visible = enabled && Settings.canDrawOverlays(context)
        if (!visible) {
            remove()
            return
        }
        if (attached) {
            updateWindow()
            return
        }
        if (!positioned) {
            val screen = screenSize()
            x = screen.x - dp(118)
            y = max(dp(78), screen.y / 3)
            positioned = true
        }
        clamp()
        try {
            wm.addView(root, params)
            attached = true
            updateWindow()
            if (lastTone == StatusTone.ACTIVE) startPulse()
            root.post {
                if (attached) {
                    clamp()
                    updateWindow()
                }
            }
        } catch (_: RuntimeException) {
            attached = false
        }
    }

    fun updateOpacity(value: Float) {
        opacity = value.coerceIn(0.55f, 1f)
        if (attached) updateWindow()
    }

    fun setPresentation(presentation: StatusPresentation) {
        val signature = presentation.label.hashCode() * 31 + (presentation.detail?.hashCode() ?: 0)
        if (signature == lastSignature && attached) return
        val changed = signature != lastSignature
        lastSignature = signature
        currentPresentation = presentation
        if (changed) expanded = false
        renderPresentation()
        if (visible) refreshWindowWithoutAdding()
    }

    private fun renderPresentation() {
        val presentation = currentPresentation
        lastTone = presentation.tone
        stateText.text = presentation.label
        val ambiguous = presentation.state == LiveRecognitionState.AMBIGUOUS
        val showDetail = !presentation.detail.isNullOrBlank() && (!ambiguous || expanded)
        detailText.text = if (showDetail) presentation.detail.orEmpty() else ""
        detailText.visibility = if (showDetail) View.VISIBLE else View.GONE
        dot.text = when (presentation.tone) {
            StatusTone.ACTIVE -> "◌"
            StatusTone.SUCCESS -> "◉"
            StatusTone.QUIET -> "·"
            StatusTone.WARNING -> "!"
            StatusTone.PAUSED -> "Ⅱ"
        }
        val color = when (presentation.tone) {
            StatusTone.ACTIVE -> Color.rgb(23, 69, 62)
            StatusTone.SUCCESS -> Color.rgb(24, 82, 61)
            StatusTone.QUIET -> Color.rgb(62, 76, 77)
            StatusTone.WARNING -> Color.rgb(91, 66, 35)
            StatusTone.PAUSED -> Color.rgb(76, 73, 71)
        }
        root.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(color)
            setStroke(dp(1), Color.argb(130, 255, 215, 145))
        }
        root.contentDescription = when {
            ambiguous && expanded -> presentation.label + "，" + presentation.detail.orEmpty() + "，点按收起候选"
            ambiguous -> presentation.label + "，点按展开候选和原因"
            else -> presentation.label + (presentation.detail?.let { "，$it" } ?: "") + "，点按打开时价"
        }
        if (presentation.tone == StatusTone.ACTIVE) startPulse() else stopPulse()
    }

    private fun refreshWindowWithoutAdding() {
        if (!attached) {
            setEnabled(visible)
            return
        }
        root.post {
            if (!attached) return@post
            // A status/detail width change can alter the right/bottom edge.
            // Keep the ball inside the current display after every repaint.
            clamp()
            updateWindow()
        }
    }

    fun remove() {
        if (!attached) return
        attached = false
        stopPulse()
        runCatching { wm.removeViewImmediate(root) }
    }

    private var pulse: ValueAnimator? = null

    private fun startPulse() {
        if (!attached || pulse != null) return
        dot.alpha = 1f
        pulse = ValueAnimator.ofFloat(1f, 0.3f).apply {
            duration = 620L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { dot.alpha = it.animatedValue as Float }
            start()
        }
    }

    private fun stopPulse() {
        pulse?.cancel()
        pulse = null
        dot.alpha = 1f
    }

    fun detach() {
        visible = false
        remove()
    }

    fun bounds(): com.timeprice.app.domain.parser.Bounds? =
        if (attached) com.timeprice.app.domain.parser.Bounds(x, y, x + root.width, y + root.height) else null

    private fun updateWindow() {
        if (!attached) return
        params.x = x
        params.y = y
        params.alpha = opacity
        runCatching { wm.updateViewLayout(root, params) }
    }

    private fun clamp() {
        val screen = screenSize()
        val width = if (root.width > 0) root.width else dp(110)
        val height = if (root.height > 0) root.height else dp(46)
        x = x.coerceIn(0, max(0, screen.x - width))
        y = y.coerceIn(0, max(0, screen.y - height))
        params.x = x
        params.y = y
    }

    private fun screenSize(): android.graphics.Point = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val b = wm.currentWindowMetrics.bounds
        android.graphics.Point(b.width(), b.height())
    } else {
        val m = DisplayMetrics()
        @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(m)
        android.graphics.Point(m.widthPixels, m.heightPixels)
    }

    private inner class DragListener : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = x
                    startY = y
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        x = startX + dx.toInt()
                        y = startY + dy.toInt()
                        clamp()
                        updateWindow()
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) {
                        clamp()
                        updateWindow()
                        listener.onStatusBallMoved(x, y)
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        v.performClick()
                    }
                    return true
                }
            }
            return false
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()
}
