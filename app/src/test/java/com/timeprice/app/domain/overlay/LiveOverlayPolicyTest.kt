package com.timeprice.app.domain.overlay

import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveOverlayPolicyTest {
    @Test fun labelSitsBesidePrice() {
        val price = Bounds(130, 430, 350, 515)
        val p = FloatingLabelLayout.place(price, 210, 46, 800, 1280, 7, 5, 24)!!
        assertEquals(357, p.x)
        val label = Bounds(p.x, p.y, p.x + 210, p.y + 46)
        assertTrue(label.intersectionArea(price) == 0L)
        assertTrue(label.left >= price.right)
        assertEquals(price.centerY.toFloat(), label.centerY.toFloat(), 1f)
    }
    @Test fun nearRightEdgeUsesLeft() {
        val price = Bounds(610, 300, 770, 380)
        val p = FloatingLabelLayout.place(price, 190, 44, 800, 1280, 7, 5, 24)!!
        assertTrue(p.x + 190 <= price.left && p.x >= 5)
    }
    @Test fun longPriceUsesBelow() {
        val price = Bounds(190, 400, 610, 500)
        val p = FloatingLabelLayout.place(price, 250, 46, 800, 1280, 7, 5, 24)!!
        assertTrue(p.y >= price.bottom && p.x >= 5 && p.x + 250 <= 795)
    }
    @Test fun noSafePlaceWontCoverPrice() {
        assertNull(FloatingLabelLayout.place(Bounds(0, 0, 800, 1280), 220, 46, 800, 1280, 7, 5, 24))
    }
    @Test fun bothOrientationsStayOnScreen() {
        for ((w, h) in listOf(800 to 1280, 1280 to 800)) {
            val price = Bounds(50, h - 125, 300, h - 55)
            val p = FloatingLabelLayout.place(price, 200, 46, w, h, 7, 5, 24)!!
            assertTrue(p.x >= 5 && p.x + 200 <= w - 5 && p.y >= 24 && p.y + 46 <= h - 5)
        }
    }
    @Test fun mapsScaledOcrBackToFullScreen() {
        assertEquals(Bounds(160, 320, 480, 416), CaptureCoordinateMapper.toScreen(Bounds(100, 200, 300, 260), 800, 1280, 1280, 2048))
        assertEquals(Bounds(300, 600, 750, 690), CaptureCoordinateMapper.toScreen(Bounds(200, 400, 500, 460), 720, 1280, 1080, 1920))
        assertNull(CaptureCoordinateMapper.toScreen(Bounds(0, 0, 0, 0), 800, 1280, 800, 1280))
    }
    @Test fun pendingReadingKeepsReadableConfirmedLabel() {
        assertEquals(LiveDisplayDecision.KEEP, LiveDisplayTransition.onCandidate(680.0, 699.0, false))
        assertEquals(LiveDisplayDecision.HIDE, LiveDisplayTransition.onCandidate(680.0, 699.0, true))
        assertEquals(LiveDisplayDecision.HIDE, LiveDisplayTransition.onCandidate(null, 680.0, false))
    }
    @Test fun shortAnchorMissKeepsLabelButLeavingHidesIt() {
        assertEquals(LiveDisplayDecision.KEEP, LiveDisplayTransition.onAnchor(false, 0, false, 2400))
        assertEquals(LiveDisplayDecision.KEEP, LiveDisplayTransition.onAnchor(false, 1500, false, 2400))
        assertEquals(LiveDisplayDecision.HIDE, LiveDisplayTransition.onAnchor(false, 2400, false, 2400))
        assertEquals(LiveDisplayDecision.HIDE, LiveDisplayTransition.onAnchor(false, 0, true, 2400))
    }
    @Test fun staleAnchorDoesNotAcceptAnotherPrice() {
        val old = ConfirmedPriceView(680.0, Bounds(120, 420, 350, 500), Bounds(120, 420, 350, 500), 800, 1280)
        assertTrue(LivePricePolicy.isAnchorSupported(old, listOf(OcrBlock("¥680", Bounds(122, 422, 348, 500)))))
        assertTrue(!LivePricePolicy.isAnchorSupported(old, listOf(OcrBlock("¥699", Bounds(122, 422, 348, 500)))))
        assertTrue(!LivePricePolicy.isAnchorSupported(old, emptyList()))
    }
    @Test fun scrollFollowsSameAmountButNotFarAwayOrJitter() {
        val old = ConfirmedPriceView(680.0, Bounds(120, 420, 350, 500), Bounds(120, 420, 350, 500), 800, 1280)
        val moved = Bounds(120, 260, 350, 340)
        val blocks = listOf(OcrBlock("¥680", moved))
        assertEquals(moved, LivePricePolicy.locateAnchor(old, blocks))
        assertEquals(moved, LivePricePolicy.followAnchor(old, moved, blocks))
        assertTrue(!LivePricePolicy.isAnchorSupported(old, listOf(OcrBlock("¥680", Bounds(120, 30, 350, 100)))))
        val jitter = Bounds(123, 423, 352, 501)
        assertEquals(old.frameAnchor, LivePricePolicy.followAnchor(old, jitter, listOf(OcrBlock("¥680", jitter))))
    }
    @Test fun compactFormatIsShortAndClear() {
        assertEquals("不足1分钟", CompactWorkTimeFormatter.duration(0))
        assertEquals("28 分钟", CompactWorkTimeFormatter.duration(28))
        assertEquals("1 小时", CompactWorkTimeFormatter.duration(60))
        assertEquals("9 小时 58 分", CompactWorkTimeFormatter.duration(598))
        assertEquals("1.25 个工作日", CompactWorkTimeFormatter.workDays(1.25))
    }
}

