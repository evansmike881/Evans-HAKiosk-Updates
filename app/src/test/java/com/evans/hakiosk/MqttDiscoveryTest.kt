package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Test

class MqttDiscoveryTest {
    private val identity = MqttIdentity("1234abcd", "kitchen", false)
    @Test fun homeKeepsItsIdentityAndNewControlsHaveCorrectLimits() {
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        fun entity(key: String) = messages.single { it.payload.getString("unique_id") == identity.uniqueId(key) }.payload
        assertEquals("Home dashboard", entity("navigate").getString("name"))
        assertEquals(255, entity("navigate").getInt("max")); assertEquals(255, entity("open_page").getInt("max"))
        assertEquals("${identity.statePrefix}/wake/set", entity("wake").getString("command_topic"))
        assertEquals(DisplayUrls.modes, (0..3).map { entity("display_mode").getJSONArray("options").getString(it) })
        assertEquals("Screen state", entity("screen_state").getString("name"))
        assertEquals("Clear kiosk cache", entity("clear_kiosk_cache").getString("name"))
        listOf("dim_after" to (10 to 3600), "off_after" to (0 to 7200), "dim_brightness" to (1 to 255)).forEach { (key, limits) ->
            assertEquals(limits.first, entity(key).getInt("min")); assertEquals(limits.second, entity(key).getInt("max"))
            assertEquals("box", entity(key).getString("mode"))
        }
        assertFalse(entity("dim_brightness").has("unit_of_measurement"))
    }
    @Test fun allEntitiesBelongToOneStableDeviceWithNameBasedSuggestions() {
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val ids = messages.map { it.payload.getString("unique_id") }
        assertEquals(ids.size, ids.toSet().size)
        messages.forEach { message ->
            val p = message.payload
            assertEquals("Kitchen", p.getJSONObject("device").getString("name"))
            assertEquals(identity.deviceIdentifier, p.getJSONObject("device").getJSONArray("identifiers").getString(0))
            assertTrue(p.getString("unique_id").contains(identity.deviceId))
            assertTrue(p.getString("default_entity_id").substringAfter('.').startsWith("kitchen_"))
            assertEquals("${identity.statePrefix}/availability", p.getString("availability_topic"))
        }
    }
    @Test fun renamingChangesOnlyDiscoveryDeviceName() {
        val before = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val after = MqttDiscovery.messages(identity, "Hallway", "1.0")
        before.zip(after).forEach { (a, b) ->
            assertEquals(a.topic, b.topic)
            assertEquals("Hallway", b.payload.getJSONObject("device").getString("name"))
            val aPayload = org.json.JSONObject(a.payload.toString()); val bPayload = org.json.JSONObject(b.payload.toString())
            aPayload.getJSONObject("device").remove("name"); bPayload.getJSONObject("device").remove("name")
            assertEquals(aPayload.toString(), bPayload.toString())
        }
    }
    @Test fun textDiscoveryHasValidLimitsAndNonRetainedCommands() {
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val navigate = messages.single { it.payload.getString("unique_id") == identity.uniqueId("navigate") }.payload
        val popup = messages.single { it.payload.getString("unique_id") == identity.uniqueId("popup") }.payload
        assertEquals("${identity.statePrefix}/navigate/set", navigate.getString("command_topic"))
        assertEquals("${identity.statePrefix}/popup/set", popup.getString("command_topic"))
        listOf(navigate, popup).forEach {
            assertEquals(255, it.getInt("max")); assertFalse(it.getBoolean("retain")); assertEquals("text", it.getString("mode"))
        }
        assertFalse(popup.has("state_topic")); assertTrue(popup.getBoolean("optimistic"))
    }
    @Test fun twoSameNamedTabletsHaveDisjointDiscoveryAndUniqueIds() {
        val a = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val b = MqttDiscovery.messages(identity.copy(deviceId = "abcd1234"), "Kitchen", "1.0")
        assertTrue(a.map { it.topic }.toSet().intersect(b.map { it.topic }.toSet()).isEmpty())
        assertTrue(a.map { it.payload.getString("unique_id") }.toSet().intersect(b.map { it.payload.getString("unique_id") }.toSet()).isEmpty())
    }
    @Test fun legacyDiscoveryUpdatesNavigateAndAddsPopupWithoutMovingOldEntities() {
        val old = identity.copy(legacyDiscoveryTopics = true)
        val messages = MqttDiscovery.messages(old, "Kitchen", "1.0")
        assertEquals(1, messages.count { it.topic == "homeassistant/text/evans_1234abcd/navigate/config" })
        assertEquals(1, messages.count { it.topic == "homeassistant/text/evans_1234abcd/popup/config" })
        assertEquals(1, messages.count { it.topic == "homeassistant/sensor/evans_1234abcd/battery/config" })
    }
    @Test fun dashboardSelectionAndReturnHomeAndReloadDiagnosticAreDiscovered() {
        val views = listOf(DashboardView("Home", "/wall/home"), DashboardView("Kitchen", "/wall/kitchen"))
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0", views)
        fun payload(key: String) = messages.single { it.payload.getString("unique_id") == identity.uniqueId(key) }.payload
        val select = payload("dashboard_view")
        assertEquals("Dashboard view", select.getString("name")); assertEquals("Kitchen", select.getJSONArray("options").getString(1))
        assertEquals("${identity.statePrefix}/dashboard_view/set", select.getString("command_topic"))
        assertEquals(0, payload("return_home_after").getInt("min"))
        assertEquals("s", payload("return_home_after").getString("unit_of_measurement"))
        assertEquals("diagnostic", payload("last_crash").getString("entity_category"))
    }
    @Test fun logLevelSelectDiscoveryHasCorrectOptionsAndConfigEntityCategory() {
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val select = messages.single { it.payload.getString("unique_id") == identity.uniqueId("log_level") }.payload
        assertEquals("Log level", select.getString("name"))
        assertEquals("${identity.statePrefix}/log_level/set", select.getString("command_topic"))
        assertEquals("config", select.getString("entity_category"))
        val options = select.getJSONArray("options")
        assertEquals(3, options.length())
        assertEquals("INFO", options.getString(0)); assertEquals("DEBUG", options.getString(1)); assertEquals("VERBOSE", options.getString(2))
    }
    @Test fun logExportButtonAndStatusSensorAreDiscovered() {
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val button = messages.single { it.payload.getString("unique_id") == identity.uniqueId("export_logs") }.payload
        assertEquals("Export logs", button.getString("name"))
        assertEquals("${identity.statePrefix}/export_logs/set", button.getString("command_topic"))
        assertTrue(button.has("icon"))
        val sensor = messages.single { it.payload.getString("unique_id") == identity.uniqueId("log_export_status") }.payload
        assertEquals("Log export status", sensor.getString("name"))
        assertFalse(sensor.has("command_topic"))
    }

    @Test fun lastLogExportSensorDiscoveryHasCorrectPayload() {
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val sensor = messages.single { it.payload.getString("unique_id") == identity.uniqueId("last_log_export") }.payload
        assertEquals("Last log export", sensor.getString("name"))
        assertEquals("timestamp", sensor.getString("device_class"))
        assertEquals("${identity.statePrefix}/last_log_export/state", sensor.getString("state_topic"))
        assertEquals("${identity.statePrefix}/last_log_export/attributes", sensor.getString("json_attributes_topic"))
        assertEquals("diagnostic", sensor.getString("entity_category"))
    }

    @Test fun lastLogExportSensorHasStableUniqueAndDisjointFromOtherSensors() {
        val messages = MqttDiscovery.messages(identity, "Kitchen", "1.0")
        val sensorTopic = messages.single { it.payload.getString("unique_id") == identity.uniqueId("last_log_export") }.topic
        assertTrue(sensorTopic.contains("sensor"))
        assertTrue(sensorTopic.contains(identity.deviceId))
        val ids = messages.map { it.payload.getString("unique_id") }
        assertEquals(ids.size, ids.toSet().size) // no duplicates
    }
}
