package com.timeprice.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Point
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
import com.timeprice.app.domain.calculator.WorkTimeCalculator
import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.UserSettings
import com.timeprice.app.domain.parser.Bounds
import kotlin.math.abs
import kotlin.math.max

/**
 * A WindowManager card built from native views. It can live above other apps
 * without depending on an Activity or a second Compose runtime.
 */
@SuppressLint("ClickableViewAccessibility")
class OverlayController(
    private val context: Context,
    private val initialX: Int,
    private val initialY: Int,
    private val listener: Listener
) {
    interface Listener {
        fun onPauseToggle()
        fun onHide()
        fun onClose()
        fun onDisplayModeToggle()
        fun onPositionChanged(x: Int, y: Int)
    }

    private enum class Phase { SEARCHING, WAITING_FOR_PAGE, PRICE, UNKNOWN, PAUSED, PROTECTED }

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val root = LinearLayout(context)
    private val header = LinearLayout(context)
    private val primaryLabel = TextView(context)
    private val primaryText = TextView(context)
    private val details = LinearLayout(context)
    private val priceText = TextView(context)
    private val rateText = TextView(context)
    private val daysText = TextView(context)
    private val footer = LinearLayout(context)
    private val modeButton = actionButton("")
    private val pauseButton = actionButton("")
    private val hideButton = actionButton("隐藏")
    private val closeButton = actionButton("关闭")
    private val expandButton = TextView(context)

    private var phase = Phase.SEARCHING
    private var displayMode = DisplayMode.WORK_TIME
    private var result: PriceResult? = null
    private var expanded = true
    private var attached = false
    private var opacity = 0.94f
    private var lastBounds: Bounds? = null

    private data class PriceResult(val price: Double, val settings: UserSettings)

    private val params = WindowManager.LayoutParams(
        dp(if (expanded) 320 else 212),
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        android.graphics.PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = initialX
        y = initialY
        alpha = opacity
    }

    init {
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(dp(18), dp(14), dp(18), dp(14))
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(23, 44, 41), Color.rgb(35, 60, 53))
        ).apply {
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), Color.argb(95, 255, 215, 145))
        }
        root.elevation = dp(10).toFloat()

        header.orientation = LinearLayout.HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        val brand = TextView(context).apply {
            text = "时价"
            setTextColor(Color.rgb(255, 228, 175))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            paint.isFakeBoldText = true
        }
        val english = TextView(context).apply {
            text = "  TIMEPRICE"
            setTextColor(Color.argb(150, 220, 233, 224))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
            letterSpacing = 0.12f
        }
        val dragHint = TextView(context).apply {
            text = "⋮⋮ 拖动"
            setTextColor(Color.argb(165, 220, 233, 224))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(5), dp(8), dp(5))
        }
        expandButton.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        expandButton.setTextColor(Color.rgb(255, 205, 120))
        expandButton.gravity = Gravity.CENTER
        expandButton.setPadding(dp(12), dp(7), dp(4), dp(7))
        expandButton.setOnClickListener {
            expanded = !expanded
            render()
        }
        header.addView(brand, LinearLayout.LayoutParams(WRAP, WRAP))
        header.addView(english, LinearLayout.LayoutParams(WRAP, WRAP))
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(dragHint, LinearLayout.LayoutParams(WRAP, WRAP))
        header.addView(expandButton, LinearLayout.LayoutParams(WRAP, WRAP))
        root.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))
        header.setOnTouchListener(DragTouchListener())

        primaryLabel.setTextColor(Color.argb(185, 208, 224, 213))
        primaryLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        primaryLabel.setPadding(0, dp(9), 0, 0)
        root.addView(primaryLabel, LinearLayout.LayoutParams(MATCH, WRAP))

        primaryText.setTextColor(Color.rgb(255, 249, 234))
        primaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f)
        primaryText.paint.isFakeBoldText = true
        primaryText.maxLines = 2
        primaryText.setPadding(0, dp(1), 0, dp(3))
        root.addView(primaryText, LinearLayout.LayoutParams(MATCH, WRAP))

        details.orientation = LinearLayout.VERTICAL
        details.setPadding(0, dp(8), 0, dp(2))
        listOf(priceText, rateText, daysText).forEach { line ->
            line.setTextColor(Color.argb(220, 224, 235, 227))
            line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            line.setPadding(0, dp(3), 0, dp(3))
            details.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        root.addView(details, LinearLayout.LayoutParams(MATCH, WRAP))

        footer.orientation = LinearLayout.HORIZONTAL
        footer.gravity = Gravity.CENTER
        footer.setPadding(0, dp(9), 0, 0)
        footer.addView(modeButton, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(4) })
        footer.addView(pauseButton, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(4) })
        footer.addView(hideButton, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(4) })
        footer.addView(closeButton, LinearLayout.LayoutParams(0, WRAP, 1f))
        root.addView(footer, LinearLayout.LayoutParams(MATCH, WRAP))

        modeButton.setOnClickListener {
            displayMode = if (displayMode == DisplayMode.WORK_TIME) DisplayMode.WORK_DAYS else DisplayMode.WORK_TIME
            render()
            listener.onDisplayModeToggle()
        }
        pauseButton.setOnClickListener { listener.onPauseToggle() }
        hideButton.setOnClickListener { listener.onHide() }
        closeButton.setOnClickListener { listener.onClose() }

        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBounds() }
        render()
    }

    private fun actionButton(label: String): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.rgb(255, 225, 176))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(3), dp(8), dp(3), dp(8))
        background = GradientDrawable().apply {
            cornerRadius = dp(11).toFloat()
            setColor(Color.argb(55, 255, 255, 255))
            setStroke(dp(1), Color.argb(75, 255, 224, 176))
        }
    }

    fun attach(): Boolean {
        if (attached) return true
        if (!Settings.canDrawOverlays(context)) return false
        return try {
            clamp()
            windowManager.addView(root, params)
            attached = true
            root.post {
                clamp()
                updateBounds()
            }
            true
        } catch (_: RuntimeException) {
            false
        }
    }

    fun detach() {
        if (!attached) return
        attached = false
        lastBounds = null
        try {
            windowManager.removeViewImmediate(root)
        } catch (_: RuntimeException) {
            // The window can already be gone after a system-side capture revoke.
        }
    }

    val isAttached: Boolean get() = attached

    fun boundsOnScreen(): Bounds? = if (attached) lastBounds else null

    fun updateAppearance(newOpacity: Float, mode: DisplayMode) {
        opacity = newOpacity.coerceIn(0.35f, 1f)
        params.alpha = opacity
        if (displayMode != mode) {
            displayMode = mode
            render()
        }
        if (attached) {
            try {
                windowManager.updateViewLayout(root, params)
            } catch (_: RuntimeException) {
                // The next show/attach recreates the window cleanly.
            }
        }
    }

    fun showSearching() {
        phase = Phase.SEARCHING
        result = null
        primaryLabel.text = "时价识别中"
        primaryText.text = "正在识别价格…"
        primaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        details.visibility = View.GONE
        footer.visibility = View.GONE
        expandButton.visibility = View.GONE
        syncWindow()
    }

    fun showPrice(price: Double, settings: UserSettings) {
        phase = Phase.PRICE
        result = PriceResult(price, settings)
        render()
    }

    fun showWaitingForOtherApp() {
        phase = Phase.WAITING_FOR_PAGE
        result = null
        primaryLabel.text = "隐私保护"
        primaryText.text = "打开购物或测试页面后开始识别"
        primaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        details.visibility = View.GONE
        footer.visibility = View.GONE
        expandButton.visibility = View.GONE
        syncWindow()
    }

    fun showProtectedContentWarning() {
        phase = Phase.PROTECTED
        result = null
        primaryLabel.text = "安全保护"
        primaryText.text = "当前页面不允许截屏，已停止识别"
        primaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        details.visibility = if (expanded) View.VISIBLE else View.GONE
        priceText.text = "检测到受保护画面，未读取任何内容"
        rateText.text = "请切换到正常购物页面后重新开启"
        daysText.text = "重新开启前不会继续识别"
        footer.visibility = View.GONE
        expandButton.visibility = View.GONE
        syncWindow()
    }

    fun showUnknown() {
        phase = Phase.UNKNOWN
        result = null
        primaryLabel.text = "暂未识别"
        primaryText.text = "暂未识别到价格"
        primaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f)
        details.visibility = if (expanded) View.VISIBLE else View.GONE
        priceText.text = "请把商品售价留在屏幕内"
        rateText.text = "拖动卡片，避免遮挡价格"
        daysText.text = "有多个相近价格时不会随意选择"
        footer.visibility = if (expanded) View.VISIBLE else View.GONE
        modeButton.text = if (displayMode == DisplayMode.WORK_TIME) "换工作日" else "换工时"
        pauseButton.text = "暂停"
        expandButton.text = if (expanded) "收起" else "展开"
        syncWindow()
    }

    fun showPaused() {
        phase = Phase.PAUSED
        if (result != null) {
            setPrimaryText()
            primaryLabel.text = "已暂停 · 上次识别"
        } else {
            primaryLabel.text = "已暂停"
            primaryText.text = "识别已暂停"
            details.visibility = View.GONE
        }
        footer.visibility = if (expanded) View.VISIBLE else View.GONE
        pauseButton.text = "继续"
        expandButton.text = if (expanded) "收起" else "展开"
        syncWindow()
    }

    private fun render() {
        when (phase) {
            Phase.SEARCHING -> showSearching()
            Phase.WAITING_FOR_PAGE -> showWaitingForOtherApp()
            Phase.PROTECTED -> showProtectedContentWarning()
            Phase.PAUSED -> showPaused()
            Phase.UNKNOWN -> showUnknown()
            Phase.PRICE -> {
                val current = result ?: return
                val calculated = WorkTimeCalculator.calculate(current.price, current.settings)
                setPrimaryText()
                primaryLabel.text = if (displayMode == DisplayMode.WORK_TIME) "需要工作" else "相当于"
                val workDays = WorkTimeCalculator.formatWorkDays(calculated.workDays)
                val duration = WorkTimeCalculator.formatDuration(calculated.roundedMinutes)
                priceText.text = "商品价格    " + WorkTimeCalculator.formatCurrency(current.price)
                rateText.text = "个人时薪    " + WorkTimeCalculator.formatHourly(current.settings.hourlyRate)
                daysText.text = if (displayMode == DisplayMode.WORK_TIME) {
                    "折算工作日  " + workDays
                } else {
                    "折算工时    " + duration
                }
                details.visibility = if (expanded) View.VISIBLE else View.GONE
                footer.visibility = if (expanded) View.VISIBLE else View.GONE
                modeButton.text = if (displayMode == DisplayMode.WORK_TIME) "换工作日" else "换工时"
                pauseButton.text = "暂停"
                expandButton.text = if (expanded) "收起" else "展开"
                expandButton.visibility = View.VISIBLE
                syncWindow()
            }
        }
    }

    private fun setPrimaryText() {
        val current = result
        primaryText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f)
        primaryText.text = if (current == null) {
            "暂未识别到价格"
        } else {
            val actual = WorkTimeCalculator.calculate(current.price, current.settings)
            if (displayMode == DisplayMode.WORK_DAYS) WorkTimeCalculator.formatWorkDays(actual.workDays)
            else WorkTimeCalculator.formatDuration(actual.roundedMinutes)
        }
    }

    private fun syncWindow() {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(dp(if (expanded) 320 else 212), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val target = dp(if (expanded) 320 else 212)
        if (params.width != target) {
            params.width = target
            if (attached) {
                clamp()
                try {
                    windowManager.updateViewLayout(root, params)
                } catch (_: RuntimeException) {
                    Unit
                }
            }
        }
        if (attached) {
            root.post {
                clamp()
                updateBounds()
            }
        }
    }

    private fun updateBounds() {
        if (!attached || root.width <= 0 || root.height <= 0) {
            lastBounds = null
            return
        }
        lastBounds = Bounds(params.x, params.y, params.x + root.width, params.y + root.height)
    }

    private fun clamp() {
        val screen = screenSize()
        val cardWidth = if (root.width > 0) root.width else params.width.coerceAtLeast(dp(212))
        val cardHeight = if (root.height > 0) root.height else dp(220)
        params.x = params.x.coerceIn(0, max(0, screen.x - cardWidth))
        params.y = params.y.coerceIn(0, max(0, screen.y - cardHeight))
    }

    private fun screenSize(): Point {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Point(metrics.widthPixels, metrics.heightPixels)
        }
    }

    private inner class DragTouchListener : View.OnTouchListener {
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
                    startX = params.x
                    startY = params.y
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        clamp()
                        if (attached) {
                            try {
                                windowManager.updateViewLayout(root, params)
                            } catch (_: RuntimeException) {
                                Unit
                            }
                        }
                        updateBounds()
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) listener.onPositionChanged(params.x, params.y)
                    return true
                }
            }
            return false
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
    }
}
