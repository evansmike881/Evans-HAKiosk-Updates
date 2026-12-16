package com.evans.hakiosk

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import org.json.JSONObject
import java.net.URI

data class Config(
    val dashboard: String = "http://homeassistant.local:8123/wall-panel/0",
    val mqttHost: String = "", val mqttPort: Int = 1883, val mqttUser: String = "", val mqttPassword: String = "",
    val mqttTls: Boolean = false, val idleSeconds: Int = 60, val idleMode: String = "dim",
    val brightness: Int = 160, val cameraEnabled: Boolean = false,
    val motionThreshold: Double = 10.0, val motionHits: Int = 2,
    val cameraStart: String = "07:00", val cameraEnd: String = "23:00",
    val updateUrl: String = DEFAULT_UPDATE_URL, val autoUpdate: Boolean = true,
    val deviceName: String = "Evans-HAKiosk",
    val escapeCorner: String = "bottom-left",
    val manualViews: String = "",
    val returnHomeSeconds: Int = 120,
    val displayMode: String = "Hide sidebar",
    val dimAfterSeconds: Int = idleSeconds.coerceIn(10, 3600),
    val offAfterSeconds: Int = 60,
    val dimBrightness: Int = 1,
    val warmupPeriodMs: Long = 5000,
    val logLevel: String = "INFO"
) {
    fun json() = JSONObject().apply {
        put("dashboard", dashboard); put("mqttHost", mqttHost); put("mqttPort", mqttPort)
        put("mqttUser", mqttUser); put("mqttPassword", mqttPassword); put("mqttTls", mqttTls)
        put("idleSeconds", idleSeconds); put("idleMode", idleMode); put("brightness", brightness)
        put("cameraEnabled", cameraEnabled); put("motionThreshold", motionThreshold); put("motionHits", motionHits)
        put("cameraStart", cameraStart); put("cameraEnd", cameraEnd); put("updateUrl", updateUrl); put("autoUpdate", autoUpdate)
        put("deviceName", deviceName)
        put("escapeCorner", escapeCorner); put("manualViews", manualViews); put("returnHomeSeconds", returnHomeSeconds)
        put("display_mode", displayMode); put("dim_after", dimAfterSeconds); put("off_after", offAfterSeconds);         put("dim_brightness", dimBrightness)
        put("warmupPeriodMs", warmupPeriodMs); put("logLevel", logLevel)
    }
    fun validate() {
        require(deviceName.isNotBlank() && deviceName.length <= 64 && deviceName.none { it.isISOControl() }) { "Device name must contain 1–64 characters without control characters" }
        require(escapeCorner in listOf("top-left", "top-right", "bottom-left", "bottom-right"))
        require(returnHomeSeconds in 0..86400) { "Return to home must be 0–86400 seconds" }
        require(displayMode in DisplayUrls.modes) { "Unknown display mode" }
        require(dimAfterSeconds in 10..3600) { "Dim after must be 10–3600 seconds" }
        require(offAfterSeconds in 0..7200) { "Screen off after must be 0–7200 seconds" }
        require(dimBrightness in 1..255) { "Dim brightness must be 1–255" }
        require(allowedUrl(dashboard)) { "Dashboard must be a valid HTTP or HTTPS URL without embedded credentials." }
        DashboardRoutes(dashboard).parseManual(manualViews)
        require(mqttHost.matches(Regex("[A-Za-z0-9.:-]+"))) { "Enter an MQTT hostname or IP address" }
        require(mqttPort in 1..65535 && idleSeconds in 5..86400 && brightness in 0..255)
        require(idleMode in listOf("dim", "off"))
        require(motionThreshold in 0.1..255.0 && motionHits in 1..20)
        require(warmupPeriodMs in 0L..30000L) { "Exposure warmup must be 0–30000 ms" }
        require(validTime(cameraStart) && validTime(cameraEnd)) { "Schedule must use HH:mm" }
        require(updateUrl.isEmpty() || secureUrl(updateUrl)) { "Update manifest must use HTTPS" }
        require(logLevel in listOf("INFO", "DEBUG", "VERBOSE")) { "Log level must be INFO, DEBUG or VERBOSE" }
    }
    companion object {
        const val DEFAULT_UPDATE_URL = "https://github.com/evansmike881/Evans-HAKiosk-Updates/releases/latest/download/latest.json"
        fun validTime(s: String) = s.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]"))
        fun secureUrl(s: String): Boolean = try { val u = URI(s); u.scheme == "https" && !u.host.isNullOrBlank() && u.userInfo == null } catch (_: Exception) { false }
        fun allowedUrl(s: String): Boolean = try {
            val u = URI(s)
            u.userInfo == null && !u.host.isNullOrBlank() && u.scheme in listOf("http", "https")
        } catch (_: Exception) { false }
        fun from(j: JSONObject): Config {
            val oldUrl = j.optString("dashboard", Config().dashboard)
            val display = DisplayUrls.legacyMode(oldUrl) ?: DisplayUrls.mode(j.optString("display_mode", j.optString("displayMode", "Hide sidebar")))
            return Config(
            DisplayUrls.strip(oldUrl), j.optString("mqttHost"), j.optInt("mqttPort", 1883),
            j.optString("mqttUser"), j.optString("mqttPassword"), j.optBoolean("mqttTls"),
            j.optInt("idleSeconds", 60), j.optString("idleMode", "dim"), j.optInt("brightness", 160),
            j.optBoolean("cameraEnabled"), j.optDouble("motionThreshold", 10.0), j.optInt("motionHits", 2),
            j.optString("cameraStart", "07:00"), j.optString("cameraEnd", "23:00"),
            j.optString("updateUrl", DEFAULT_UPDATE_URL), j.optBoolean("autoUpdate", true), j.optString("deviceName", "Evans-HAKiosk").trim(),
            j.optString("escapeCorner", "bottom-left"), j.optString("manualViews", j.optString("views")), j.optInt("returnHomeSeconds", 120), display,
            j.optInt("dim_after", j.optInt("dimAfterSeconds", j.optInt("idleSeconds", 60).coerceIn(10, 3600))),
            j.optInt("off_after", j.optInt("offAfterSeconds", 60)), j.optInt("dim_brightness", j.optInt("dimBrightness", 1)),
            j.optLong("warmupPeriodMs", 5000), j.optString("logLevel", "INFO"))
        }
        /** Parse export JSON (may contain unknown keys; ignored). */
        fun fromExport(j: JSONObject): Config {
            val oldUrl = j.optString("haUrl", j.optString("dashboard", Config().dashboard))
            val display = DisplayUrls.legacyMode(oldUrl) ?: DisplayUrls.mode(j.optString("displayMode", "Hide sidebar"))
            return Config(
            DisplayUrls.strip(oldUrl), j.optString("mqttHost"), j.optInt("mqttPort", 1883),
            j.optString("mqttUser"), j.optString("mqttPassword"), j.optBoolean("mqttTls"),
            j.optInt("idleSeconds", 60), j.optString("idleMode", "dim"), j.optInt("brightness", 160),
            j.optBoolean("cameraEnabled"), j.optDouble("motionThreshold", 10.0), j.optInt("motionHits", 2),
            j.optString("cameraStart", "07:00"), j.optString("cameraEnd", "23:00"),
            j.optString("updateUrl", DEFAULT_UPDATE_URL), j.optBoolean("autoUpdate", true), j.optString("deviceName", "Evans-HAKiosk").trim(),
            j.optString("escapeCorner", "bottom-left"), j.optString("manualViews", ""), j.optInt("returnHomeSeconds", 120), display,
            j.optInt("dim_after", j.optInt("dimAfterSeconds", j.optInt("idleSeconds", 60).coerceIn(10, 3600))),
            j.optInt("off_after", j.optInt("offAfterSeconds", 60)), j.optInt("dim_brightness", j.optInt("dimBrightness", 1)),
            j.optLong("warmupPeriodMs", 5000), j.optString("logLevel", "INFO"))
        }
    }
}

