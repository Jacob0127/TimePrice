package com.timeprice.app.service

import android.graphics.Typeface
import android.text.TextPaint
import com.timeprice.app.domain.overlay.InlineTextPlan
import com.timeprice.app.domain.overlay.InlineTimeForm
import com.timeprice.app.domain.overlay.PriceFontWeight
import com.timeprice.app.domain.overlay.PriceVisualStyle

internal data class InlineTextRenderMetrics(
    val measuredWidthPx: Float,
    val horizontalScale: Float
)

/** Applies the chosen inline-time form to the paint that TextView measures and draws with. */
internal object InlineTimeTextRenderer {
    private const val COLON_FONT_FAMILY = "sans-serif-condensed"

    fun typefaceFor(style: PriceVisualStyle, form: InlineTimeForm): Typeface {
        // H:MM sizing and width assumptions use condensed digit/colon advances.
        // The same family must reach the paint used for final measurement/draw.
        val family = if (form == InlineTimeForm.COLON) COLON_FONT_FAMILY else style.fontFamily
        return when (style.fontWeight) {
            PriceFontWeight.BOLD -> Typeface.create(family, Typeface.BOLD)
            PriceFontWeight.MEDIUM -> Typeface.create(
                if (family.contains("condensed")) COLON_FONT_FAMILY else "sans-serif-medium",
                Typeface.NORMAL
            )
            PriceFontWeight.NORMAL -> Typeface.create(family, Typeface.NORMAL)
        }
    }

    fun apply(
        paint: TextPaint,
        style: PriceVisualStyle,
        plan: InlineTextPlan,
        availableWidthPx: Float
    ): InlineTextRenderMetrics {
        paint.isFakeBoldText = false
        paint.typeface = typefaceFor(style, plan.form)
        paint.textSize = plan.fitted.textSizePx
        val measured = paint.measureText(plan.text).coerceAtLeast(1f)
        val fitted = plan.fitted
        val correctedScale = if (measured * fitted.horizontalScale > availableWidthPx) {
            (availableWidthPx / measured).coerceIn(0.001f, fitted.horizontalScale)
        } else {
            fitted.horizontalScale
        }
        return InlineTextRenderMetrics(measured, correctedScale)
    }
}
