package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Test

class SecurityTest {
    @Test fun saltedHashesVerifyWithoutReusingSalt() {
        val a = PinHash.create("123456"); val b = PinHash.create("123456")
        assertNotEquals(a, b)
        assertTrue(PinHash.verify("123456", a)); assertFalse(PinHash.verify("123455", a))
        assertFalse(PinHash.verify("123456", "corrupt"))
        assertFalse(PinHash.verify("123456", "999999999:bad:bad"))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectWeakPin() { PinHash.create("12") }
    @Test fun lockoutSurvivesReconstructionAndExpiresAtFiveMinutes() {
        val gate = PinGate()
        repeat(5) { assertFalse(gate.attempt(false, 1000)) }
        assertEquals(300_000L, gate.remaining(1000))
        val restored = PinGate(gate.failures, gate.lockedUntil)
        assertFalse(restored.attempt(true, 300_999))
        assertTrue(restored.attempt(true, 301_000))
        assertEquals(0, restored.failures); assertEquals(0L, restored.lockedUntil)
    }
    @Test fun successfulPinResetsConsecutiveFailureCount() {
        val gate = PinGate(); repeat(4) { gate.attempt(false, 0) }
        assertTrue(gate.attempt(true, 1)); assertEquals(0, gate.failures)
        repeat(4) { gate.attempt(false, 2) }; assertEquals(0L, gate.remaining(2))
    }
    @Test fun lockoutCannotBeExtendedOrShortenedByAttempts() {
        val gate = PinGate(); repeat(5) { gate.attempt(false, 0) }
        repeat(10) { gate.attempt(false, 1000) }
        assertEquals(300_000L, gate.lockedUntil)
        assertFalse(gate.attempt(false, 300_000)); assertEquals(1, gate.failures)
    }
}
