package com.timeprice.app.recognition

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnAppVisibilityTest {
    @Test
    fun overlappingOwnActivitiesStayVisibleUntilLastOneStops() {
        // Start from a balanced state even if another test touched the singleton.
        while (OwnAppVisibility.isVisible()) OwnAppVisibility.onActivityStopped()
        assertFalse(OwnAppVisibility.isVisible())
        OwnAppVisibility.onActivityStarted()
        assertTrue(OwnAppVisibility.isVisible())
        OwnAppVisibility.onActivityStarted()
        OwnAppVisibility.onActivityStopped()
        assertTrue("second own activity is still started", OwnAppVisibility.isVisible())
        OwnAppVisibility.onActivityStopped()
        assertFalse("all own activities stopped", OwnAppVisibility.isVisible())
        OwnAppVisibility.onActivityStopped()
        assertFalse("duplicate stop cannot underflow", OwnAppVisibility.isVisible())
    }
}
