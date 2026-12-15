package com.evans.hakiosk

import kotlin.math.abs

data class MotionResult(val motion: Boolean, val dark: Boolean, val difference: Double)

class MotionDiff(private val threshold: Double, private val consecutive: Int, private val darkLevel: Double = 12.0,
    private val warmupPeriodMs: Long = 5000, private val clock: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private var previous: ByteArray? = null
    private var hits = 0
    private var wasDark = false
    private var warmupStarted = 0L
    private var warmupFrames = 0
    init { require(threshold > 0 && consecutive > 0 && warmupPeriodMs in 0L..30000L) }
    fun reset() { previous = null; hits = 0; wasDark = false; warmupFrames = 0 }
    fun analyze(luma: ByteArray): MotionResult {
        require(luma.isNotEmpty())
        val dark = luma.sumOf { it.toInt() and 255 }.toDouble() / luma.size < darkLevel
        val old = previous
        val now = clock()
        if (old == null || old.size != luma.size || (wasDark && !dark)) {
            warmupStarted = now; warmupFrames = ((warmupPeriodMs + 499) / 500).toInt(); hits = 0
        }
        val diff = if (old != null && old.size == luma.size)
            luma.indices.sumOf { abs((luma[it].toInt() and 255) - (old[it].toInt() and 255)) }.toDouble() / luma.size else 0.0
        previous = luma.copyOf()
        wasDark = dark
        val elapsed = (now - warmupStarted).coerceAtLeast(0)
        val warming = warmupFrames > 0 || elapsed < warmupPeriodMs
        if (warmupFrames > 0) warmupFrames--
        // Suppress initial exposure frames, then ease from twice the threshold to normal.
        val sensitivity = if (warmupPeriodMs == 0L) 1.0 else
            1.0 + (1.0 - (elapsed - warmupPeriodMs).toDouble() / warmupPeriodMs).coerceIn(0.0, 1.0)
        hits = if (!dark && !warming && old != null && old.size == luma.size && diff >= threshold * sensitivity) hits + 1 else 0
        return MotionResult(hits >= consecutive, dark, diff)
    }
}
