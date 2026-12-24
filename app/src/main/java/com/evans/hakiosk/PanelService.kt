package com.evans.hakiosk

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.net.*
import android.os.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

class PanelService : Service() {
        companion object {
        var instance: PanelService? = null; private set
        private var pendingValidation: Pair<Config, (Boolean) -> Unit>? = null
        private var validationTimeout: Runnable? = null
        private val validationTimeoutHandler = Handler(Looper.getMainLooper())
        private const val VALIDATION_TIMEOUT_MS = 30_000L
        fun validateConnection(context: Context, config: Config, result: (Boolean) -> Unit) {
            instance?.let { it.mqtt.validate(config, result); return }
            pendingValidation = config to result
            validationTimeoutHandler.removeCallbacksAndMessages(null)
            validationTimeout = Runnable {
                pendingValidation?.let { (cfg, r) ->
                    PanelLog.i("Connection validation timed out after ${VALIDATION_TIMEOUT_MS / 1000}s")
                    pendingValidation = null
                    r(false)
                }
                validationTimeout = null
            }
            validationTimeoutHandler.postDelayed(validationTimeout!!, VALIDATION_TIMEOUT_MS)
            try { context.startForegroundService(Intent(context, PanelService::class.java).setAction("validate")) }
            catch (_: Exception) { pendingValidation = null; validationTimeout = null; result(false) }
        }
        fun validateConnectionSync(context: Context, config: Config): Boolean {
            val latch = java.util.concurrent.CountDownLatch(1)
            var result = false
            validateConnection(context, config) { result = it; latch.countDown() }
            latch.await(VALIDATION_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
            return result
        }
        fun cancelValidation(context: Context) {
            validationTimeoutHandler.removeCallbacksAndMessages(null)
            validationTimeout = null
            pendingValidation = null
            instance?.let {
                if (Store(context).config == null) context.stopService(Intent(context, PanelService::class.java))
                else it.mqtt.configure(it.config)
            }
        }
    }
    lateinit var config: Config; private set
    lateinit var screen: ScreenController; private set
    internal lateinit var store: Store
    internal val mqtt: MqttConnection get() = _mqtt
    private lateinit var _mqtt: MqttConnection
    private lateinit var updates: UpdateManager
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var destroyed = false
    private var batteryReceiverRegistered = false
    private var screenEventsReceiverRegistered = false
    private var previousBattery = ""
    private var previousCharging = ""
    private var popupReturn: Runnable? = null
    private var popupUntil = 0L
    private var returnDeadline = 0L
    var desiredUrl: String? = null; private set
    var dashboardViews: List<DashboardView> = emptyList(); private set
    private var lastPath = "/"
    private val routes get() = DashboardRoutes(config.dashboard)
    private val abandonSetup = Runnable { if (store.config == null) { pendingValidation = null; stopSelf() } }
    private val returnHome = Runnable {
        if (popupUntil > SystemClock.elapsedRealtime()) scheduleReturnHome(popupUntil)
        else if (config.returnHomeSeconds > 0 && lastPath.trimEnd('/') != DashboardRoutes.path(config.dashboard).trimEnd('/')) {
            PanelLog.i("Return-to-home timeout elapsed; navigating without reloading or waking")
            goHome("return home")
        }
    }
    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) { Intent.ACTION_SCREEN_ON -> screen.wake(); Intent.ACTION_SCREEN_OFF -> screen.physicalOff() }
        }
    }
    private val battery = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val level = (100 * intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / scale).toString()
            val charging = if (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) "ON" else "OFF"
            if (level != previousBattery) { previousBattery = level; state("battery", level) }
            if (charging != previousCharging) { previousCharging = charging; state("charging", charging) }
        }
    }
    private val connectivity = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { handler.post { if (!destroyed) { mqtt.networkAvailable(); MainActivity.current?.networkRestored() } } }
        override fun onLost(network: Network) { handler.post { if (!destroyed) MainActivity.current?.networkLost() } }
    }
    override fun onCreate() {
        super.onCreate(); store = Store(this); config = store.config ?: Config()
        PanelLog.setLogLevel(config.logLevel)
        returnDeadline = SystemClock.elapsedRealtime() + config.returnHomeSeconds * 1000L
        notificationChannel(this, "panel", "Wall panel connection")
        val n = notification(this, "panel", "Home Assistant connection active")
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) else startForeground(1, n)
        instance = this
        screen = ScreenController(this); _mqtt = MqttConnection(this); updates = UpdateManager(this)
        refreshViews()
        batteryReceiverRegistered = true
        registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        screenEventsReceiverRegistered = true
        registerReceiver(screenEvents, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(connectivity)
        if (store.config != null) {
            if (pendingValidation == null) mqtt.start()
            DailyReceiver.schedule(this); MainActivity.current?.let { screen.attach(it) }
        } else handler.postDelayed(abandonSetup, 30_000)
        PanelLog.i("Single MQTT foreground-service owner started without persistent CPU/Wi-Fi locks; verify off-screen delivery on Fire OS")
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pendingValidation?.let { (cfg, result) -> pendingValidation = null; mqtt.validate(cfg, result) }
        if (intent?.action == "daily") daily()
        return if (store.config != null) START_STICKY else START_NOT_STICKY
    }
    fun reconfigure(newConfig: Config) {
        val old = config; config = newConfig; handler.removeCallbacks(abandonSetup)
        PanelLog.setLogLevel(config.logLevel)
        if (old.dashboard != newConfig.dashboard) { cancelPopup(); desiredUrl = newConfig.dashboard; lastPath = DashboardRoutes.path(newConfig.dashboard) }
        refreshViews(); mqtt.configure(newConfig); screen.scheduleIdle(); touchForReturnHome(); publishSnapshot()
        if (old.dashboard != newConfig.dashboard) MainActivity.current?.refreshDashboardViews()
        if (old.displayMode != newConfig.displayMode) MainActivity.current?.applyDisplayMode()
        MainActivity.current?.let { MotionService.sync(it) }
    }
    private fun refreshViews() {
        val r = routes
        val auto = try {
            if (store.prefs.getString("auto_views_scope", "") == r.scope)
                DashboardRoutes.decodeCache(JSONArray(store.prefs.getString("auto_views", "[]"))).filter { r.validPath(it.path) } else emptyList()
        } catch (_: Exception) { emptyList() }
        val next = r.parseManual(config.manualViews).ifEmpty { auto }.ifEmpty { listOf(r.fallback) }
        if (next != dashboardViews) {
            dashboardViews = next
            if (this@PanelService::_mqtt != null) this@PanelService.mqtt.refreshDashboardViews()
            PanelLog.i("Dashboard view options changed (${next.size}); ${if (config.manualViews.isBlank()) "automatic/cached" else "manual override"}")
        }
        publishViewState()
    }
    fun autoViewsReceived(scope: String, views: List<DashboardView>) {
        if (scope != routes.scope || views.isEmpty() || views.any { !routes.validPath(it.path) }) return
        val json = JSONArray().apply { views.forEach { put(it.json()) } }.toString()
        if (store.prefs.getString("auto_views_scope", "") != scope || store.prefs.getString("auto_views", "") != json) {
            store.prefs.edit().putString("auto_views_scope", scope).putString("auto_views", json).apply()
            refreshViews()
        }
    }
    fun pagePathChanged(path: String) {
        lastPath = DashboardRoutes.path(path)
        if (routes.validPath(lastPath)) desiredUrl = routes.url(lastPath)
        state("open_page", lastPath); publishViewState(); scheduleReturnHome()
    }
    private fun publishViewState() {
        if (dashboardViews.isNotEmpty()) state("dashboard_view", DashboardRoutes.currentName(dashboardViews, lastPath))
    }
    fun onTouch() { touchForReturnHome() }
    private fun touchForReturnHome() { returnDeadline = SystemClock.elapsedRealtime() + config.returnHomeSeconds * 1000L; scheduleReturnHome() }
    private fun scheduleReturnHome(deadline: Long = returnDeadline) {
        handler.removeCallbacks(returnHome)
        val delay = ReturnHomePolicy.delayMillis(config.returnHomeSeconds, dashboardViews, lastPath, deadline, SystemClock.elapsedRealtime(), popupUntil, config.dashboard) ?: return
        handler.postDelayed(returnHome, delay)
    }
    fun navigateView(name: String, wake: Boolean = true) {
        val view = dashboardViews.firstOrNull { it.name == name } ?: return
        if (wake) { cancelPopup(); touchForReturnHome(); screen.wake() }
        desiredUrl = routes.url(view.path)
        MainActivity.current?.navigate(desiredUrl!!, "dashboard view")
        pagePathChanged(view.path)
    }
    fun homeAssistantOnline() { MainActivity.current?.refreshDashboardViews() }
    fun goHome(reason: String) {
        desiredUrl = config.dashboard
        MainActivity.current?.navigate(config.dashboard, reason)
        pagePathChanged(DashboardRoutes.path(config.dashboard))
    }
    fun state(key: String, value: String) { if (this@PanelService._mqtt != null) this@PanelService.mqtt.state(key, value) }
    fun retryMqtt() { if (this@PanelService._mqtt != null) this@PanelService.mqtt.networkAvailable() }
    fun publishSnapshot() {
        state("screen", if (screen.awake) "ON" else "OFF")
        state("screen_state", screen.state)
        state("dim_after", config.dimAfterSeconds.toString()); state("off_after", config.offAfterSeconds.toString())
        state("dim_brightness", config.dimBrightness.toString()); state("display_mode", config.displayMode)
        state("brightness", config.brightness.toString()); state("camera", if (config.cameraEnabled) "ON" else "OFF")
        state("idle_mode", config.idleMode); state("version", BuildConfig.VERSION_NAME)
        state("battery", previousBattery); state("charging", previousCharging)
        if (screen.lastTouch.isNotEmpty()) state("last_touch", screen.lastTouch)
        state("update_available", updates.availableState())
        state("navigate", config.dashboard)
        state("log_level", config.logLevel)
        state("open_page", MainActivity.current?.dashboardUrl ?: desiredUrl ?: config.dashboard)
        state("return_home_after", config.returnHomeSeconds.toString())
        val crashClass = store.lastCrashClass
        val crashMsg = store.lastCrashMessage
        val crashTs = store.lastCrashTimestamp
        if (crashClass != null && crashTs > 0L) {
            state("last_crash", "${crashClass}: ${crashMsg?.take(100) ?: ""}")
            val identity = store.mqttIdentity(config.deviceName)
            val tsAttr = java.time.Instant.ofEpochMilli(crashTs).toString()
            mqtt.publish("${identity.statePrefix}/last_crash/attributes", JSONObject().apply {
                put("timestamp", tsAttr)
                put("exception_class", crashClass)
                put("message", crashMsg ?: "")
            }.toString())
        } else {
            state("last_crash", "None")
            if (_mqtt != null) {
                val identity = store.mqttIdentity(config.deviceName)
                mqtt.publish("${identity.statePrefix}/last_crash/attributes", JSONObject().put("timestamp", "").put("exception_class", "").put("message", "").toString())
            }
        }
        state("log_export_status", "idle")
        publishViewState()
        if (!config.cameraEnabled) { state("motion", "OFF"); state("ambient_low", "OFF"); state("camera_status", "disabled") }
        publishLastException()
    }
    private fun publishLastException() {
        val summary = ExceptionTracker.shortSummary()
        state("last_exception", summary)
        if (summary.isNotEmpty()) try {
            val identity = store.mqttIdentity(config.deviceName)
            val attr = JSONObject(ExceptionTracker.attributes())
            mqtt.publish("${identity.statePrefix}/last_exception/attributes", attr.toString())
        } catch (_: Exception) { /* non-critical */ }
    }
    private fun save(cfg: Config) { cfg.validate(); store.config = cfg; config = cfg }
    fun command(key: String, payload: String) {
        try {
            when (key) {
                "screen" -> when (payload) { "ON" -> screen.touch(); "OFF" -> screen.sleep() }
                "wake" -> screen.touch()
                "dim_after", "off_after", "dim_brightness" -> {
                    val n = payload.toInt()
                    val next = when (key) {
                        "dim_after" -> config.copy(dimAfterSeconds = n)
                        "off_after" -> config.copy(offAfterSeconds = n)
                        else -> config.copy(dimBrightness = n)
                    }
                    save(next); screen.scheduleIdle(); state(key, n.toString())
                    MainActivity.current?.savedControlsChanged(config)
                }
                "display_mode" -> {
                    save(config.copy(displayMode = DisplayUrls.mode(payload))); state(key, config.displayMode)
                    MainActivity.current?.applyDisplayMode(); MainActivity.current?.savedControlsChanged(config)
                }
                "clear_kiosk_cache" -> MainActivity.current?.clearKioskCache()
                "brightness" -> { save(config.copy(brightness = payload.toInt())); MainActivity.current?.applyBrightness(); state(key, payload) }
                "camera" -> {
                    require(payload in listOf("ON", "OFF")); save(config.copy(cameraEnabled = payload == "ON"))
                    if (payload == "OFF") stopService(Intent(this, MotionService::class.java))
                    else { screen.wake(); MainActivity.current?.startCameraFromForeground() }
                    state(key, payload)
                }
                "idle_mode" -> { save(config.copy(idleMode = payload)); state(key, payload); screen.scheduleIdle() }
                "reload" -> MainActivity.current?.reloadDashboard("MQTT command")
                "dashboard_view" -> navigateView(payload)
                "return_home_after" -> { save(config.copy(returnHomeSeconds = payload.toInt())); state(key, config.returnHomeSeconds.toString()); touchForReturnHome() }
                "navigate" -> {
                    val url = DisplayUrls.resolve(config.dashboard, payload)
                    val override = if (DashboardRoutes(url).scope == routes.scope) config.manualViews else ""
                    if (override != config.manualViews) PanelLog.i("Home dashboard changed; clearing the old dashboard's manual view override")
                    val next = config.copy(dashboard = url, manualViews = override)
                    next.validate(); store.config = next; reconfigure(next)
                    cancelPopup(); touchForReturnHome(); screen.wake(); goHome("home dashboard")
                    MainActivity.current?.savedControlsChanged(config)
                    MainActivity.current?.refreshDashboardViews()
                }
                "open_page" -> {
                    val url = DisplayUrls.resolve(config.dashboard, payload)
                    cancelPopup(); desiredUrl = url; touchForReturnHome(); screen.wake()
                    MainActivity.current?.navigate(url, "MQTT open page")
                }
                "popup" -> {
                    val j = JSONObject(payload); val input = j.getString("url")
                    val url = if (input.startsWith('/')) DisplayUrls.resolve(config.dashboard, input) else input
                    require(Config.allowedUrl(url))
                    val seconds = j.optInt("seconds", 30).also { require(it in 1..3600) }
                    cancelPopup(); desiredUrl = url; screen.wake(); MainActivity.current?.navigate(url, "MQTT popup")
                    popupUntil = SystemClock.elapsedRealtime() + seconds * 1000L
                    popupReturn = Runnable { popupUntil = 0; goHome("popup return home") }
                        .also { handler.postDelayed(it, seconds * 1000L) }
                }
                "check_updates" -> updates.check()
                "export_logs" -> exportLogs()
                "log_level" -> {
                    require(payload in listOf("INFO", "DEBUG", "VERBOSE"))
                    save(config.copy(logLevel = payload))
                    PanelLog.setLogLevel(payload)
                    state(key, payload)
                    MainActivity.current?.savedControlsChanged(config)
                }
            }
        } catch (e: Exception) { PanelLog.i("Rejected MQTT command $key: ${e.javaClass.simpleName}: ${e.message}"); ExceptionTracker.record(e) }
    }
    private fun exportLogs() {
        val identity = store.mqttIdentity(config.deviceName)
        mqtt.clearOldExports(identity.statePrefix)
        val result = MqttLogExport.exportLogs(this) ?: run { state("log_export_status", "busy"); return }
        val truncatedText = result.truncatedText
        val totalBytes = result.totalBytes
        val totalChunks = result.totalChunks
        val sha256 = result.sha256
        val wasTruncated = truncatedText.length < PanelLog.read().length
        PanelLog.i("Log export: ${totalBytes} bytes, ${totalChunks} chunks, SHA-256 $sha256${if (wasTruncated) " (truncated)" else ""}")
        state("log_export_status", "exporting")
        val exportId = java.util.UUID.randomUUID().toString()
        val prefix = "${identity.statePrefix}/logs/dump/$exportId"
        val chunks = MqttLogExport.chunk(truncatedText)
        var idx = 0
        val publishNext = object : Runnable {
            override fun run() {
                if (idx < chunks.size) {
                    mqtt.publish("$prefix/chunk/$idx", JSONObject().apply {
                        put("export_id", exportId)
                        put("seq", idx)
                        put("lines", chunks[idx])
                    }.toString(), false)
                    idx++
                    handler.postDelayed(this, 50)
                } else {
                    MqttLogExport.resetExporting()
                    state("log_export_status", "complete")
                    state("log_export_last_error", "")
                    val complete = JSONObject().apply {
                        put("export_id", exportId)
                        put("total_bytes", totalBytes)
                        put("chunk_count", chunks.size)
                        put("sha256", sha256)
                        put("truncated", wasTruncated)
                        put("timestamp", System.currentTimeMillis())
                    }
                    mqtt.publish("$prefix/complete", complete.toString(), false)
                    PanelLog.i("Log export: published ${chunks.size} chunks to MQTT")
                    val tail = MqttLogExport.getTail(truncatedText)
                    val stateTs = java.time.Instant.now().toString()
                    mqtt.publish("${identity.statePrefix}/last_log_export/state", stateTs, true)
                    mqtt.publish("${identity.statePrefix}/last_log_export/attributes", JSONObject().apply {
                        put("export_id", exportId)
                        put("total_bytes", totalBytes)
                        put("chunk_count", chunks.size)
                        put("sha256", sha256)
                        put("truncated", wasTruncated)
                        put("tail", tail)
                    }.toString(), true)
                }
            }
        }
        handler.post(publishNext)
    }
    fun cancelPopup() { popupReturn?.let { handler.removeCallbacks(it) }; popupReturn = null; popupUntil = 0 }
    fun keepPopupAwake(): Boolean { if (popupUntil > SystemClock.elapsedRealtime()) { screen.scheduleIdle(); return true }; return false }
    fun publishSettingsImported() {
        val identity = store.mqttIdentity(config.deviceName)
        val topic = "${identity.statePrefix}/settings_imported/config"
        val configJson = JSONObject().apply {
            put("name", "Settings imported")
            put("unique_id", identity.uniqueId("settings_imported"))
            put("device_class", "timestamp")
            put("value_template", "{{ value_json.time }}")
            put("json_attributes_topic", "${identity.statePrefix}/settings_imported/attributes")
            put("json_attributes_template", "{{ value_json.source_tablet }}")
            put("device", JSONObject().apply {
                put("identifiers", JSONArray().apply { put(identity.deviceIdentifier) })
                put("name", "Evans-HAKiosk")
                put("model", "Evans-HAKiosk")
                put("manufacturer", "Evans")
            })
        }
        mqtt.publish(topic, configJson.toString())
        val now = System.currentTimeMillis().toString()
        val attr = JSONObject().apply { put("source_tablet", config.deviceName) }
        mqtt.publish("${identity.statePrefix}/settings_imported/state", now)
        mqtt.publish("${identity.statePrefix}/settings_imported/attributes", attr.toString())
        PanelLog.i("Published 'Settings imported' sensor: $topic")
    }
    fun daily() { PanelLog.i("03:00 maintenance (alarm may be deferred in Doze)"); desiredUrl = config.dashboard; MainActivity.current?.reloadHome("daily"); if (config.autoUpdate) updates.check() }
    fun openPanel() {
        try { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
        catch (e: Exception) { PanelLog.i("Fire OS blocked wake activity: ${e.javaClass.simpleName}") }
    }
    override fun onDestroy() {
        destroyed = true; mqtt.shutdown(); screen.close()
        if (batteryReceiverRegistered) { unregisterReceiver(battery); batteryReceiverRegistered = false }
        if (screenEventsReceiverRegistered) { unregisterReceiver(screenEvents); screenEventsReceiverRegistered = false }
        getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(connectivity)
        stopService(Intent(this, MotionService::class.java)); handler.removeCallbacksAndMessages(null)
        instance = null; super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}

fun notificationChannel(c: Context, id: String, title: String) {
    c.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id, title, NotificationManager.IMPORTANCE_LOW))
}
fun notification(c: Context, channel: String, text: String): Notification {
    val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    return Notification.Builder(c, channel).setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("Evans-HAKiosk")
        .setContentText(text).setContentIntent(pi).setOngoing(true).build()
}
