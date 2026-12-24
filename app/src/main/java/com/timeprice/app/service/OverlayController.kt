package com.timeprice.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Point
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.timeprice.app.domain.calculator.WorkTimeCalculator
import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.UserSettings
import com.timeprice.app.domain.overlay.CompactWorkTimeFormatter
import com.timeprice.app.domain.overlay.CoverLayout
import com.timeprice.app.domain.overlay.FloatingLabelLayout
import com.timeprice.app.domain.overlay.InlinePriceTextFitter
import com.timeprice.app.domain.overlay.InlineRowSpace
import com.timeprice.app.domain.overlay.InlineTextLayoutPolicy
import com.timeprice.app.domain.overlay.PriceBackgroundKind
import com.timeprice.app.domain.overlay.PriceFontWeight
import com.timeprice.app.domain.overlay.PriceVisualStyle
import com.timeprice.app.domain.parser.Bounds
import kotlin.math.abs
import kotlin.math.max

/**
 * A compact work-time label anchored to the confirmed price. Searching and
 * uncertain pages do not create a window. Details open only on user action.
 */
@SuppressLint("ClickableViewAccessibility")
class OverlayController(
    private val context: Context,
    initialX: Int,
    initialY: Int,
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
    private data class PriceResult(
        val price: Double,
        val settings: UserSettings,
        val anchor: Bounds?,
        val visualStyle: PriceVisualStyle?,
        val rowSpace: InlineRowSpace?
    )

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val host = FrameLayout(context)
    private val label = TextView(context)
    private val card = LinearLayout(context)
    private val primaryLabel = TextView(context)
    private val primaryText = TextView(context)
    private val priceText = TextView(context)
    private val rateText = TextView(context)
    private val daysText = TextView(context)
    private val modeButton = button("")
    private val pauseButton = button("")
    private val hideButton = button("隐藏")
    private val closeButton = button("关闭")

    private var phase = Phase.SEARCHING
    private var displayMode = DisplayMode.WORK_TIME
    private var result: PriceResult? = null
    private var expanded = false
    private var ready = false
    private var windowAttached = false
    private var opacity = 0.94f
    private var activeText: String = ""
    private var activeAlternateText: String = ""
    private var opaqueCover = false
    private var lastBounds: Bounds? = null
    private var cardX = initialX
    private var cardY = initialY
    private var positioned = initialX >= 0 && initialY >= 0

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        android.graphics.PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = 0
        y = 0
        alpha = opacity
    }

    init {
        host.setBackgroundColor(Color.TRANSPARENT)
        host.setOnTouchListener { _, event ->
            if (expanded && event.actionMasked == MotionEvent.ACTION_DOWN) {
                expanded = false
                render()
                true
            } else false
        }
        label.apply {
            setTextColor(Color.rgb(255, 249, 234))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(11), dp(7), dp(11), dp(7))
            minHeight = dp(40)
            elevation = dp(4).toFloat()
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.argb(236, 23, 49, 43))
                setStroke(dp(1), Color.argb(130, 255, 215, 145))
            }
            setOnClickListener {
                if (phase == Phase.PRICE && result != null) {
                    expanded = true
                    render()
                }
            }
        }
        host.addView(label, FrameLayout.LayoutParams(WRAP, WRAP))
        buildDetails()
        card.visibility = View.GONE
        host.addView(card, FrameLayout.LayoutParams(dp(DETAIL_WIDTH_DP), WRAP).apply {
            gravity = Gravity.TOP or Gravity.START
        })
    }

    private fun buildDetails() {
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(18), dp(12), dp(18), dp(14))
        card.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.rgb(23, 44, 41), Color.rgb(35, 60, 53))).apply {
            cornerRadius = dp(22).toFloat()
            setStroke(dp(1), Color.argb(95, 255, 215, 145))
        }
        card.elevation = dp(10).toFloat()
        card.isClickable = true

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "时价"
            setTextColor(Color.rgb(255, 228, 175))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            paint.isFakeBoldText = true
        }, LinearLayout.LayoutParams(WRAP, WRAP))
        header.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        header.addView(TextView(context).apply {
            text = "收起"
            setTextColor(Color.rgb(255, 205, 120))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(16), dp(12), dp(6), dp(12))
            setOnClickListener {
                expanded = false
                render()
            }
        }, LinearLayout.LayoutParams(WRAP, WRAP))
        card.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))
        header.setOnTouchListener(DragListener())

        primaryLabel.apply {
            setTextColor(Color.argb(185, 208, 224, 213))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(6), 0, 0)
        }
        card.addView(primaryLabel, LinearLayout.LayoutParams(MATCH, WRAP))
        primaryText.apply {
            setTextColor(Color.rgb(255, 249, 234))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f)
            paint.isFakeBoldText = true
            maxLines = 2
            setPadding(0, dp(1), 0, dp(4))
        }
        card.addView(primaryText, LinearLayout.LayoutParams(MATCH, WRAP))
        listOf(priceText, rateText, daysText).forEach { line ->
            line.setTextColor(Color.argb(220, 224, 235, 227))
            line.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            line.setPadding(0, dp(3), 0, dp(3))
            card.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(9), 0, 0)
        }
        listOf(modeButton, pauseButton, hideButton, closeButton).forEach { b ->
            footer.addView(b, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(4) })
        }
        modeButton.setOnClickListener {
            displayMode = if (displayMode == DisplayMode.WORK_TIME) DisplayMode.WORK_DAYS else DisplayMode.WORK_TIME
            render()
            listener.onDisplayModeToggle()
        }
        pauseButton.setOnClickListener { listener.onPauseToggle() }
        hideButton.setOnClickListener { listener.onHide() }
        closeButton.setOnClickListener { listener.onClose() }
        card.addView(footer, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    private fun button(value: String): TextView = TextView(context).apply {
        text = value
        gravity = Gravity.CENTER
        setTextColor(Color.rgb(255, 225, 176))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setPadding(dp(3), dp(10), dp(3), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(11).toFloat()
            setColor(Color.argb(55, 255, 255, 255))
            setStroke(dp(1), Color.argb(75, 255, 224, 176))
        }
    }

    /** Reserves no screen space; a window is created only when a price is confirmed. */
    fun attach(): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        ready = true
        return true
    }

    fun detach() {
        ready = false
        expanded = false
        phase = Phase.SEARCHING
        result = null
        hideWindow()
    }

    val isAttached: Boolean get() = windowAttached
    val isDetailsExpanded: Boolean get() = expanded
    fun boundsOnScreen(): Bounds? = if (windowAttached) lastBounds else null
    /** True only while an opaque compact block is actually covering a price. */
    fun isOpaqueCoverActive(): Boolean = opaqueCover && windowAttached && phase == Phase.PRICE && !expanded && lastBounds != null
    /** True while an opaque cover session is allocated, including an open detail card. */
    fun isOpaqueCoverAllocated(): Boolean = opaqueCover && windowAttached && phase == Phase.PRICE

    /** Opaque replacement is used only while the optional price reader supplies fresh text. */
    fun setCoverMode(enabled: Boolean) {
        if (opaqueCover == enabled) return
        opaqueCover = enabled
        if (phase == Phase.PRICE && windowAttached && !expanded) render()
    }

    fun updateAppearance(newOpacity: Float, mode: DisplayMode) {
        opacity = newOpacity.coerceIn(0.35f, 1f)
        val changed = displayMode != mode
        displayMode = mode
        if (phase == Phase.PRICE && (changed || windowAttached)) render() else updateWindow()
    }

    private fun hide(phase: Phase) {
        this.phase = phase
        result = null
        expanded = false
        hideWindow()
    }

    fun showSearching() = hide(Phase.SEARCHING)
    fun showWaitingForOtherApp() = hide(Phase.WAITING_FOR_PAGE)
    fun showProtectedContentWarning() = hide(Phase.PROTECTED)
    fun showUnknown() = hide(Phase.UNKNOWN)
    fun showPaused() = hide(Phase.PAUSED)

    fun showPrice(
        price: Double,
        settings: UserSettings,
        screenAnchor: Bounds? = null,
        visualStyle: PriceVisualStyle? = null,
        rowSpace: InlineRowSpace? = null
    ) {
        val preserveLayout = visualStyle == null && result?.price == price
        val previousStyle = result?.visualStyle?.takeIf { preserveLayout }
        val previousSpace = result?.rowSpace?.takeIf { preserveLayout }
        phase = Phase.PRICE
        result = PriceResult(price, settings, screenAnchor, visualStyle ?: previousStyle, rowSpace ?: previousSpace)
        render()
    }

    private fun render() {
        val current = result?.takeIf { phase == Phase.PRICE } ?: run { hideWindow(); return }
        val calculated = WorkTimeCalculator.calculate(current.price, current.settings)
        val daysInline = CompactWorkTimeFormatter.inlineWorkDays(calculated.workDays)
        val durationInline = CompactWorkTimeFormatter.inlineDuration(calculated.roundedMinutes)
        val primaryInline = if (displayMode == DisplayMode.WORK_DAYS) daysInline else durationInline
        val alternateInline = if (displayMode == DisplayMode.WORK_DAYS) daysInline
        else CompactWorkTimeFormatter.inlineAlternateDuration(calculated.roundedMinutes)
        val primaryDetail = if (displayMode == DisplayMode.WORK_DAYS) {
            "约 " + CompactWorkTimeFormatter.workDays(calculated.workDays)
        } else {
            "约 " + CompactWorkTimeFormatter.duration(calculated.roundedMinutes)
        }
        activeText = primaryInline
        activeAlternateText = alternateInline
        label.text = activeText
        label.contentDescription = "相当于 $primaryDetail，点按查看详情"
        primaryLabel.text = if (displayMode == DisplayMode.WORK_TIME) "需要工作" else "相当于"
        primaryText.text = primaryDetail
        priceText.text = "商品价格    " + WorkTimeCalculator.formatCurrency(current.price)
        rateText.text = "个人时薪    " + WorkTimeCalculator.formatHourly(current.settings.hourlyRate)
        daysText.text = if (displayMode == DisplayMode.WORK_TIME) "折算工作日  " + WorkTimeCalculator.formatWorkDays(calculated.workDays)
        else "折算工时    " + WorkTimeCalculator.formatDuration(calculated.roundedMinutes)
        modeButton.text = if (displayMode == DisplayMode.WORK_TIME) "换工作日" else "换工时"
        pauseButton.text = "暂停"
        if (expanded) showDetails() else showLabel(current.anchor)
    }

    private fun showLabel(anchor: Bounds?) {
        if (opaqueCover) showOpaqueLabel(anchor) else showSideLabel(anchor)
    }

    /** Non-destructive fallback when optional price text access is not enabled. */
    private fun showSideLabel(anchor: Bounds?) {
        if (anchor == null) { hideWindow(); return }
        card.visibility = View.GONE
        label.visibility = View.VISIBLE
        label.layoutParams = FrameLayout.LayoutParams(WRAP, WRAP)
        label.setPadding(dp(11), dp(7), dp(11), dp(7))
        label.minHeight = dp(40)
        label.maxLines = 2
        label.elevation = dp(4).toFloat()
        label.scaleX = 1f
        label.letterSpacing = 0f
        label.paint.isFakeBoldText = false
        label.setTypeface(Typeface.create("sans-serif", Typeface.BOLD))
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        label.background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.argb(236, 23, 49, 43))
            setStroke(dp(1), Color.argb(130, 255, 215, 145))
        }
        label.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val screen = screenSize()
        val position = FloatingLabelLayout.place(anchor, label.measuredWidth, label.measuredHeight,
            screen.x, screen.y, dp(7), dp(5), dp(24)) ?: run { hideWindow(); return }
        params.width = WindowManager.LayoutParams.WRAP_CONTENT
        params.height = WindowManager.LayoutParams.WRAP_CONTENT
        params.x = position.x
        params.y = position.y
        params.alpha = max(opacity, MIN_COMPACT_OPACITY)
        if (attachWindow()) {
            updateWindow()
            lastBounds = Bounds(position.x, position.y, position.x + label.measuredWidth, position.y + label.measuredHeight)
        }
    }

    /** Opaque replacement of the full confirmed amount; never shows the original digits through it. */
    private fun showOpaqueLabel(anchor: Bounds?) {
        if (anchor == null) { hideWindow(); return }
        card.visibility = View.GONE
        label.visibility = View.VISIBLE
        val screen = screenSize()
        // Cover the entire confirmed price line, including anti-aliased glyph
        // edges. The work time is drawn inside that same opaque rectangle.
        val cover = CoverLayout.bounds(anchor, screen.x, screen.y, dp(COVER_PAD_X_DP), dp(COVER_PAD_Y_DP))
            ?: run { hideWindow(); return }
        val style = result?.visualStyle
        if (style != null) {
            val minimum = max(sp(12f), style.textSizePx * 0.42f)
            val preferred = max(minimum, InlineTextLayoutPolicy.preferredTextSizePx(style, cover.height.toFloat()))
            val displayCover = InlineTextLayoutPolicy.coverBounds(
                anchor = anchor,
                verticalCover = cover,
                rowSpace = result?.rowSpace,
                fullDisplayText = activeText,
                preferredSizePx = preferred
            )
            showStyledOpaqueLabel(anchor, displayCover, style, preferred, minimum)
            return
        }
        val coverHeight = cover.height
        val coverWidth = cover.width
        // Fit the complete time inside the real price bounds; never truncate.
        val maxTextPx = (coverHeight * COVER_TEXT_HEIGHT_FRACTION).coerceIn(sp(12f), sp(32f))
        val textPx = fitTextSize(activeText, maxTextPx, max(1, coverWidth - dp(8)))
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx)
        label.setPadding(dp(4), 0, dp(4), 0)
        label.includeFontPadding = false
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        label.layoutParams = FrameLayout.LayoutParams(MATCH, MATCH)
        label.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        label.minHeight = coverHeight
        label.background = GradientDrawable().apply {
            cornerRadius = dp(COVER_RADIUS_DP).toFloat()
            setColor(Color.rgb(23, 49, 43))
        }
        label.elevation = 0f
        label.scaleX = 1f
        label.letterSpacing = 0f
        label.paint.isFakeBoldText = false
        params.width = coverWidth
        params.height = coverHeight
        params.x = cover.left
        params.y = cover.top
        // Fully opaque by design: the old price must not show through. The
        // opacity setting only applies to the user-opened details panel.
        params.alpha = 1f
        if (attachWindow()) {
            label.requestLayout()
            updateWindow()
            lastBounds = cover
        }
    }

    /**
     * Draws the compact time in the sampled original amount's color, background,
     * size, weight, width tendency and baseline. The rectangle is always opaque;
     * degraded styles carry adaptive solid colors instead of a transparent patch.
     */
    private fun showStyledOpaqueLabel(
        anchor: Bounds,
        cover: Bounds,
        style: PriceVisualStyle,
        preferredSizePx: Float,
        minReadablePx: Float
    ) {
        card.visibility = View.GONE
        label.visibility = View.VISIBLE
        val availableWidth = max(1f, cover.width - dp(1).coerceAtLeast(1).toFloat())
        val plan = InlineTextLayoutPolicy.choose(
            fullText = activeText,
            alternateText = activeAlternateText,
            preferredSizePx = preferredSizePx,
            maxWidthPx = availableWidth,
            maxHeightPx = cover.height.toFloat(),
            minReadablePx = minReadablePx
        )
        label.text = plan.text
        label.includeFontPadding = false
        label.maxLines = 1
        label.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        label.layoutParams = FrameLayout.LayoutParams(MATCH, MATCH)
        label.minHeight = 0
        label.elevation = 0f
        label.letterSpacing = 0f
        label.paint.isFakeBoldText = false
        label.typeface = styledTypeface(style)
        label.setTextColor(style.foregroundArgb)
        label.background = if (style.backgroundKind == PriceBackgroundKind.GRADIENT && style.backgroundEndArgb != null) {
            GradientDrawable(
                if (style.gradientVertical) GradientDrawable.Orientation.TOP_BOTTOM else GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(style.backgroundArgb, style.backgroundEndArgb)
            ).apply { cornerRadius = style.cornerRadiusPx }
        } else {
            GradientDrawable().apply {
                cornerRadius = style.cornerRadiusPx
                setColor(style.backgroundArgb)
            }
        }
        val fitted = plan.fitted
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, fitted.textSizePx)
        val measured = label.paint.measureText(plan.text).coerceAtLeast(1f)
        val correctedScale = if (measured * fitted.horizontalScale > availableWidth) {
            (availableWidth / measured).coerceIn(0.001f, fitted.horizontalScale)
        } else fitted.horizontalScale
        Log.i(
            "TimePriceOverlay",
            "inline layout ink=${style.inkHeightPx} degraded=${style.isDegraded} row=${result?.rowSpace} cover=${cover.width}x${cover.height} form=${plan.form} size=${plan.fitted.textSizePx} scale=$correctedScale"
        )
        label.pivotX = cover.width / 2f
        label.pivotY = cover.height / 2f
        label.scaleX = correctedScale
        val metrics = label.paint.fontMetrics
        val minBaseline = (-metrics.ascent + 1f).coerceAtMost(cover.height - 1f)
        val maxBaseline = (cover.height - metrics.descent - 1f).coerceAtLeast(minBaseline)
        val baselineLift = (style.inkHeightPx * 0.05f).coerceIn(0f, 4f)
        val targetBaseline = (style.baselineOffsetPx + (anchor.top - cover.top) - baselineLift)
            .coerceIn(minBaseline, maxBaseline)
        val ascent = metrics.ascent
        val desiredTopPadding = (targetBaseline + ascent).toInt().coerceIn(0, max(0, cover.height - 1))
        label.setPadding(0, desiredTopPadding, 0, 0)
        params.width = cover.width
        params.height = cover.height
        params.x = cover.left
        params.y = cover.top
        params.alpha = 1f
        if (attachWindow()) {
            label.requestLayout()
            updateWindow()
            lastBounds = cover
        }
    }

    private fun styledTypeface(style: PriceVisualStyle): Typeface = when (style.fontWeight) {
        PriceFontWeight.BOLD -> Typeface.create(style.fontFamily, Typeface.BOLD)
        PriceFontWeight.MEDIUM -> Typeface.create(
            if (style.fontFamily.contains("condensed")) "sans-serif-condensed" else "sans-serif-medium",
            Typeface.NORMAL
        )
        PriceFontWeight.NORMAL -> Typeface.create(style.fontFamily, Typeface.NORMAL)
    }

    /** Largest font size up to preferred whose complete text fits the width. */
    private fun fitTextSize(text: String, preferred: Float, availableWidth: Int): Float {
        var size = preferred.coerceAtLeast(sp(10f))
        val paint = android.text.TextPaint(label.paint)
        while (size > sp(10f)) {
            paint.textSize = size
            if (paint.measureText(text) <= availableWidth) break
            size -= sp(0.5f)
        }
        return size
    }

    private fun showDetails() {
        label.visibility = View.GONE
        card.visibility = View.VISIBLE
        params.width = WindowManager.LayoutParams.MATCH_PARENT
        params.height = WindowManager.LayoutParams.MATCH_PARENT
        params.x = 0
        params.y = 0
        params.alpha = opacity
        val screen = screenSize()
        val width = dp(DETAIL_WIDTH_DP)
        card.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val height = card.measuredHeight.coerceAtLeast(dp(180))
        if (!positioned) {
            val anchor = result?.anchor
            cardX = anchor?.left ?: dp(12)
            cardY = if (anchor != null) anchor.bottom + dp(76) else dp(64)
            positioned = true
        }
        clampCard(width, height, screen)
        positionCard(width, height)
        if (attachWindow()) {
            updateWindow()
            lastBounds = Bounds(cardX, cardY, cardX + width, cardY + height)
        }
    }

    private fun positionCard(width: Int, height: Int) {
        val lp = (card.layoutParams as? FrameLayout.LayoutParams) ?: FrameLayout.LayoutParams(width, WRAP)
        lp.width = width
        lp.height = WRAP
        lp.gravity = Gravity.TOP or Gravity.START
        lp.leftMargin = cardX
        lp.topMargin = cardY
        card.layoutParams = lp
        card.requestLayout()
        if (windowAttached) runCatching { windowManager.updateViewLayout(host, params) }
        lastBounds = Bounds(cardX, cardY, cardX + width, cardY + height)
    }

    private fun clampCard(width: Int, height: Int, screen: Point) {
        val edge = dp(8)
        cardX = cardX.coerceIn(edge, max(edge, screen.x - width - edge))
        cardY = cardY.coerceIn(edge, max(edge, screen.y - height - edge))
    }

    private fun attachWindow(): Boolean {
        if (!ready || !Settings.canDrawOverlays(context)) return false
        if (windowAttached) return true
        return try {
            windowManager.addView(host, params)
            windowAttached = true
            host.post {
                if (!windowAttached) return@post
                if (expanded && card.width > 0 && card.height > 0) {
                    lastBounds = Bounds(cardX, cardY, cardX + card.width, cardY + card.height)
                } else if (label.width > 0 && label.height > 0) {
                    lastBounds = Bounds(params.x, params.y, params.x + label.width, params.y + label.height)
                }
            }
            true
        } catch (_: RuntimeException) {
            windowAttached = false
            lastBounds = null
            false
        }
    }

    private fun updateWindow() {
        if (!windowAttached) return
        params.alpha = when {
            expanded -> opacity
            opaqueCover -> 1f
            else -> max(opacity, MIN_COMPACT_OPACITY)
        }
        try { windowManager.updateViewLayout(host, params) } catch (_: RuntimeException) {
            windowAttached = false
            lastBounds = null
        }
    }

    private fun hideWindow() {
        lastBounds = null
        if (!windowAttached) return
        windowAttached = false
        try { windowManager.removeViewImmediate(host) } catch (_: RuntimeException) {
            // The system may have already removed the window.
        }
    }

    private fun screenSize(): Point = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val b = windowManager.currentWindowMetrics.bounds
        Point(b.width(), b.height())
    } else {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealMetrics(metrics)
        Point(metrics.widthPixels, metrics.heightPixels)
    }

    private inner class DragListener : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            if (!expanded) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY; startX = cardX; startY = cardY; moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) moved = true
                    if (moved) {
                        val width = dp(DETAIL_WIDTH_DP)
                        val height = if (card.height > 0) card.height else dp(220)
                        cardX = startX + dx.toInt(); cardY = startY + dy.toInt()
                        clampCard(width, height, screenSize())
                        positionCard(width, height)
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved) listener.onPositionChanged(cardX, cardY)
                    return true
                }
            }
            return false
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), context.resources.displayMetrics).toInt()

    private fun sp(value: Float): Float = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, value, context.resources.displayMetrics)

    companion object {
        private const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        private const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT
        private const val DETAIL_WIDTH_DP = 304
        private const val MIN_COMPACT_OPACITY = 0.78f
        private const val COVER_PAD_X_DP = 3
        private const val COVER_PAD_Y_DP = 3
        private const val COVER_RADIUS_DP = 4
        private const val COVER_TEXT_HEIGHT_FRACTION = 0.62f
    }
}

