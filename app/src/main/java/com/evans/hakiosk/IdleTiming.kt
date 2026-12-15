package com.evans.hakiosk

/** Event-driven phases; waking always resets the deadline, including an ON while already on. */
class IdleTiming {
    var state = "dim"; private set
    var deadline = 0L; private set
    fun wake(now: Long, dimSeconds: Int) { state = "on"; deadline = now + dimSeconds * 1000L }
    fun dim(now: Long, offMode: Boolean, offSeconds: Int) {
        state = "dim"; deadline = if (offMode && offSeconds > 0) now + offSeconds * 1000L else 0
    }
    fun off() { state = "off"; deadline = 0 }
    fun restart(now: Long, dimSeconds: Int, offMode: Boolean, offSeconds: Int) {
        when (state) { "on" -> wake(now, dimSeconds); "dim" -> dim(now, offMode, offSeconds) }
    }
}
