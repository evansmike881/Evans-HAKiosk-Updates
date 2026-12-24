package com.evans.hakiosk

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.*
import android.util.Size
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.OnLifecycleEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import java.time.*
import java.util.concurrent.Executors

class MotionService : LifecycleService() {
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var provider: ProcessCameraProvider? = null
    private var lastFrame = 0L
    private var detector = MotionDiff(10.0, 2)
    private var bound = false
    private var destroyed = false
    private var clockReceiverRegistered = false
    private val motionOff = Runnable { PanelService.instance?.state("motion", "OFF") }
    private val scheduleChange = Runnable { reconcileSchedule() }
    private val clockChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { reconcileSchedule() }
    }
    override fun onCreate() {
        super.onCreate()
        clockReceiverRegistered = true
        registerReceiver(clockChanges, IntentFilter().apply { addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED) })
        val config = Store(this).config ?: run { stopSelf(); return }
        running = this
        notificationChannel(this, "motion", "Local camera motion")
        if (Build.VERSION.SDK_INT >= 30) startForeground(2, notification(this, "motion", "Local motion analysis · no images saved"), ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA)
        else startForeground(2, notification(this, "motion", "Local motion analysis · no images saved"))
        detector = MotionDiff(config.motionThreshold, config.motionHits, warmupPeriodMs = config.warmupPeriodMs)
        PanelLog.i("Camera exposure warmup: ${config.warmupPeriodMs}ms at startup and after darkness")
        PanelLog.d("MotionService onCreate: cameraEnabled=${config.cameraEnabled} schedule=${config.cameraStart}-${config.cameraEnd}")
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (!destroyed) try { provider = future.get(); reconcileSchedule() }
            catch (e: Exception) { status("error"); PanelLog.i("Fire OS CameraX provider unavailable: ${e.javaClass.simpleName}"); PanelLog.v("  at ${e.stackTrace.joinToString("\n  at ")}"); stopSelf() }
        }, ContextCompat.getMainExecutor(this))
    }
    private fun status(value: String) { PanelService.instance?.state("camera_status", value) }
    fun reconcileSchedule() {
        handler.removeCallbacks(scheduleChange)
        val cfg = Store(this).config ?: run { PanelLog.i("reconcileSchedule: no config"); return }
        if (!cfg.cameraEnabled) { PanelLog.i("reconcileSchedule: camera disabled by config"); stopSelf(); return }
        val start = LocalTime.parse(cfg.cameraStart); val end = LocalTime.parse(cfg.cameraEnd)
        val now = ZonedDateTime.now(); val t = now.toLocalTime()
        val inSchedule = start == end || if (start < end) t >= start && t < end else t >= start || t < end
        PanelLog.i("reconcileSchedule: time=${t}, schedule=${cfg.cameraStart}-${cfg.cameraEnd}, inSchedule=$inSchedule, bound=$bound")
        if (inSchedule && !bound) bindCamera() else if (!inSchedule) {
            provider?.unbindAll(); bound = false; detector.reset(); status("outside schedule")
            PanelService.instance?.state("motion", "OFF"); PanelService.instance?.state("ambient_low", "OFF")
        }
        if (start != end) {
            val next = listOf(start, end).map { time -> now.with(time).let { if (it <= now) it.plusDays(1) else it } }.minOrNull()!!
            getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), boundaryIntent())
        }
    }
    @Suppress("DEPRECATION")
    private fun bindCamera() {
        val p = provider ?: return
        try {
            val analysis = ImageAnalysis.Builder().setTargetResolution(Size(320, 240))
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(worker) { image ->
                try {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastFrame >= 500) {
                        lastFrame = now
                        val plane = image.planes[0]
                        val imgW = image.width
                        val imgH = image.height
                        val grid = ByteArray(40 * 30)
                        val buffer = plane.buffer
                        val rowStride = plane.rowStride
                        val pixelStride = plane.pixelStride
                        if (pixelStride != 1) {
                            android.util.Log.e("Evans-HAKiosk", "Y-plane pixelStride=$pixelStride (expected 1); luma sampling may be inaccurate")
                        }
                        val origin = buffer.position()
                        for (y in 0 until 30) for (x in 0 until 40) {
                            val baseX = x * imgW / 40
                            val baseY = y * imgH / 30
                            val offset = origin + baseY * rowStride + baseX
                            grid[y * 40 + x] = buffer.get(offset)
                        }
                        val result = detector.analyze(grid)
                        handler.post {
                            val panel = PanelService.instance
                            panel?.state("ambient_low", if (result.dark) "ON" else "OFF")
                            if (result.motion) {
                                panel?.state("motion", "ON")
                                val screen = panel?.screen
                                if (screen != null) {
                                    if (!screen.awake) {
                                        screen.wake()
                                    } else {
                                        screen.touch()
                                    }
                                }
                                handler.removeCallbacks(motionOff); handler.postDelayed(motionOff, 3000)
                            }
                        }
                    }
                } catch (e: Exception) { android.util.Log.e("Evans-HAKiosk", "Camera frame rejected: ${e.message}") }
                finally { image.close() }
            }
            p.unbindAll()
            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
            val frontPresent = p.availableCameraInfos.any { it.lensFacing == CameraSelector.DEFAULT_FRONT_CAMERA.lensFacing }
            PanelLog.i("Available cameras: ${p.availableCameraInfos.size}, front camera present: $frontPresent")
            try {
                p.bindToLifecycle(this as LifecycleOwner, cameraSelector, analysis)
                bound = true
                status("running")
                PanelLog.i("Front camera bound to foreground-service lifecycle, 320x240 requested, analysis capped at 2fps; verify screen-off capture on Fire OS")
            PanelLog.d("Camera bind: bound=$bound provider=${provider?.let { "ProcessCameraProvider" }}")
            } catch (e: Exception) {
                val detail = when {
                    !hasCameraPermission() -> "CAMERA permission not granted"
                    !frontPresent -> "No front camera available on this device"
                    else -> "${e.javaClass.simpleName}: ${e.message}"
                }
                status("error")
                PanelLog.i("Camera bind failed: $detail; cameras found: ${p.availableCameraInfos.size}")
                PanelLog.v("  at ${e.stackTrace.joinToString("\n  at ")}")
                stopSelf()
            }
        } catch (e: Exception) { status("error"); PanelLog.i("Camera bind failed: ${e.javaClass.simpleName}; check permission/front camera"); stopSelf() }
    }

    private fun hasCameraPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    override fun onDestroy() {
        PanelLog.d("MotionService onDestroy: bound=$bound")
        if (running === this) running = null
        destroyed = true; provider?.unbindAll(); handler.removeCallbacksAndMessages(null)
        getSystemService(AlarmManager::class.java).cancel(boundaryIntent())
        worker.shutdown()
        if (clockReceiverRegistered) { unregisterReceiver(clockChanges); clockReceiverRegistered = false }
        activeConfig = null
        PanelService.instance?.apply { state("motion", "OFF"); state("ambient_low", "OFF"); state("camera_status", "stopped") }
        super.onDestroy()
    }
    companion object {
        var running: MotionService? = null; private set
        private var activeConfig: Config? = null
        fun stopCamera(context: Context) { running?.let { context.stopService(Intent(context, MotionService::class.java)); PanelLog.i("MotionService camera paused for QR scan") } }
        fun startCamera(context: Context) {
            val cfg = Store(context.applicationContext).config ?: return
            if (!cfg.cameraEnabled) return
            try { context.startForegroundService(Intent(context, MotionService::class.java)) }
            catch (_: Exception) { PanelLog.i("MotionService restart deferred (foreground start required)") }
        }
        fun sync(activity: MainActivity) {
            val cfg = Store(activity).config ?: return
            if (cfg.cameraEnabled && running != null && cfg == activeConfig) return
            activity.stopService(Intent(activity, MotionService::class.java))
            if (!cfg.cameraEnabled) return
            KioskPolicy(activity).grantCamera()
            if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(arrayOf(Manifest.permission.CAMERA), 20); return
            }
            try { activeConfig = cfg; activity.startForegroundService(Intent(activity, MotionService::class.java)) }
            catch (e: Exception) { PanelLog.i("Camera FGS rejected (must start while foreground): ${e.javaClass.simpleName}"); PanelService.instance?.state("camera_status", "foreground start required") }
        }
    }
    private fun boundaryIntent() = PendingIntent.getBroadcast(this, 42, Intent(this, MotionBoundaryReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

class MotionBoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { MotionService.running?.reconcileSchedule() }
}
