package com.timeprice.app.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.text.TextPaint
import com.timeprice.app.domain.overlay.InlineTextLayoutPolicy
import com.timeprice.app.domain.overlay.InlineTimeForm
import com.timeprice.app.domain.overlay.PriceBackgroundKind
import com.timeprice.app.domain.overlay.PriceFontWeight
import com.timeprice.app.domain.overlay.PriceFontWidth
import com.timeprice.app.domain.overlay.PriceVisualStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InlineTimeTextRendererTest {
    @Test
    fun hmmIsDrawnAndMeasuredWithTheCondensedGlyphsAssumedByTheLayout() {
        val style = style()
        val plan = constrainedHmmPlan(style)
        assertEquals(InlineTimeForm.COLON, plan.form)
        assertEquals("38:53", plan.text)

        val actual = TextPaint(Paint.ANTI_ALIAS_FLAG)
        val metrics = InlineTimeTextRenderer.apply(actual, style, plan, availableWidthPx = 163f)
        val expected = configuredPaint("sans-serif-condensed", Typeface.BOLD, plan.fitted.textSizePx)
        val unconverted = configuredPaint("sans-serif", Typeface.BOLD, plan.fitted.textSizePx)

        assertEquals(Typeface.create("sans-serif-condensed", Typeface.BOLD), actual.typeface)
        assertNotEquals(Typeface.create("sans-serif", Typeface.BOLD), actual.typeface)
        assertEquals(plan.fitted.textSizePx, actual.textSize, 0f)
        assertEquals(expected.measureText(plan.text), metrics.measuredWidthPx, 0.01f)
        assertEquals(metrics.measuredWidthPx, actual.measureText(plan.text), 0.01f)
        assertTrue(
            "condensed H:MM ${metrics.measuredWidthPx}px must be narrower than regular ${unconverted.measureText(plan.text)}px",
            metrics.measuredWidthPx < unconverted.measureText(plan.text) - 2f
        )
        assertTrue(metrics.measuredWidthPx * metrics.horizontalScale <= 163.01f)

        val actualGlyphs = renderGlyphs(actual, plan.text)
        val expectedGlyphs = renderGlyphs(expected, plan.text)
        val regularGlyphs = renderGlyphs(unconverted, plan.text)
        assertTrue("pixels must match real condensed glyphs", actualGlyphs.pixels.contentEquals(expectedGlyphs.pixels))
        assertFalse("regular sans-serif glyphs must be detectable as a regression", actualGlyphs.pixels.contentEquals(regularGlyphs.pixels))
        assertTrue(
            "rendered H:MM ink height ${actualGlyphs.inkBounds.height()}px must retain at least 80% of the 55px price ink",
            actualGlyphs.inkBounds.height() >= 44
        )
        println(
            "H:MM font=sans-serif-condensed bold size=${plan.fitted.textSizePx}px " +
                "width=${metrics.measuredWidthPx}px regularWidth=${unconverted.measureText(plan.text)}px " +
                "scale=${metrics.horizontalScale} inkHeight=${actualGlyphs.inkBounds.height()}px"
        )
    }

    @Test
    fun colonFormLoadsCondensedFamilyAtEachSampledWeight() {
        val cases = listOf(
            PriceFontWeight.NORMAL to Typeface.NORMAL,
            PriceFontWeight.MEDIUM to Typeface.NORMAL,
            PriceFontWeight.BOLD to Typeface.BOLD
        )
        for ((weight, nativeStyle) in cases) {
            val actual = InlineTimeTextRenderer.typefaceFor(style(weight), InlineTimeForm.COLON)
            assertEquals(
                "H:MM weight=$weight",
                Typeface.create("sans-serif-condensed", nativeStyle),
                actual
            )
        }
    }

    @Test
    fun fullUnitsKeepTheSampledFamily() {
        assertEquals(
            Typeface.create("sans-serif", Typeface.BOLD),
            InlineTimeTextRenderer.typefaceFor(style(), InlineTimeForm.FULL_UNITS)
        )
        assertEquals(
            Typeface.create("sans-serif-condensed", Typeface.BOLD),
            InlineTimeTextRenderer.typefaceFor(style(family = "sans-serif-condensed"), InlineTimeForm.FULL_UNITS)
        )
    }

    private data class RenderedGlyphs(val pixels: IntArray, val inkBounds: Rect)

    private fun configuredPaint(family: String, nativeStyle: Int, textSizePx: Float): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(family, nativeStyle)
            textSize = textSizePx
            color = Color.BLACK
            isFakeBoldText = false
        }

    private fun renderGlyphs(paint: TextPaint, text: String): RenderedGlyphs {
        val width = 200
        val height = 100
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        canvas.drawText(text, 10f, 80f, paint)
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        bitmap.recycle()
        var left = width
        var top = height
        var right = -1
        var bottom = -1
        for (y in 0 until height) for (x in 0 until width) {
            if (Color.red(pixels[y * width + x]) < 250) {
                left = minOf(left, x)
                top = minOf(top, y)
                right = maxOf(right, x)
                bottom = maxOf(bottom, y)
            }
        }
        return RenderedGlyphs(pixels, Rect(left, top, right + 1, bottom + 1))
    }

    private fun constrainedHmmPlan(style: PriceVisualStyle) = InlineTextLayoutPolicy.choose(
        fullText = "38时53分",
        alternateText = "38:53",
        preferredSizePx = InlineTextLayoutPolicy.preferredTextSizePx(style, 66f),
        maxWidthPx = 163f,
        maxHeightPx = 66f,
        minReadablePx = 32f
    )

    private fun style(
        weight: PriceFontWeight = PriceFontWeight.BOLD,
        family: String = "sans-serif"
    ) = PriceVisualStyle(
        foregroundArgb = Color.rgb(12, 24, 29),
        backgroundArgb = Color.WHITE,
        backgroundKind = PriceBackgroundKind.SOLID,
        textSizePx = 55f / 0.72f,
        inkHeightPx = 55,
        baselineOffsetPx = 60f,
        fontWeight = weight,
        fontWidth = if (family.contains("condensed")) PriceFontWidth.CONDENSED else PriceFontWidth.NORMAL,
        fontFamily = family,
        confidence = 1f
    )
}
