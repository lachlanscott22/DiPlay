package com.shilapi.xcertplay

import com.shilapi.xcertplay.airplay.AirPlayContact
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ExternalDisplayBridgeTest {
    private val sent = mutableListOf<List<AirPlayContact>>()

    @Before fun setUp() {
        ExternalDisplayBridge.touchSender = { contacts -> sent += contacts; true }
        ExternalDisplayBridge.releaseAllTouches()
        sent.clear()
    }

    @After fun tearDown() {
        ExternalDisplayBridge.releaseAllTouches()
        ExternalDisplayBridge.clearTargetSize()
    }

    @Test fun tapIsDownThenLift() {
        ExternalDisplayBridge.pointerDown(0, 0.25f, 0.5f)
        ExternalDisplayBridge.pointerUp(0)
        assertEquals(2, sent.size)
        assertTrue(sent[0].single().down)
        assertEquals(false, sent[1].single().down)
        assertEquals(0.25, sent[1].single().x, 1e-6)
    }

    @Test fun pinchLiftsOneFingerThenTheOther() {
        ExternalDisplayBridge.pointerDown(0, 0.4f, 0.5f)
        ExternalDisplayBridge.pointerDown(1, 0.6f, 0.5f)
        sent.clear()
        ExternalDisplayBridge.pointerUp(1)
        assertEquals(listOf(true, false), sent.single().sortedBy { it.id }.map { it.down })
        ExternalDisplayBridge.pointerUp(0)
        assertEquals(listOf(false), sent.last().map { it.down })
    }

    @Test fun moveOfUnknownPointerIsIgnored() {
        ExternalDisplayBridge.pointerMove(3, 0.1f, 0.1f)
        assertTrue(sent.isEmpty())
    }

    @Test fun targetSizeOverridesTheWindowUntilCleared() {
        assertEquals(100 to 50, ExternalDisplayBridge.displaySize(100, 50))
        ExternalDisplayBridge.setTargetSize(800, 400)
        assertEquals(800 to 400, ExternalDisplayBridge.displaySize(100, 50))
        ExternalDisplayBridge.clearTargetSize()
        assertEquals(100 to 50, ExternalDisplayBridge.displaySize(100, 50))
    }
}
