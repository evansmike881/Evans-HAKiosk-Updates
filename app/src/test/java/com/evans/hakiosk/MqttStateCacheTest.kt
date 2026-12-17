package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Test

class MqttStateCacheTest {
    @Test fun replayFirstKeyIsAvailabilityEnsuresPublishStateBindingNotBroken() {
        // Regression test: replaySession() uses states.replay(::publishState) which prepends
        // the base topic prefix. If this binding silently reverts to ::publish (bare root),
        // HA never sees availability/state topics. The first key must be "availability".
        val cache = MqttStateCache()
        cache.update("screen_state", "ON"); cache.update("battery_level", "80")
        var firstKey: String? = null
        cache.replay { key, _, _ -> if (firstKey == null) firstKey = key }
        assertEquals("availability", firstKey)
    }
    @Test fun reconnectAndBirthAlwaysStartWithRetainedOnlineAndReplayUnchangedStates() {
        val cache = MqttStateCache()
        cache.update("screen", "ON"); cache.update("battery", "80")
        repeat(3) {
            val sent = mutableListOf<Triple<String, String, Boolean>>()
            cache.replay { key, value, retained -> sent += Triple(key, value, retained) }
            assertEquals(Triple("availability", "online", true), sent.first())
            assertTrue(sent.contains(Triple("screen", "ON", true))); assertTrue(sent.contains(Triple("battery", "80", true)))
            assertEquals(3, sent.size)
        }
        assertNull(cache.update("battery", "80"))
        assertEquals("79", cache.update("battery", "79"))
    }
    @Test fun navigationPublishesPathOnlyAndNeverExceedsTextLimit() {
        val cache = MqttStateCache()
        assertEquals("/wall-tablet/home", cache.update("navigate", "https://ha.local/wall-tablet/home?secret=value#x"))
        assertEquals(255, cache.update("navigate", "http://ha.local/" + "a".repeat(400))!!.length)
        assertEquals(255, cache.update("last_crash", "x".repeat(400))!!.length)
    }
    @Test fun sizeCappedAtMaxWithOldestEvicted() {
        val cache = MqttStateCache()
        for (i in 1..60) cache.update("state$i", "v$i")
        assertEquals(50, cache.size)
        val sent = mutableListOf<String>()
        cache.replay { key, _, _ -> sent += key }
        assertFalse(sent.contains("state1"))
        assertTrue(sent.contains("state60"))
        assertTrue(sent.contains("state51"))
    }
}
