package com.evans.hakiosk

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ConfigTest {
    @Test fun exposureWarmupDefaultsRoundTripsAndRejectsInvalidDurations() {
        val old = Config.from(JSONObject().put("mqttHost", "broker.local"))
        assertEquals(5000L, old.warmupPeriodMs)
        val configured = old.copy(warmupPeriodMs = 12000)
        configured.validate(); assertEquals(configured, Config.from(configured.json()))
        listOf(-1L, 30001L).forEach { value ->
            try { old.copy(warmupPeriodMs = value).validate(); fail("Invalid warmup accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun oldConfigGetsDefaultName() {
        val cfg = Config.from(JSONObject().put("mqttHost", "broker.local"))
        assertEquals("Evans-HAKiosk", cfg.deviceName); cfg.validate()
    }
    @Test fun adbNameAndSavedNameRoundTrip() {
        val cfg = Config.from(JSONObject().put("deviceName", "Kitchen").put("mqttHost", "broker.local"))
        cfg.validate(); assertEquals("Kitchen", Config.from(cfg.json()).deviceName)
        assertEquals(cfg.copy(deviceName = "Hallway"), Config.from(cfg.copy(deviceName = "Hallway").json()))
    }
    @Test fun emptyAndControlCharacterNamesRejected() {
        listOf("", "   ", "Kitchen\nHallway", "a".repeat(65)).forEach { name ->
            try { Config(mqttHost = "broker.local", deviceName = name).validate(); fail("Invalid name accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun githubUpdateDefaultDoesNotOverrideExistingConfiguration() {
        assertEquals(Config.DEFAULT_UPDATE_URL, Config().updateUrl)
        assertEquals(Config.DEFAULT_UPDATE_URL, Config.from(JSONObject().put("mqttHost", "broker.local")).updateUrl)
        assertEquals("", Config.from(JSONObject().put("updateUrl", "")).updateUrl)
        assertEquals("https://example.com/custom.json", Config.from(JSONObject().put("updateUrl", "https://example.com/custom.json")).updateUrl)
    }
    @Test fun existingSettingsGetNonBlockingCornerAndHomeDefaults() {
        val cfg = Config.from(JSONObject().put("mqttHost", "broker.local"))
        assertEquals("bottom-left", cfg.escapeCorner); assertEquals(120, cfg.returnHomeSeconds); assertEquals("", cfg.manualViews)
        val named = cfg.copy(escapeCorner = "top-right", manualViews = "Home=/wall-panel/0\nLights=/wall-panel/lights", returnHomeSeconds = 0)
        named.validate(); assertEquals(named, Config.from(named.json()))
    }
    @Test fun logLevelDefaultsInfoAndRoundTrips() {
        val cfg = Config(mqttHost = "broker.local")
        assertEquals("INFO", cfg.logLevel)
        val withDebug = cfg.copy(logLevel = "DEBUG")
        withDebug.validate(); assertEquals(withDebug, Config.from(withDebug.json()))
    }
    @Test fun logLevelRejectsInvalidValues() {
        val base = Config(mqttHost = "broker.local")
        listOf("TRACE", "warn", "ERROR", "").forEach { invalid ->
            try { base.copy(logLevel = invalid).validate(); fail("Invalid log level '$invalid' accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }
}
