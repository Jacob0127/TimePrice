package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.parser.Bounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceVisualStyleTest {
    private data class Canvas(val width: Int, val height: Int, val pixels: IntArray)

    private fun canvas(width: Int, height: Int, background: (Int, Int) -> Int): Canvas =
        Canvas(width, height, IntArray(width * height) { index -> background(index % width, index / width) })

    private fun Canvas.drawDigitRow(token: Bounds, foreground: Int, stroke: Int) {
        val glyphWidth = 24
        val gap = 14
        val startX = token.left + 10
        val top = token.top + 10
        val bottom = token.bottom - 10
        for (g in 0 until 4) {
            val gl = startX + g * (glyphWidth + gap)
            val gr = gl + glyphWidth - 1
            for (y in top until bottom) for (x in gl..gr) {
                if (x < gl + stroke || x > gr - stroke || y < top + stroke || y > bottom - 1 - stroke) {
                    pixels[y * width + x] = foreground
                }
            }
        }
    }

    private fun region(c: Canvas): PricePixelRegion = PricePixelRegion(c.width, c.height, c.pixels)

    /** Mirrors the independent probe's rectangular digit fixture. */
    private fun probeGlyphCanvas(background: Int, foreground: Int, stroke: Int, cellWidth: Int = 28, gap: Int = 8): Canvas {
        val c = canvas(240, 100) { _, _ -> background }
        fun fill(l: Int, t: Int, r: Int, b: Int, color: Int) {
            for (y in t until b) for (x in l until r) c.pixels[y * c.width + x] = color
        }
        fun glyph(x: Int, y: Int, w: Int, h: Int) {
            fill(x, y, x + w, y + stroke, foreground)
            fill(x, y + h - stroke, x + w, y + h, foreground)
            fill(x, y, x + stroke, y + h, foreground)
            fill(x + w - stroke, y, x + w, y + h, foreground)
            fill(x, y + h / 2 - stroke / 2, x + w, y + h / 2 + (stroke + 1) / 2, foreground)
        }
        for (i in 0 until 4) glyph(24 + i * (cellWidth + gap), 28, cellWidth, 38)
        return c
    }

    @Test fun lightBackgroundDarkBoldTextProducesMatchingColorsSizeBaselineAndWeight() {
        val token = Bounds(30, 20, 190, 96)
        val canvas = canvas(220, 120) { _, _ -> argb(250, 252, 253) }
        canvas.drawDigitRow(token, argb(12, 24, 29), stroke = 4)
        val style = PriceVisualStyleAnalyzer.analyze(region(canvas), token, "¥680")
        assertEquals(PriceBackgroundKind.SOLID, style.backgroundKind)
        assertFalse(style.isDegraded)
        assertEquals(PriceFontWeight.BOLD, style.fontWeight)
        assertEquals(56, style.inkHeightPx)
        assertEquals(66f, style.baselineOffsetPx, 1f)
        assertEquals(56f / 0.72f, style.textSizePx, 0.5f)
        assertTrue(colorChannel(style.foregroundArgb, 16) < 35)
        assertTrue(colorChannel(style.backgroundArgb, 16) > 235)
        assertEquals("sans-serif", style.fontFamily)
        assertTrue(style.confidence >= 0.5f)
    }

    @Test fun darkBackgroundLightTextIsExtractedWithoutFixedBlackOrBoldCapsule() {
        val token = Bounds(30, 20, 190, 96)
        val canvas = canvas(220, 120) { _, _ -> argb(20, 35, 55) }
        canvas.drawDigitRow(token, argb(245, 238, 220), stroke = 1)
        val style = PriceVisualStyleAnalyzer.analyze(region(canvas), token, "¥680")
        assertFalse(style.isDegraded)
        assertEquals(PriceBackgroundKind.SOLID, style.backgroundKind)
        assertTrue(colorChannel(style.foregroundArgb, 16) > 220)
        assertTrue(colorChannel(style.backgroundArgb, 16) < 70)
        assertEquals(PriceFontWeight.NORMAL, style.fontWeight)
    }

    @Test fun mediumStrokeSelectsMediumAndGradientKeepsBothEdgeColors() {
        val token = Bounds(40, 30, 200, 106)
        val medium = canvas(240, 130) { _, _ -> argb(248, 248, 248) }
        medium.drawDigitRow(token, argb(25, 25, 25), stroke = 2)
        val mediumStyle = PriceVisualStyleAnalyzer.analyze(region(medium), token, "¥680")
        assertEquals(PriceFontWeight.MEDIUM, mediumStyle.fontWeight)

        val gradient = canvas(240, 130) { x, _ ->
            val t = x / 239f
            argb((28 + 92 * t).toInt(), (48 - 4 * t).toInt(), (88 + 55 * t).toInt())
        }
        gradient.drawDigitRow(token, argb(250, 248, 240), stroke = 2)
        val gradientStyle = PriceVisualStyleAnalyzer.analyze(region(gradient), token, "¥680")
        assertEquals(PriceBackgroundKind.GRADIENT, gradientStyle.backgroundKind)
        assertNotNull(gradientStyle.backgroundEndArgb)
        assertFalse(gradientStyle.isDegraded)
        val start = gradientStyle.backgroundArgb
        val end = gradientStyle.backgroundEndArgb!!
        assertTrue(kotlin.math.abs(colorChannel(start, 16) - colorChannel(end, 16)) > 20)
    }

    @Test fun lowContrastFallsBackToOpaqueAdaptiveBlockWithReadableContrast() {
        val token = Bounds(30, 20, 190, 96)
        val canvas = canvas(220, 120) { _, _ -> argb(210, 210, 210) }
        canvas.drawDigitRow(token, argb(170, 170, 170), stroke = 3)
        val style = PriceVisualStyleAnalyzer.analyze(region(canvas), token, "¥680")
        assertEquals(PriceBackgroundKind.ADAPTIVE_FALLBACK, style.backgroundKind)
        assertTrue(style.isDegraded)
        assertTrue(style.fallbackReason!!.contains("对比") || style.fallbackReason!!.contains("置信"))
        assertTrue(PriceVisualStyleAnalyzer.contrastRatioArgb(style.foregroundArgb, style.backgroundArgb) >= 4.5)
        assertEquals(0xFF, (style.backgroundArgb ushr 24) and 0xFF)
        assertEquals(0xFF, (style.foregroundArgb ushr 24) and 0xFF)
    }

    @Test fun quantizedLowContrastBoundaryStillReachesFourPointFive() {
        val token = Bounds(20, 20, 180, 70)
        val canvas = probeGlyphCanvas(argb(119, 119, 119), argb(128, 128, 128), stroke = 2)
        val style = PriceVisualStyleAnalyzer.analyze(region(canvas), token, "¥100")
        assertTrue(style.isDegraded)
        assertTrue(PriceVisualStyleAnalyzer.contrastRatioArgb(style.foregroundArgb, style.backgroundArgb) >= 4.5)
        assertEquals(argb(119, 119, 119), style.backgroundArgb)
        for (gray in 80..190 step 5) {
            val shifted = (gray + 9).coerceAtMost(255)
            val probe = probeGlyphCanvas(argb(gray, gray, gray), argb(shifted, shifted, shifted), 2)
            val result = PriceVisualStyleAnalyzer.analyze(region(probe), token, "¥100")
            if (result.isDegraded) {
                assertTrue("gray=$gray fg=${result.foregroundArgb} bg=${result.backgroundArgb}",
                    PriceVisualStyleAnalyzer.contrastRatioArgb(result.foregroundArgb, result.backgroundArgb) >= 4.5)
            }
        }
    }

    @Test fun commonBrightRedPriceKeepsItsStyleInsteadOfDegrading() {
        val token = Bounds(20, 20, 180, 70)
        val canvas = probeGlyphCanvas(argb(255, 255, 255), argb(255, 80, 0), stroke = 2)
        val style = PriceVisualStyleAnalyzer.analyze(region(canvas), token, "¥100")
        val dr = colorChannel(style.foregroundArgb, 16) - 255.0
        val dg = colorChannel(style.foregroundArgb, 8) - 80.0
        val db = colorChannel(style.foregroundArgb, 0).toDouble()
        val distance = kotlin.math.sqrt(dr * dr + dg * dg + db * db)
        assertFalse("bright red degraded: $style distance=$distance", style.isDegraded)
        assertTrue(distance < 45.0)
    }

    @Test fun complexPhotoBackgroundDegradesSafelyAndStillRecordsReason() {
        val token = Bounds(30, 20, 190, 96)
        var seed = 0x1234567
        val canvas = canvas(220, 120) { _, _ ->
            seed = seed * 1103515245 + 12345
            val r = (seed ushr 16) and 0xFF
            val g = (seed ushr 8) and 0xFF
            val b = seed and 0xFF
            argb(r, g, b)
        }
        canvas.drawDigitRow(token, argb(255, 255, 255), stroke = 3)
        val style = PriceVisualStyleAnalyzer.analyze(region(canvas), token, "¥680")
        assertTrue(style.isDegraded)
        assertNotNull(style.fallbackReason)
        assertTrue(style.backgroundKind == PriceBackgroundKind.ADAPTIVE_FALLBACK)
        assertTrue(PriceVisualStyleAnalyzer.contrastRatioArgb(style.foregroundArgb, style.backgroundArgb) >= 4.5)
    }

    @Test fun missingOrTinyPixelsAlwaysReturnOpaqueAdaptiveFallback() {
        val style = PriceVisualStyleAnalyzer.analyze(
            PricePixelRegion(8, 8, IntArray(64) { argb(255, 255, 255) }),
            Bounds(1, 1, 3, 3), "¥1"
        )
        assertTrue(style.isDegraded)
        assertTrue(style.fallbackReason!!.contains("小"))
        assertEquals(0xFF, (style.backgroundArgb ushr 24) and 0xFF)
    }

    @Test fun compactInlineFormatterAndFitterKeepCompleteTextInsideToken() {
        assertEquals("48分", CompactWorkTimeFormatter.inlineDuration(48))
        assertEquals("9时58分", CompactWorkTimeFormatter.inlineDuration(9 * 60 + 58))
        assertEquals("38时53分", CompactWorkTimeFormatter.inlineDuration(38 * 60 + 53))
        assertEquals("10时", CompactWorkTimeFormatter.inlineDuration(600))
        assertEquals("不足1分", CompactWorkTimeFormatter.inlineDuration(0))
        assertEquals("1.25天", CompactWorkTimeFormatter.inlineWorkDays(1.25))

        val fit = InlinePriceTextFitter.fit("38时53分", 56f, maxWidthPx = 167f, maxHeightPx = 79f)
        assertTrue(fit.textSizePx >= 12f)
        assertTrue(fit.horizontalScale in 0.72f..1f)
        val estimatedWidth = InlinePriceTextFitter.widthUnits("38时53分") * fit.textSizePx * fit.horizontalScale
        assertTrue(estimatedWidth <= 167.5f)
        val narrow = InlinePriceTextFitter.fit("38时53分", 56f, maxWidthPx = 120f, maxHeightPx = 79f)
        assertTrue(narrow.textSizePx >= 12f)
        assertTrue(narrow.horizontalScale in 0.72f..1f)

        val extreme = InlinePriceTextFitter.fit("38时53分", 40f, maxWidthPx = 20f, maxHeightPx = 30f, minReadablePx = 12f)
        assertTrue(extreme.textSizePx >= 12f)
        val extremeWidth = InlinePriceTextFitter.widthUnits("38时53分") * extreme.textSizePx * extreme.horizontalScale
        assertTrue("extreme width=$extremeWidth fit=$extreme", extremeWidth <= 20.01f)
        for (maxWidth in floatArrayOf(1f, 5f, 10f, 20f, 40f, 80f, 167f)) {
            val fit = InlinePriceTextFitter.fit("38时53分", 40f, maxWidthPx = maxWidth, maxHeightPx = 30f, minReadablePx = 12f)
            val estimated = InlinePriceTextFitter.widthUnits("38时53分") * fit.textSizePx * fit.horizontalScale
            assertTrue("max=$maxWidth estimated=$estimated fit=$fit", estimated <= maxWidth + 0.01f)
            assertTrue(fit.textSizePx >= 12f)
        }
    }

    @Test fun serviceExtractsStyleFromMemoryOnlyAndOverlayUsesItForOpaqueRender() {
        val service = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        val overlay = java.io.File("src/main/java/com/timeprice/app/service/OverlayController.kt").readText()
        val renderer = java.io.File("src/main/java/com/timeprice/app/service/InlineTimeTextRenderer.kt").readText()
        val extractor = java.io.File("src/main/java/com/timeprice/app/recognition/PriceVisualStyleExtractor.kt").readText()
        assertTrue(service.contains("resolveVisualSample("))
        assertTrue(service.contains("currentVisualStyle: PriceVisualStyle? = null"))
        assertTrue(service.contains("overlay.showPrice(price, settings, displayAnchor, visualStyle, rowSpace)"))
        assertTrue(extractor.contains("bitmap.getPixels("))
        assertFalse(extractor.contains("compress("))
        assertFalse(extractor.contains("FileOutputStream"))
        assertTrue(overlay.contains("private fun showStyledOpaqueLabel("))
        assertTrue(overlay.contains("label.setTextColor(style.foregroundArgb)"))
        assertTrue(overlay.contains("PriceBackgroundKind.GRADIENT"))
        assertTrue(overlay.contains("params.alpha = 1f"))
        assertTrue(overlay.contains("InlineTextLayoutPolicy.choose("))
        assertTrue(overlay.contains("targetBaseline"))
        assertTrue(overlay.contains("InlineTimeTextRenderer.apply(label.paint, style, plan, availableWidth)"))
        assertTrue(renderer.contains("style.fontFamily"))
    }

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun colorChannel(argb: Int, shift: Int): Int = (argb ushr shift) and 0xFF
}
