package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Test

class MotionDiffTest {
    private fun frame(value: Int) = ByteArray(1200) { value.toByte() }
    @Test fun firstFrameIsBaselineAndStillFramesDoNotTrigger() {
        val d = MotionDiff(10.0, 2, warmupPeriodMs = 0)
        repeat(5) { assertFalse(d.analyze(frame(100)).motion) }
    }
    @Test fun consecutiveHitsRequiredAndInterruptedSequenceResets() {
        val d = MotionDiff(10.0, 2, warmupPeriodMs = 0)
        d.analyze(frame(50)); assertFalse(d.analyze(frame(80)).motion)
        assertFalse(d.analyze(frame(80)).motion)
        assertFalse(d.analyze(frame(120)).motion)
        assertTrue(d.analyze(frame(80)).motion)
        assertFalse(d.analyze(frame(80)).motion)
    }
    @Test fun unsignedLumaAndThresholdBoundary() {
        val d = MotionDiff(10.0, 1, warmupPeriodMs = 0)
        d.analyze(frame(200)); val r = d.analyze(frame(210))
        assertTrue(r.motion); assertFalse(r.dark); assertEquals(10.0, r.difference, 0.001)
    }
    @Test fun darknessIsExplicitAndSuppressesMotion() {
        val d = MotionDiff(1.0, 1, warmupPeriodMs = 0)
        d.analyze(frame(100)); val r = d.analyze(frame(2))
        assertTrue(r.dark); assertFalse(r.motion)
    }
    @Test fun resetAndFrameSizeChangeRequireNewBaseline() {
        val d = MotionDiff(10.0, 1, warmupPeriodMs = 0)
        d.analyze(frame(50)); d.reset()
        assertFalse(d.analyze(frame(150)).motion)
        assertFalse(d.analyze(ByteArray(6) { 100 }).motion)
    }
    @Test fun startupWarmupSuppressesExposureThenDetectsMotion() {
        var now = 0L
        val d = MotionDiff(10.0, 2, warmupPeriodMs = 5000, clock = { now })
        repeat(10) { index ->
            now = index * 500L
            assertFalse(d.analyze(frame(if (index % 2 == 0) 50 else 150)).motion)
        }
        now = 5000; assertFalse(d.analyze(frame(50)).motion)
        now = 5500; assertTrue(d.analyze(frame(150)).motion)
    }
    @Test fun lightRecoveryAndResetRestartWarmup() {
        var now = 0L
        val d = MotionDiff(10.0, 1, warmupPeriodMs = 1000, clock = { now })
        d.analyze(frame(80)); now = 500; d.analyze(frame(80))
        now = 2000; assertTrue(d.analyze(frame(140)).motion)
        now = 2500; assertTrue(d.analyze(frame(2)).dark)
        now = 5000; assertFalse(d.analyze(frame(150)).motion)
        now = 5500; assertFalse(d.analyze(frame(60)).motion)
        now = 7000; assertTrue(d.analyze(frame(150)).motion)
        d.reset(); now = 10000; assertFalse(d.analyze(frame(60)).motion)
        now = 10500; assertFalse(d.analyze(frame(150)).motion)
    }
    @Test fun sparseFramesStillNeedExposureBaselineFrames() {
        var now = 0L
        val d = MotionDiff(10.0, 1, warmupPeriodMs = 1000, clock = { now })
        assertFalse(d.analyze(frame(60)).motion)
        now = 5000; assertFalse(d.analyze(frame(150)).motion)
        now = 6000; assertTrue(d.analyze(frame(60)).motion)
    }
}
