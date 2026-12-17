package com.evans.hakiosk

import org.json.JSONArray
import org.json.JSONObject

data class DiscoveryMessage(val topic: String, val payload: JSONObject)

object MqttDiscovery {
    fun messages(identity: MqttIdentity, deviceName: String, version: String,
                 views: List<DashboardView> = listOf(DashboardView("Home", "/lovelace/0"))): List<DiscoveryMessage> {
        val messages = mutableListOf<DiscoveryMessage>()
        val device = JSONObject().put("identifiers", JSONArray().put(identity.deviceIdentifier)).put("name", deviceName)
            .put("manufacturer", "Evans").put("model", "Fire wall panel").put("sw_version", version)
        fun entity(type: String, key: String, name: String, command: Boolean = false,
                   extras: JSONObject = JSONObject(), stateful: Boolean = true) {
            val json = extras.put("name", name).put("unique_id", identity.uniqueId(key)).put("device", device)
                .put("default_entity_id", identity.defaultEntityId(type, key))
                .put("availability_topic", "${identity.statePrefix}/availability")
            if (type != "button" && stateful && !json.has("state_topic")) json.put("state_topic", "${identity.statePrefix}/$key")
            if (command) json.put("command_topic", "${identity.statePrefix}/$key/set").put("retain", false)
            messages += DiscoveryMessage(identity.discoveryTopic(type, key), json)
        }
        entity("switch", "screen", "Screen", true)
        entity("button", "wake", "Wake screen", true)
        entity("sensor", "screen_state", "Screen state")
        entity("number", "dim_after", "Dim after", true, JSONObject().put("min", 10).put("max", 3600).put("step", 10).put("unit_of_measurement", "s").put("mode", "box"))
        entity("number", "off_after", "Screen off after", true, JSONObject().put("min", 0).put("max", 7200).put("step", 30).put("unit_of_measurement", "s").put("mode", "box"))
        entity("number", "dim_brightness", "Dim brightness", true, JSONObject().put("min", 1).put("max", 255).put("step", 1).put("mode", "box"))
        entity("number", "brightness", "Brightness", true, JSONObject().put("min", 0).put("max", 255).put("step", 1))
        entity("switch", "camera", "Camera motion detection enabled", true)
        entity("binary_sensor", "motion", "Motion", extras = JSONObject().put("device_class", "motion"))
        entity("binary_sensor", "ambient_low", "Ambient light too low", extras = JSONObject().put("entity_category", "diagnostic"))
        entity("sensor", "camera_status", "Camera status", extras = JSONObject().put("entity_category", "diagnostic"))
        entity("sensor", "battery", "Battery", extras = JSONObject().put("device_class", "battery").put("unit_of_measurement", "%").put("state_class", "measurement"))
        entity("binary_sensor", "charging", "Charging", extras = JSONObject().put("device_class", "battery_charging"))
        entity("button", "reload", "Reload dashboard", true)
        // Home Assistant text entities accept at most 255 characters. Longer commands can use raw MQTT.
        entity("text", "navigate", "Home dashboard", true, JSONObject().put("min", 1).put("max", 255).put("mode", "text"))
        entity("text", "open_page", "Open page", true, JSONObject().put("min", 1).put("max", 255).put("mode", "text"))
        entity("select", "display_mode", "Display mode", true, JSONObject().put("options", JSONArray(DisplayUrls.modes)))
        entity("button", "clear_kiosk_cache", "Clear kiosk cache", true)
        // JSON input: {"url":"http://ha.local:8123/camera/0","seconds":30}. This is an action, not persistent state.
        entity("text", "popup", "Popup command", true,
            JSONObject().put("min", 1).put("max", 255).put("mode", "text").put("optimistic", true).put("icon", "mdi:picture-in-picture-bottom-right"), stateful = false)
        entity("select", "idle_mode", "Idle mode", true, JSONObject().put("options", JSONArray(listOf("dim", "off"))))
        entity("select", "dashboard_view", "Dashboard view", true, JSONObject().put("options", JSONArray(views.map { it.name })))
        entity("number", "return_home_after", "Return to home after", true,
            JSONObject().put("min", 0).put("max", 86400).put("step", 1).put("unit_of_measurement", "s").put("mode", "box"))
        entity("sensor", "last_crash", "Last crash", extras = JSONObject().put("entity_category", "diagnostic"))
        entity("sensor", "last_touch", "Last touch", extras = JSONObject().put("device_class", "timestamp").put("entity_category", "diagnostic"))
        entity("sensor", "version", "App version", extras = JSONObject().put("entity_category", "diagnostic"))
        entity("button", "check_updates", "Check for updates", true)
        entity("sensor", "update_available", "Update available", extras = JSONObject().put("entity_category", "diagnostic"))
        // Log export: button triggers async export; sensor shows status (exporting/idle/last_error)
        entity("button", "export_logs", "Export logs", true,
            JSONObject().put("icon", "mdi:download").put("enabled_by_default", false))
        entity("sensor", "log_export_status", "Log export status",
            extras = JSONObject().put("entity_category", "diagnostic").put("icon", "mdi:file-document"))
        entity("select", "log_level", "Log level", true,
            JSONObject().put("options", JSONArray(listOf("INFO", "DEBUG", "VERBOSE")))
                .put("entity_category", "config").put("icon", "mdi:format-list-numbered"))
        val lastLogExportAttrsTopic = "${identity.statePrefix}/last_log_export/attributes"
        entity("sensor", "last_log_export", "Last log export",
            extras = JSONObject().apply {
                put("device_class", "timestamp")
                put("entity_category", "diagnostic")
                put("json_attributes_topic", lastLogExportAttrsTopic)
                put("state_topic", "${identity.statePrefix}/last_log_export/state")
            })
        val lastExceptionAttrsTopic = "${identity.statePrefix}/last_exception/attributes"
        entity("sensor", "last_exception", "Last exception",
            extras = JSONObject().put("entity_category", "diagnostic")
                .put("json_attributes_topic", lastExceptionAttrsTopic))
        return messages
    }
}