class Store(context: Context) {
    companion object {
        private val identityLock = Any()
        private val prefsLock = Any()
        @Volatile private var cachedPrefs: EncryptedSharedPreferences? = null
        @Volatile private var cachedContext: Context? = null
        fun sharedPrefs(context: Context): EncryptedSharedPreferences {
            synchronized(prefsLock) {
                val ctx = context.applicationContext
                if (cachedPrefs != null && cachedContext === ctx) return cachedPrefs!!
                val masterKey = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
                cachedPrefs = EncryptedSharedPreferences.create("panel_secure", masterKey, ctx,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM) as EncryptedSharedPreferences
                cachedContext = ctx
                return cachedPrefs!!
            }
        }
    }
    val prefs: EncryptedSharedPreferences by lazy { Store.sharedPrefs(context) }
    var config: Config?
        get() = prefs.getString("config", null)?.let { Config.from(JSONObject(it)) }
        set(value) { prefs.edit().putString("config", value?.json()?.toString()).commit() }
    var pin: String
        get() = prefs.getString("pin", "")!!
        set(value) { prefs.edit().putString("pin", value).commit() }
    var lastCrashClass: String?
        get() = prefs.getString("last_crash_class", null)
        set(value) { prefs.edit().putString("last_crash_class", value).commit() }
    var lastCrashMessage: String?
        get() = prefs.getString("last_crash_message", null)
        set(value) { prefs.edit().putString("last_crash_message", value).commit() }
    var lastCrashTimestamp: Long
        get() = prefs.getLong("last_crash_timestamp", 0L)
        set(value) { prefs.edit().putLong("last_crash_timestamp", value).commit() }
    val deviceId: String get() = synchronized(identityLock) {
        prefs.getString("id", null) ?: MqttIdentity.newId().also {
            check(prefs.edit().putString("id", it).putBoolean("mqtt_legacy_discovery_topics", false).commit()) { "Could not persist tablet identity" }
        }
    }
    init { deviceId } // Allocate once on first launch, before MQTT discovery or setup completes.
    fun mqttIdentity(deviceName: String): MqttIdentity = synchronized(identityLock) {
        // Read legacy ID before generating anything so upgrades preserve every published identity/topic.
        val existingId = prefs.getString("id", null)
        val savedPrefix = prefs.getString("mqtt_object_prefix", null)
        val legacy = if (prefs.contains("mqtt_legacy_discovery_topics")) prefs.getBoolean("mqtt_legacy_discovery_topics", false) else null
        val identity = MqttIdentity.resolve(existingId, savedPrefix, legacy, deviceName)
        if (existingId == null || savedPrefix == null || legacy == null) {
            check(prefs.edit().putString("id", identity.deviceId).putString("mqtt_object_prefix", identity.objectPrefix)
                .putBoolean("mqtt_legacy_discovery_topics", identity.legacyDiscoveryTopics).commit()) { "Could not persist tablet identity" }
            PanelLog.i("MQTT identity initialized: ${identity.deviceId}; legacy discovery topics=${identity.legacyDiscoveryTopics}")
        }
        identity
    }
    fun gate() = PinGate(prefs.getInt("failures", 0), prefs.getLong("lockedUntil", 0))
    fun saveGate(gate: PinGate) { prefs.edit().putInt("failures", gate.failures).putLong("lockedUntil", gate.lockedUntil).commit() }
}
