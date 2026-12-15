package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Test

class EscapeGestureTest {
    @Test fun bottomLeftRequiresFiveTapsWithinWindow() {
        val g = EscapeGesture()
        repeat(4) { assertFalse(g.tap(10f, 790f, 1200, 800, 48, "bottom-left", it * 500L)) }
        assertTrue(g.tap(10f, 790f, 1200, 800, 48, "bottom-left", 2500))
        assertFalse(g.tap(10f, 790f, 1200, 800, 48, "bottom-left", 2600))
    }
    @Test fun headerTapsDoNotTriggerDefaultAndSlowSequenceResets() {
        val g = EscapeGesture()
        repeat(8) { assertFalse(g.tap(10f, 10f, 1200, 800, 48, "bottom-left", it * 100L)) }
        repeat(4) { assertFalse(g.tap(10f, 790f, 1200, 800, 48, "bottom-left", it * 1000L)) }
        assertFalse(g.tap(10f, 790f, 1200, 800, 48, "bottom-left", 4000))
    }
    @Test fun allCornersAndBoundariesAreHonoured() {
        listOf("top-left" to (10f to 10f), "top-right" to (1190f to 10f), "bottom-left" to (10f to 790f), "bottom-right" to (1190f to 790f)).forEach { (corner, point) ->
            val g = EscapeGesture(); repeat(4) { assertFalse(g.tap(point.first, point.second, 1200, 800, 48, corner, it * 100L)) }
            assertTrue(g.tap(point.first, point.second, 1200, 800, 48, corner, 500))
        }
        val g = EscapeGesture(); repeat(5) { assertFalse(g.tap(48f, 790f, 1200, 800, 48, "bottom-left", it * 100L)) }
    }
}
