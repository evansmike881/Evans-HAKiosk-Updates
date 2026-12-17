package com.evans.hakiosk

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.eclipse.paho.client.mqttv3.*
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** One transport owner, constructed once by PanelService. Validation uses this same client. */
class MqttConnection(private val service: PanelService) {
    companion object { private val transportWorker = Executors.newSingleThreadExecutor() }
    private val handler = Handler(Looper.getMainLooper())
    private val store = Store(service)
    private val base = "evans_hakiosk/${store.deviceId}"
    private val states = MqttStateCache()
    private var client: MqttAsyncClient? = null
    private var transportConfig = service.config
    private var stopped = true
    private var transportReady = false
    private var connecting = false
    private var closing = false
    private var epoch = 0
    private var failures = 0
    private var validationMode = false
    private var validationResult: ((Boolean) -> Unit)? = null
    @Volatile private var destroyed = false
    private var discoveryPublished: Long? = null
    private var discoveryQueued = false
    private var fullDiscoveryPending = false
    private val publishDiscovery = Runnable {
        discoveryQueued = false
        if (!destroyed && !stopped && !closing && !validationMode && client?.isConnected == true) {
            val onlyViews = !fullDiscoveryPending; fullDiscoveryPending = false
            publishDiscoveryNow(onlyViews)
            discoveryPublished = SystemClock.elapsedRealtime()
        }
    }
    private fun post(action: () -> Unit) = synchronized(this) {
        if (!destroyed) handler.post { if (!destroyed) action() }
    }
    private val retry = Runnable { connect() }
    private val alarm = service.getSystemService(AlarmManager::class.java)
    private val reconnectIntent = PendingIntent.getBroadcast(service, 77,
        Intent(service, MqttAlarmReceiver::class.java).setAction("reconnect"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    init {
        // A new service waits for any previous service instance's asynchronous close to finish.
        transportWorker.execute { post { transportReady = true; if (!stopped) connect() } }
    }

    private fun broker(c: Config) = listOf(c.mqttHost, c.mqttPort.toString(), c.mqttUser, c.mqttPassword, c.mqttTls.toString())
    fun start() { if (destroyed) return; stopped = false; configure(service.config) }
    fun validate(config: Config, result: (Boolean) -> Unit) {
        if (destroyed) { result(false); return }
        validationResult?.invoke(false)
        validationResult = result
        validationMode = Store(service).config == null || broker(config) != broker(service.config)
        configureTransport(config)
        if (!closing && client?.isConnected == true) finishValidation(true)
    }
    fun configure(config: Config) {
        if (destroyed) return
        validationMode = false; validationResult = null
        configureTransport(config)
        if (!closing && client?.isConnected == true) { refreshDiscovery(); replaySession() }
    }
    private fun configureTransport(config: Config) {
        if (destroyed) return
        stopped = false
        val changed = broker(config) != broker(transportConfig)
        transportConfig = config
        if (changed || closing) replaceTransport() else connect()
    }
    private fun cancelRetry() { handler.removeCallbacks(retry); alarm.cancel(reconnectIntent) }
    private fun replaceTransport() {
        val currentEpoch = ++epoch
        cancelRetry(); connecting = false; closing = true
        val old = client; client = null
        // Serialize close/create so an old disconnect never publishes offline after the new online.
        transportWorker.execute {
            closeTransport(old)
            post {
                if (stopped || epoch != currentEpoch) return@post
                closing = false; connect()
            }
        }
    }
    private fun closeTransport(c: MqttAsyncClient?) {
        if (c == null) return
        try {
            c.setCallback(null)
            if (c.isConnected) {
                try { c.publish("$base/availability", "offline".toByteArray(), 1, true).waitForCompletion(3000) } catch (_: Exception) { }
                c.disconnectForcibly(1000, 2000)
            }
        } catch (_: Exception) { }
        finally { try { c.close(true) } catch (_: Exception) { } }
    }
    private fun connect() {
        if (destroyed || stopped || !transportReady || closing || connecting || client?.isConnected == true || transportConfig.mqttHost.isBlank()) return
        connecting = true
        val currentEpoch = epoch
        try {
            val cfg = transportConfig
            val c = client ?: run {
                val host = if (cfg.mqttHost.contains(':') && !cfg.mqttHost.startsWith('[')) "[${cfg.mqttHost}]" else cfg.mqttHost
                MqttAsyncClient("${if (cfg.mqttTls) "ssl" else "tcp"}://$host:${cfg.mqttPort}", "evans_hakiosk_${store.deviceId}",
                    MemoryPersistence(), AndroidPingSender(service)).also { created ->
                    client = created
                    val cb = object : MqttCallbackExtended {
                        private fun active() = !stopped && !closing && client === created && epoch == currentEpoch
                        override fun connectComplete(reconnect: Boolean, serverURI: String?) { post {
                            if (!active()) return@post
                            connecting = false; failures = 0; cancelRetry()
                            PanelLog.i("MQTT connect-complete (reconnect=$reconnect); retained online and complete state replay")
                            PanelLog.d("MQTT transport ready; broker=${transportConfig.mqttHost}:${transportConfig.mqttPort} tls=${transportConfig.mqttTls}")
                            if (client?.isConnected == true) {
                                replaySession(); service.publishSnapshot()
                                PanelLog.d("MQTT flushing ${states.size} cached states after reconnect")
                            } else PanelLog.d("MQTT connectComplete but client not yet connected; deferring replay")
                            try { created.subscribe(arrayOf("$base/+/set", "homeassistant/status"), intArrayOf(1, 1)) }
                            catch (e: Exception) { PanelLog.i("MQTT subscriptions deferred after connection change") }
                            if (!validationMode) discovery()
                            finishValidation(true)
                            PanelLog.d("MQTT subscribe topics: $base/+/set homeassistant/status")
                            finishValidation(true)
                        } }
                        override fun connectionLost(cause: Throwable?) { post { if (active()) reconnect() } }
                        override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                        override fun messageArrived(topic: String, message: MqttMessage) {
                            if (message.payload.size > 8192) return
                            // Route cleanup collector topics before normal processing.
                            // Only retained messages are old exports; non-retained live chunks/complete
                            // must fall through to the normal handler (otherwise we never go quiet).
                            val collector = cleanupCollector
                            if (collector != null && message.isRetained && (topic.startsWith("${base}/logs/dump/") || topic.startsWith("${base}/log_export/"))) {
                                collector.add(topic)
                                return
                            }
                            post {
                                if (!active()) return@post
                                if (topic == "homeassistant/status") {
                                    if (message.toString() == "online" && !validationMode) {
                                        PanelLog.i("HA birth received; replaying availability, discovery and states")
                                        replaySession(); discovery(); service.homeAssistantOnline()
                                    }
                                    return@post
                                }
                                if (validationMode || message.isRetained || !topic.startsWith("$base/") || !topic.endsWith("/set")) return@post
                                service.command(topic.removePrefix("$base/").removeSuffix("/set"), message.toString())
                            }
                        }
                    } // end callback object
                    transportCallback = cb
                    created.setCallback(cb)
                }
            }
            val options = MqttConnectOptions().apply {
                isCleanSession = true
                maxInflight = 64
                // Wake alarms/backoff perform automatic retries; every success uses connectComplete.
                isAutomaticReconnect = false; connectionTimeout = 10; keepAliveInterval = 60
                if (cfg.mqttUser.isNotEmpty()) { userName = cfg.mqttUser; password = cfg.mqttPassword.toCharArray() }
                setWill("$base/availability", "offline".toByteArray(), 1, true)
            }
            c.connect(options, null, object : IMqttActionListener {
                override fun onSuccess(token: IMqttToken?) {} // connectComplete is the sole success path.
                override fun onFailure(token: IMqttToken?, error: Throwable?) { post {
                    if (!stopped && client === c && epoch == currentEpoch) { connecting = false; reconnect() }
                } }
            })
        } catch (e: Exception) { connecting = false; PanelLog.i("MQTT connection failed: ${e.javaClass.simpleName}"); PanelLog.v("  at ${e.stackTrace.joinToString("\n  at ")}"); reconnect() }
    }
    private fun finishValidation(success: Boolean) {
        val callback = validationResult; validationResult = null; callback?.invoke(success)
    }
    private fun reconnect() {
        connecting = false
        if (destroyed || stopped || closing) return
        if (validationResult != null) { finishValidation(false); return }
        failures++
        val delay = (1000L shl failures.coerceAtMost(8)).coerceAtMost(300_000)
        PanelLog.i("MQTT disconnected; retry in ${delay / 1000}s (attempt $failures)")
        PanelLog.d("MQTT next reconnect at epoch=$epoch, stopped=$stopped, closing=$closing")
        cancelRetry(); handler.postDelayed(retry, delay)
        alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delay, reconnectIntent)
    }
    private var transportCallback: MqttCallbackExtended? = null
    /** Active cleanup collector; set during clearOldExports(). */
    private var cleanupCollector: TopicCollector.Collector? = null

    fun networkAvailable() { cancelRetry(); connect(); PanelLog.d("MQTT network restored; attempting connect") }
    fun publish(topic: String, payload: String, retained: Boolean = true) {
        if (closing || stopped) return
        PanelLog.v("MQTT publish $topic (${payload.length} bytes)")
        try { client?.takeIf { it.isConnected }?.publish(topic, payload.toByteArray(), 1, retained) }
            catch (e: Exception) { PanelLog.i("MQTT publish failed for $topic"); PanelLog.v("  at ${e.stackTrace.joinToString("\n  at ")}") }
    }

    /** Subscribe to <statePrefix>/logs/dump/# and <statePrefix>/log_export/#, collect retained topics until quiet (300 ms), hard cap 3 s. Unsubscribe and clear all found topics on the worker thread. */
    fun clearOldExports(statePrefix: String) {
        val c = client ?: return
        if (!c.isConnected) return

        val collector = TopicCollector.Collector()
        val oldCollector = cleanupCollector
        cleanupCollector = collector

        val patterns = arrayOf(
            "${statePrefix}/logs/dump/#",
            "${statePrefix}/log_export/#"
        )

        handler.post {
            try { c.subscribe(patterns, intArrayOf(1, 1)) } catch (e: Exception) {
                cleanupCollector = oldCollector
                PanelLog.i("MQTT clearOldExports subscribe failed: ${e.javaClass.simpleName}")
                return@post
            }

            // Check every 200 ms if collection is complete.
            val checkDone = object : Runnable {
                override fun run() {
                    collector.tryComplete()?.let { topics ->
                        cleanupCollector = oldCollector
                        try { c.unsubscribe(patterns) } catch (_: Exception) { }
                        clearCollected(topics)
                    } ?: handler.postDelayed(this, 200L)
                }
            }
            handler.postDelayed(checkDone, 500L) // first check after 500 ms

            // Hard cap at 3 s.
            handler.postDelayed({
                if (!collector.isDone) {
                    val topics = collector.forceDone()
                    cleanupCollector = oldCollector
                    try { c.unsubscribe(patterns) } catch (_: Exception) { }
                    clearCollected(topics)
                }
            }, 3_500L)
        }
    }

    private fun clearCollected(topics: Set<String>) {
        if (topics.isEmpty()) return
        PanelLog.i("MQTT clearOldExports: clearing ${topics.size} retained topic(s)")
        transportWorker.execute {
            var cleared = 0
            for (t in topics) {
                try { client?.takeIf { it.isConnected }?.publish(t, ByteArray(0), 1, true); cleared++ } catch (_: Exception) { }
            }
            PanelLog.i("MQTT clearOldExports: cleared $cleared retained topic(s)")
        }
    }

    fun state(key: String, value: String) { states.update(key, value)?.let { publishState(key, it, true) } }
    private fun publishState(key: String, value: String, retained: Boolean = true) {
        if (closing || stopped) return
        try { client?.takeIf { it.isConnected }?.publish("$base/$key", value.toByteArray(), 1, retained) }
        catch (_: Exception) { PanelLog.i("MQTT publish failed for $key") }
    }
    private var junkCleanupDone = false
    private val junkTopics = listOf("availability", "screen_state", "screen_off", "idle_countdown",
        "battery_level", "battery_status", "battery_charging", "brightness", "motion_sensitivity",
        "dashboard_views", "log_level", "last_crash", "last_exception", "export_logs",
        "log_export_status", "motion_detected", "config_version", "camera_status", "motion",
        "ambient_low", "last_touch", "update_available")
    private fun replaySession() {
        PanelLog.d("MQTT replaying session states")
        // Must use ::publishState (prepends $base/) not ::publish (bare root topic).
        // A prior rename of the private publish(key,value,retained) to publishState left
        // ::publish bound to the public method, sending availability/states to bare topics.
        states.replay(::publishState)
        if (!junkCleanupDone && !validationMode && client?.isConnected == true) {
            junkCleanupDone = true
            var cleaned = 0
            for (t in junkTopics) {
                try { client!!.publish(t, ByteArray(0), 1, true); cleaned++ } catch (_: Exception) { }
            }
            PanelLog.i("MQTT cleanup: published empty retained to $cleaned bare topic(s)")
            Store(service).prefs.edit().putBoolean("junk_cleanup_done", true).commit()
        }
        if (!validationMode) service.publishSnapshot()
    }
    fun refreshDiscovery() { if (!closing && client?.isConnected == true && !validationMode) { PanelLog.d("MQTT refresh discovery"); discovery() } }
    fun refreshDashboardViews() {
        if (!closing && client?.isConnected == true && !validationMode) { PanelLog.d("MQTT refresh dashboard_views discovery"); discovery(onlyDashboardView = true) }
    }
    private fun discovery(onlyDashboardView: Boolean = false) {
        if (destroyed || stopped || closing || validationMode || client?.isConnected != true) return
        fullDiscoveryPending = fullDiscoveryPending || !onlyDashboardView
        if (discoveryQueued) return
        val delay = discoveryPublished?.let { (5000L - (SystemClock.elapsedRealtime() - it)).coerceAtLeast(0) }
            ?: kotlin.random.Random.nextLong(100, 501)
        discoveryQueued = true
        PanelLog.d("MQTT discovery queued in ${delay}ms${if (onlyDashboardView) " (dashboard_view only)" else " (full)"}")
        handler.postDelayed(publishDiscovery, delay)
    }
    private fun publishDiscoveryNow(onlyDashboardView: Boolean) {
        val identity = store.mqttIdentity(service.config.deviceName)
        PanelLog.d("MQTT discovery publishing${if (onlyDashboardView) " dashboard_view" else ""} entities for ${identity.deviceId}")
        var count = 0
        var failed = 0
        val messages = MqttDiscovery.messages(identity, service.config.deviceName, BuildConfig.VERSION_NAME, service.dashboardViews)
            .filter { !onlyDashboardView || it.payload.getString("unique_id") == identity.uniqueId("dashboard_view") }.toList()
        for (message in messages) {
            try { client?.publish(message.topic, message.payload.toString().toByteArray(), 1, true); count++ }
            catch (e: Exception) {
                PanelLog.v("MQTT discovery publish failed: topic=${message.topic} error=${e.javaClass.simpleName}")
                failed++
                // Retry once after a short delay to allow in-flight slots to free.
                handler.postDelayed({
                    try { client?.takeIf { it.isConnected }?.publish(message.topic, message.payload.toString().toByteArray(), 1, true) }
                    catch (_: Exception) { }
                }, 200L)
            }
        }
        if (failed > 0) PanelLog.i("MQTT discovery: $failed/${messages.size} publishes failed (retrying)")
        PanelLog.d("MQTT discovery published $count entities")
    }
    fun shutdown() = synchronized(this) {
        if (destroyed) return@synchronized
        destroyed = true; stopped = true; ++epoch; cancelRetry(); handler.removeCallbacksAndMessages(null)
        validationResult = null
        PanelLog.d("MQTT shutdown: epoch=$epoch")
        val old = client; client = null
        transportWorker.execute { closeTransport(old) }
    }
    fun close() = shutdown()
}
