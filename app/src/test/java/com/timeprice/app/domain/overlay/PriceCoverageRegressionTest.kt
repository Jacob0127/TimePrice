package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.UserSettings
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.AmountBoundsResolver
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.OcrLine
import com.timeprice.app.domain.parser.PriceDebouncer
import com.timeprice.app.domain.parser.PriceOutcome
import com.timeprice.app.domain.parser.PriceOutcomeType
import com.timeprice.app.domain.parser.SymbolBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression coverage for opaque price replacement and independent semantic confirmation. */
class PriceCoverageRegressionTest {
    @Test fun coverContainsWholePriceWithPaddingAndStaysOnScreen() {
        val price = Bounds(141, 247, 653, 326)
        val cover = CoverLayout.bounds(price, 800, 1280, 3, 3)!!
        assertEquals(Bounds(138, 244, 656, 329), cover)
        assertTrue(cover.left < price.left && cover.top < price.top)
        assertTrue(cover.right > price.right && cover.bottom > price.bottom)
        assertTrue(cover.intersectionArea(price) == price.width.toLong() * price.height)
    }

    @Test fun coverAtScreenEdgeIsClippedNotShiftedAway() {
        val price = Bounds(0, 0, 120, 50)
        val cover = CoverLayout.bounds(price, 800, 1280, 8, 8)!!
        assertEquals(Bounds(0, 0, 128, 58), cover)
        assertNull(CoverLayout.bounds(Bounds(0, 0, 0, 0), 800, 1280, 3, 3))
        assertNull(CoverLayout.bounds(price, 0, 1280, 3, 3))
    }

    @Test fun opaqueModeUsesFullSolidBackgroundNotJustTextBounds() {
        val source = java.io.File("src/main/java/com/timeprice/app/service/OverlayController.kt").readText()
        assertTrue(source.contains("label.layoutParams = FrameLayout.LayoutParams(MATCH, MATCH)"))
        assertTrue(source.contains("setColor(Color.rgb(23, 49, 43))"))
        assertTrue(source.contains("params.alpha = 1f"))
        assertTrue(source.contains("fitTextSize(activeText, maxTextPx"))
        assertTrue(source.contains("setCoverMode(enabled: Boolean)"))
        assertTrue(source.contains("showSideLabel(anchor)"))
    }

    @Test fun opaqueCoverIsNotShownWhenOptionalReaderIsUnavailable() {
        val source = java.io.File("src/main/java/com/timeprice/app/service/OverlayController.kt").readText()
        assertTrue(source.contains("if (opaqueCover) showOpaqueLabel(anchor) else showSideLabel(anchor)"))
        assertTrue(source.contains("if (phase == Phase.PRICE && windowAttached && !expanded) render()"))
        val service = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        assertTrue(service.contains("val hasExposedPrice = accessible != null && accessible.blocks.isNotEmpty()"))
        assertTrue(service.contains("overlay.setCoverMode(preferInPlace && (hasExposedPrice || keepAllocatedCover))"))
        assertTrue(service.contains("if (accessible != null && !hasExposedPrice)"))
    }

    @Test fun protectedFrameChecksComeBeforeAccessibilityPriceProcessing() {
        val service = java.io.File("src/main/java/com/timeprice/app/service/ScreenCaptureService.kt").readText()
        val protection = service.indexOf("val protection = protectedFrameDetector.observe(samples)")
        val reader = service.indexOf("val accessible = PriceAccessibilityReader.snapshot()")
        assertTrue(protection > 0 && reader > protection)
    }

    @Test fun optionalReaderSkipsEditablePasswordAndWebViewNodes() {
        val source = java.io.File("src/main/java/com/timeprice/app/recognition/PriceAccessibilityReader.kt").readText()
        assertTrue(source.contains("node.isEditable"))
        assertTrue(source.contains("node.isPassword"))
        assertTrue(source.contains("EditText"))
        assertTrue(source.contains("WebView"))
        assertTrue(source.contains("packageName == applicationContext.packageName"))
    }

    @Test fun optionalReaderRequiresSeparateAccessibilityEnable() {
        val manifest = java.io.File("src/main/AndroidManifest.xml").readText()
        val xml = java.io.File("src/main/res/xml/timeprice_price_accessibility.xml").readText()
        assertTrue(manifest.contains("android.permission.BIND_ACCESSIBILITY_SERVICE"))
        assertTrue(manifest.contains(".recognition.PriceAccessibilityReader"))
        assertFalse(manifest.contains("uses-permission android:name=\"android.permission.BIND_ACCESSIBILITY_SERVICE\""))
        assertTrue(xml.contains("android:canRetrieveWindowContent=\"true\""))
        assertFalse(xml.contains("flagRequestTouchExplorationMode"))
    }

