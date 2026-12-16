package com.evans.hakiosk

/** Deduplicate ordinary updates, but always replay availability and every state after reconnect/HA birth. */
class MqttStateCache {
    private val values = linkedMapOf<String, String>()
    fun update(key: String, value: String): String? {
        val normalized = when (key) {
            "navigate", "open_page" -> DashboardRoutes.pathOnly(value)
            "last_crash" -> value.take(255)
            else -> value
        }
        if (values[key] == normalized) return null
        values[key] = normalized
        return normalized
    }
    fun replay(send: (String, String, Boolean) -> Unit) {
        send("availability", "online", true)
        values.toMap().forEach { (key, value) -> send(key, value, true) }
    }
    val size: Int get() = values.size
}
