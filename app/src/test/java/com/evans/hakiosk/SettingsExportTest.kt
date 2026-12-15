package com.evans.hakiosk

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class SettingsExportTest {
    @Test
    fun encryptDecryptRoundTrip() {
        val config = Config(
            dashboard = "http://homeassistant.local:8123",
            mqttHost = "192.168.1.100",
            mqttPort = 1883,
            mqttUser = "testuser",
            mqttPassword = "testpass",
            mqttTls = false,
            idleSeconds = 60,
            idleMode = "dim",
            brightness = 160,
            cameraEnabled = true,
            motionThreshold = 10.0,
            motionHits = 2,
            cameraStart = "07:00",
            cameraEnd = "23:00",
            autoUpdate = true,
            returnHomeSeconds = 300,
            dimAfterSeconds = 300,
            offAfterSeconds = 600,
            dimBrightness = 50
        )
        val pinHash = PinHash.create("123456")
        val code = SettingsExport.generateSetupCode()
        val encrypted = SettingsExport.encrypt(config, pinHash, code)

        assertTrue("Payload starts with header", encrypted.startsWith("EHK1:"))
        assertTrue("Payload has reasonable length", encrypted.length > 100)

        val decrypted = SettingsExport.decrypt(encrypted, code)

        assertEquals("HA URL matches", config.dashboard, decrypted.dashboard)
        assertEquals("MQTT host matches", config.mqttHost, decrypted.mqttHost)
        assertEquals("MQTT port matches", config.mqttPort, decrypted.mqttPort)
        assertEquals("MQTT user matches", config.mqttUser, decrypted.mqttUser)
        assertEquals("MQTT password matches", config.mqttPassword, decrypted.mqttPassword)
        assertEquals("MQTT TLS matches", config.mqttTls, decrypted.mqttTls)
        assertEquals("Idle mode matches", config.idleMode, decrypted.idleMode)
        assertEquals("Camera enabled matches", config.cameraEnabled, decrypted.cameraEnabled)
        assertEquals("Auto update matches", config.autoUpdate, decrypted.autoUpdate)
        assertEquals("Return home matches", config.returnHomeSeconds, decrypted.returnHomeSeconds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun wrongCodeThrows() {
        val config = Config(dashboard = "http://test", mqttHost = "10.0.0.1", mqttPort = 1883)
        val code = SettingsExport.generateSetupCode()
        val encrypted = SettingsExport.encrypt(config, null, code)
        SettingsExport.decrypt(encrypted, "000000")
    }

    @Test(expected = IllegalArgumentException::class)
    fun tamperedPayloadThrows() {
        val config = Config(dashboard = "http://test", mqttHost = "10.0.0.1", mqttPort = 1883)
        val code = SettingsExport.generateSetupCode()
        val encrypted = SettingsExport.encrypt(config, null, code)

        // Tamper with the payload by flipping a byte
        val base64Part = encrypted.substringAfter("EHK1:")
        val decoded = java.util.Base64.getDecoder().decode(base64Part)
        val tampered = decoded.copyOf()
        tampered[tampered.size / 2] = tampered[tampered.size / 2].toInt().xor(0x01).toByte()
        val tamperedStr = "EHK1:" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(tampered)

        SettingsExport.decrypt(tamperedStr, code)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidFormatThrows() {
        SettingsExport.decrypt("INVALID:payload", "123456")
    }

    @Test
    fun invalidPayloadTooShortThrows() {
        try {
            SettingsExport.decrypt("EHK1:YWJj", "123456")
            fail("Should have thrown")
        } catch (e: IllegalArgumentException) {
            // Expected
        }
    }

    @Test
    fun generateSetupCodeIsSixDigits() {
        repeat(100) {
            val code = SettingsExport.generateSetupCode()
            assertEquals(6, code.length)
            assertTrue("All digits", code.all { it in '0'..'9' })
        }
    }

    @Test
    fun differentCodesProduceDifferentCiphertext() {
        val config = Config(dashboard = "http://test", mqttHost = "10.0.0.1", mqttPort = 1883)
        val code1 = SettingsExport.generateSetupCode()
        val code2 = SettingsExport.generateSetupCode()
        val enc1 = SettingsExport.encrypt(config, null, code1)
        val enc2 = SettingsExport.encrypt(config, null, code2)
        assertNotEquals("Different codes produce different ciphertext", enc1, enc2)
    }

    @Test
    fun payloadContainsExpectedHeader() {
        val config = Config(dashboard = "http://test", mqttHost = "10.0.0.1", mqttPort = 1883)
        val code = SettingsExport.generateSetupCode()
        val payload = SettingsExport.encrypt(config, null, code)
        assertEquals("EHK1:", payload.take(5))
    }
}