    @Test fun sameAccessibilitySnapshotAloneCannotConfirmNewPrice() {
        val outcome = PriceOutcome(PriceOutcomeType.PRICE, price = 680.0, priceBounds = Bounds(141, 247, 653, 326))
        val d = PriceDebouncer()
        val first = d.submit(outcome, "fixture|1000|2048")
        assertNull(first.committed)
        assertTrue(first.pendingConfirmation)
        val same = d.submit(outcome, "fixture|1000|2048")
        assertNull(same.committed)
        assertFalse(same.pendingConfirmation)
        val changedView = d.submit(outcome, "fixture|1200|2048")
        assertEquals(680.0, changedView.committed?.price ?: 0.0, 0.0)
        // A repeat of the already committed static tree is not another change.
        assertNull(d.submit(outcome, "fixture|1200|2048").committed)
    }

    @Test fun priceReplacementStillRequiresTwoDifferentValuesInSequence() {
        val d = PriceDebouncer()
        val p680 = PriceOutcome(PriceOutcomeType.PRICE, price = 680.0, priceBounds = Bounds(141, 247, 653, 326))
        val p100 = PriceOutcome(PriceOutcomeType.PRICE, price = 100.0, priceBounds = Bounds(463, 247, 654, 326))
        // Existing OCR debounce: two successive identical observations.
        assertNull(d.submit(p680).committed)
        assertEquals(680.0, d.submit(p680).committed?.price ?: 0.0, 0.0)
        assertNull(d.submit(p100).committed)
        assertNull(d.submit(p680).committed)
        assertNull(d.submit(p100).committed)
        assertEquals(100.0, d.submit(p100).committed?.price ?: 0.0, 0.0)
    }

    @Test fun anchorAfterMovingToNewPriceIsMovedNotRetainedAtOldPlace() {
        val old = ConfirmedPriceView(680.0, Bounds(141, 247, 653, 326), Bounds(141, 247, 653, 326), 800, 1280)
        val new = Bounds(463, 247, 654, 326)
        val blocks = listOf(OcrBlock("到手价：¥100", new))
        assertNull(LivePricePolicy.locateAnchor(old, blocks))
        // A different amount in the same price band invalidates the old cover.
        assertTrue(LivePricePolicy.isNearAnchor(old.frameAnchor, new))
        assertFalse(LivePricePolicy.isNearAnchor(old.frameAnchor, Bounds(463, 1000, 654, 1080)))
    }

    @Test fun compactLabelStillHasReadableFallbackWhenNoAccessibility() {
        val price = Bounds(141, 247, 653, 326)
        val label = FloatingLabelLayout.place(price, 220, 44, 800, 1280, 7, 5, 24)
        assertNotNull(label)
        val rect = Bounds(label!!.x, label.y, label.x + 220, label.y + 44)
        assertEquals(0L, rect.intersectionArea(price))
    }

    @Test fun accessibilityReusesMeasuredAmountOnlyForSameWidthPrice() {
        val previous = ConfirmedPriceView(
            price = 100.0,
            frameAnchor = Bounds(462, 248, 629, 319),
            screenAnchor = Bounds(462, 248, 629, 319),
            frameWidth = 800,
            frameHeight = 1280
        )
        val node = Bounds(173, 248, 629, 319)
        assertTrue(LivePricePolicy.canReuseAmountAnchor(previous, 680.0, node))
        assertTrue(LivePricePolicy.canReuseAmountAnchor(previous, 199.0, node))
        // ¥100 -> ¥1000 has a different number of digits and needs re-measurement.
        assertFalse(LivePricePolicy.canReuseAmountAnchor(previous, 1000.0, node))
        // A different row/node is not the amount previously measured.
        assertFalse(LivePricePolicy.canReuseAmountAnchor(previous, 680.0, Bounds(173, 500, 629, 571)))
    }

