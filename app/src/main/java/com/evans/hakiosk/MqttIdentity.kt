package com.evans.hakiosk

import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/** Names are display metadata. Only the installation ID identifies a tablet. */
data class MqttIdentity(val deviceId: String, val objectPrefix: String, val legacyDiscoveryTopics: Boolean) {
    val statePrefix get() = "evans_hakiosk/$deviceId"
    val clientId get() = "evans_hakiosk_$deviceId"
    val deviceIdentifier get() = "evans_$deviceId" // HA registry identity must survive MQTT client-ID changes.
    fun uniqueId(key: String) = "evans_${deviceId}_$key"
    fun defaultEntityId(type: String, key: String) = "$type.${objectPrefix}_$key"
    fun discoveryTopic(type: String, key: String): String {
        // Existing releases used a device-specific node plus a plain entity object ID.
        val objectId = if (legacyDiscoveryTopics) key else uniqueId(key)
        return "homeassistant/$type/evans_$deviceId/$objectId/config"
    }
    companion object {
        fun newId() = UUID.randomUUID().toString().replace("-", "").take(8)
        fun objectPrefix(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "evans_hakiosk" }
        fun resolve(existingId: String?, savedPrefix: String?, savedLegacyTopics: Boolean?, name: String): MqttIdentity =
            MqttIdentity(existingId ?: newId(), savedPrefix ?: objectPrefix(name), savedLegacyTopics ?: (existingId != null))
    }
}
