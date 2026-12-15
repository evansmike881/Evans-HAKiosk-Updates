package com.evans.hakiosk

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import java.util.Base64

object PinHash {
    private const val ITERATIONS = 120_000
    fun create(pin: String): String {
        require(pin.matches(Regex("[0-9]{4,12}"))) { "PIN must contain 4–12 digits" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return "$ITERATIONS:${Base64.getEncoder().encodeToString(salt)}:${Base64.getEncoder().encodeToString(derive(pin, salt, ITERATIONS))}"
    }
    fun verify(pin: String, encoded: String): Boolean = try {
        val parts = encoded.split(':')
        val iterations = parts[0].toInt().also { require(it in 100_000..1_000_000) }
        MessageDigest.isEqual(Base64.getDecoder().decode(parts[2]),
            derive(pin, Base64.getDecoder().decode(parts[1]), iterations))
    } catch (_: Exception) { false }
    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
    }
}

// Persist both fields; a process restart must not bypass the lockout.
data class PinGate(var failures: Int = 0, var lockedUntil: Long = 0) {
    fun remaining(now: Long) = (lockedUntil - now).coerceAtLeast(0)
    fun attempt(correct: Boolean, now: Long): Boolean {
        if (remaining(now) > 0) return false
        if (lockedUntil != 0L) { lockedUntil = 0; failures = 0 }
        if (correct) { failures = 0; return true }
        failures++
        if (failures >= 5) { lockedUntil = now + 300_000; failures = 0 }
        return false
    }
}
