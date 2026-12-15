package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Test

class MqttIdentityTest {
    @Test fun newInstallGetsShortRandomIdIndependentOfName() {
        val id = MqttIdentity.resolve(null, null, null, "Kitchen")
        assertTrue(id.deviceId.matches(Regex("[0-9a-f]{8}")))
        assertFalse(id.legacyDiscoveryTopics)
        assertEquals("sensor.kitchen_battery", id.defaultEntityId("sensor", "battery"))
        assertTrue(id.discoveryTopic("sensor", "battery").contains(id.uniqueId("battery")))
    }
    @Test fun upgradePreservesExistingTopicsAndUniqueIds() {
        val oldId = "0a1b2c3d4e5f6789"
        val id = MqttIdentity.resolve(oldId, null, null, "Evans-HAKiosk")
        assertEquals(oldId, id.deviceId)
        assertEquals("evans_hakiosk_$oldId", id.clientId)
        assertEquals("evans_$oldId", id.deviceIdentifier)
        assertEquals("evans_hakiosk/$oldId", id.statePrefix)
        assertEquals("evans_${oldId}_battery", id.uniqueId("battery"))
        assertEquals("homeassistant/sensor/evans_$oldId/battery/config", id.discoveryTopic("sensor", "battery"))
    }
    @Test fun renameAndRestartKeepFirstEntityNamesAndIdentity() {
        val first = MqttIdentity.resolve(null, null, null, "Kitchen")
        val renamed = MqttIdentity.resolve(first.deviceId, first.objectPrefix, first.legacyDiscoveryTopics, "Hallway")
        assertEquals(first, renamed)
        assertEquals("sensor.kitchen_battery", renamed.defaultEntityId("sensor", "battery"))
    }
    @Test fun idAllocatedBeforeFirstDiscoveryStillUsesFirstDiscoveryName() {
        val id = MqttIdentity.resolve("0123abcd", null, false, "Hallway")
        assertFalse(id.legacyDiscoveryTopics)
        assertEquals("sensor.hallway_battery", id.defaultEntityId("sensor", "battery"))
    }
    @Test fun sameNameDoesNotMergeTabletsOrCommands() {
        val a = MqttIdentity.resolve("0123abcd", null, false, "Kitchen")
        val b = MqttIdentity.resolve("abcd0123", null, false, "Kitchen")
        assertNotEquals(a.clientId, b.clientId)
        assertNotEquals(a.statePrefix, b.statePrefix)
        assertNotEquals(a.discoveryTopic("sensor", "battery"), b.discoveryTopic("sensor", "battery"))
        assertNotEquals(a.uniqueId("battery"), b.uniqueId("battery"))
    }
    @Test fun entityNamesHandlePunctuationAccentsAndNonLatinNames() {
        assertEquals("cafe_kitchen", MqttIdentity.objectPrefix(" Café / Kitchen! "))
        assertEquals("evans_hakiosk", MqttIdentity.objectPrefix("厨房"))
    }
}