    @Test fun amountOnlyBoundsLeaveThePriceLabelUntouched() {
        // Mirrors the 800x1280 fixture: OCR line is centered in the price card;
        // 到手价： is left of the amount and must stay visible.
        val lineBounds = Bounds(171, 247, 628, 326)
        val symbols = listOf(
            SymbolBox("到", Bounds(171, 247, 222, 326)),
            SymbolBox("手", Bounds(222, 247, 273, 326)),
            SymbolBox("价", Bounds(273, 247, 324, 326)),
            SymbolBox("：", Bounds(324, 247, 351, 326)),
            SymbolBox("¥", Bounds(463, 247, 517, 326)),
            SymbolBox("6", Bounds(517, 247, 556, 326)),
            SymbolBox("8", Bounds(556, 247, 592, 326)),
            SymbolBox("0", Bounds(592, 247, 628, 326))
        )
        val line = OcrLine("到手价：¥680", lineBounds, symbols)
        val outcome = PriceOutcome(PriceOutcomeType.PRICE, price = 680.0, rawText = "到手价：¥680", priceBounds = lineBounds)
        val amount = AmountBoundsResolver.resolve(line, outcome)!!
        assertEquals(Bounds(463, 247, 628, 326), amount)
        assertTrue(amount.left > 351) // label ends before the amount
        assertEquals(lineBounds.top, amount.top)
        assertEquals(lineBounds.bottom, amount.bottom)
        val cover = CoverLayout.bounds(amount, 800, 1280, 3, 3)!!
        assertTrue(cover.left >= 460 && cover.right >= 631)
        assertTrue(cover.intersectionArea(Bounds(171, 247, 351, 326)) == 0L)
    }

    @Test fun amountOnlyBoundsForSuffixedPriceAndMissingSymbolsFallback() {
        val lineBounds = Bounds(120, 240, 420, 310)
        val symbols = listOf(
            SymbolBox("价格", Bounds(120, 240, 175, 310)),
            SymbolBox("：", Bounds(175, 240, 195, 310)),
            SymbolBox("199", Bounds(205, 240, 330, 310)),
            SymbolBox("元", Bounds(330, 240, 390, 310))
        )
        val line = OcrLine("价格：199元", lineBounds, symbols)
        val outcome = PriceOutcome(PriceOutcomeType.PRICE, price = 199.0, rawText = "价格：199元", priceBounds = lineBounds)
        val amount = AmountBoundsResolver.resolve(line, outcome)!!
        assertEquals(Bounds(205, 240, 390, 310), amount)
        val noSymbols = line.copy(symbols = emptyList())
        assertNull(AmountBoundsResolver.resolve(noSymbols, outcome))
        assertNull(AmountBoundsResolver.resolve(line, outcome.copy(price = 888.0)))
    }

    @Test fun amountBoundsUseTheNumberValueNotLabelPrefix() {
        val lineBounds = Bounds(173, 248, 629, 319)
        val symbols = listOf(
            SymbolBox("到", Bounds(173, 248, 272, 319)),
            SymbolBox("手", Bounds(272, 248, 344, 319)),
            SymbolBox("价", Bounds(344, 248, 403, 319)),
            SymbolBox(":", Bounds(403, 248, 462, 319)),
            SymbolBox("¥", Bounds(462, 248, 521, 319)),
            SymbolBox("1", Bounds(521, 248, 561, 319)),
            SymbolBox("0", Bounds(561, 248, 600, 319)),
            SymbolBox("0", Bounds(600, 248, 629, 319))
        )
        val line = OcrLine("到手价:¥100", lineBounds, symbols)
        val outcome = PriceOutcome(PriceOutcomeType.PRICE, price = 100.0, rawText = "到手价:¥100", priceBounds = lineBounds)
        val amount = AmountBoundsResolver.resolve(line, outcome)!!
        assertEquals(Bounds(462, 248, 629, 319), amount)
        assertTrue(amount.intersectionArea(Bounds(173, 248, 462, 319)) == 0L)
    }

    @Test fun amountOnlyGeometryKeepsWholeAmountInsideSolidCover() {
        val amount = Bounds(463, 247, 628, 326)
        val cover = CoverLayout.bounds(amount, 800, 1280, 3, 3)!!
        assertEquals(amount, Bounds(cover.left + 3, cover.top + 3, cover.right - 3, cover.bottom - 3))
        assertTrue(cover.width < 200)
        assertTrue(cover.height == amount.height + 6)
    }

    @Test fun serviceAndPricePanelExposeOptionalPermissionWithoutForcingIt() {
        val screen = java.io.File("src/main/java/com/timeprice/app/ui/screens/SettingsAndServiceScreens.kt").readText()
        assertTrue(screen.contains("onOpenPriceReadSettings"))
        assertTrue(screen.contains("service_price_read"))
        assertTrue(screen.contains("未开启时，自动识别仍可用"))
        val activity = java.io.File("src/main/java/com/timeprice/app/MainActivity.kt").readText()
        assertTrue(activity.contains("viewModel::openPriceAccessSettings"))
        val vm = java.io.File("src/main/java/com/timeprice/app/ui/MainViewModel.kt").readText()
        assertTrue(vm.contains("Settings.ACTION_ACCESSIBILITY_SETTINGS"))
    }
}

