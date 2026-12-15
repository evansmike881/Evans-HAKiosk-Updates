package com.evans.hakiosk

import android.os.*
import java.time.Instant

class ScreenController(private val service: PanelService) {
    private val handler = Handler(Looper.getMainLooper())
    private val timing = IdleTiming()
    val state get() = timing.state
    val awake get() = state == "on"
    val displayOff get() = state == "off"
    private var wakeLock: PowerManager.WakeLock? = null
    private var initialized = false
    private val config get() = service.config
    private val idle = Runnable {
        if (MainActivity.current?.let { it.editingSettings || it.pinVisible } == true || service.keepPopupAwake()) scheduleIdle()
        else if (awake) dim() else if (state == "dim") turnOff()
    }
    var lastTouch = ""; private set
    val shouldSuspendTimers get() = displayOff
    fun attach(activity: MainActivity) {
        if (!initialized) { dim(); return }
        if (awake) activity.showAwake() else activity.showSleeping(displayOff)
        if (shouldSuspendTimers) activity.pauseAfterLongOff()
    }
    fun touch() {
        lastTouch = Instant.now().toString(); service.state("last_touch", lastTouch)
        service.onTouch(); wake()
    }
    fun wake() {
        val wasAwake = awake
        initialized = true
        timing.wake(SystemClock.elapsedRealtime(), config.dimAfterSeconds)
        if (!wasAwake || !service.getSystemService(PowerManager::class.java).isInteractive) {
            @Suppress("DEPRECATION")
            releaseWakeLock()
            val lock = service.getSystemService(PowerManager::class.java).newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "Evans-HAKiosk:wake")
            wakeLock = lock
            try { lock.acquire(3000) } catch (e: Exception) { PanelLog.i("Wake lock rejected by Fire OS: ${e.javaClass.simpleName}") }
            PanelLog.i("Screen wake: restoring brightness and live HA document; no reload")
        }
        MainActivity.current?.let { it.showAwake(); if (!it.isForeground) service.openPanel() } ?: service.openPanel()
        publish(); postDeadline()
    }
    private fun dim() {
        releaseWakeLock()
        timing.dim(SystemClock.elapsedRealtime(), config.idleMode == "off", config.offAfterSeconds)
        MainActivity.current?.showSleeping(false); publish(); postDeadline()
        PanelLog.i("Screen dim; brightness=${config.dimBrightness}; automatic off after=${if (config.idleMode == "off") config.offAfterSeconds else 0}s")
    }
    /** Explicit OFF still requests real off in off mode; zero only disables automatic off. */
    fun sleep() {
        if (MainActivity.current?.let { it.editingSettings || it.pinVisible } == true) { scheduleIdle(); return }
        if (config.idleMode == "off") turnOff() else dim()
    }
    private fun turnOff() {
        val policy = KioskPolicy(service)
        if (policy.active) try {
            policy.dpm.lockNow(); physicalOff()
            PanelLog.i("Display lockNow requested; no persistent CPU/Wi-Fi lock; WebView paused")
            return
        } catch (e: Exception) { PanelLog.i("lockNow failed; dim fallback (${e.javaClass.simpleName})") }
        else PanelLog.i("Off mode needs device admin; staying dim")
        timing.dim(SystemClock.elapsedRealtime(), false, 0)
        MainActivity.current?.showSleeping(false); publish(); postDeadline()
    }
    private fun publish() { service.state("screen", if (awake) "ON" else "OFF"); service.state("screen_state", state) }
    private fun postDeadline() {
        handler.removeCallbacks(idle)
        if (timing.deadline > 0) handler.postDelayed(idle, (timing.deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1))
    }
    /** Restart from now without waking, loading a URL, or changing the current phase. */
    fun scheduleIdle() {
        timing.restart(SystemClock.elapsedRealtime(), config.dimAfterSeconds, config.idleMode == "off", config.offAfterSeconds)
        if (state == "dim") MainActivity.current?.showSleeping(false)
        postDeadline()
    }
    fun physicalOff() {
        initialized = true; handler.removeCallbacks(idle)
        releaseWakeLock(); timing.off()
        MainActivity.current?.let { it.showSleeping(true); it.pauseAfterLongOff() }; publish()
    }
    private fun releaseWakeLock() { wakeLock?.let { if (it.isHeld) it.release() }; wakeLock = null }
    fun close() { handler.removeCallbacksAndMessages(null); releaseWakeLock() }
}
