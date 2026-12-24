package com.evans.hakiosk

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import com.journeyapps.barcodescanner.ViewfinderView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

class SettingsImportActivity : Activity() {
    companion object {
        const val EXTRA_SETUP_CODE = "setup_code"
        const val EXTRA_PAYLOAD = "payload"
        const val EXTRA_RESULT = "result"
        const val RESULT_SUCCESS = "success"
        const val RESULT_FAILED = "failed"
        const val RESULT_CODE_WRONG = "code_wrong"

        private const val MAX_WRONG_ATTEMPTS = 5
    }

    private enum class State { SCAN_OR_FILE, CODE_ENTRY, SUMMARY, APPLYING, DONE }

    private lateinit var store: Store
    private var state = State.SCAN_OR_FILE
    private var payload: String = ""
    private var codeAttempts = 0
    private var importedConfig: Config? = null
    private var qrScanner: BarcodeView? = null
    private val timerHandler = Handler(Looper.getMainLooper())
    private var timerRunnable: Runnable? = null
    private var remainingSeconds = 300L
    private var qrScanTime = 0L
    private val MIN_SCAN_DISPLAY_MS = 3000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        // Handle EHK1: URI from external QR scanner
        val uriData = intent.data
        if (uriData != null && uriData.scheme == "ehk1") {
            payload = uriData.schemeSpecificPart
            state = if (payload.isNotEmpty()) State.CODE_ENTRY else State.SCAN_OR_FILE
            if (state == State.CODE_ENTRY) {
                showCodeEntry()
            } else {
                showScanOrFile()
            }
            return
        }
        payload = intent.getStringExtra(EXTRA_PAYLOAD) ?: ""
        state = if (payload.isNotEmpty()) State.CODE_ENTRY else State.SCAN_OR_FILE

        if (state == State.CODE_ENTRY) {
            showCodeEntry()
        } else {
            showScanOrFile()
        }
    }

    private fun showScanOrFile() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 23, 32))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val header = TextView(this).apply {
            text = "Import Settings"
            textSize = 26f
            setTextColor(Color.rgb(235, 242, 250))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Scan QR code or pick a .ehk file"
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }
        root.addView(subtitle)

        Button(this).apply {
            text = "Scan QR code"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(10, 28, 44))
            background = GradientDrawable().apply {
                setColor(Color.rgb(88, 181, 255))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) }
            setOnClickListener { startQRScan() }
        }.also { root.addView(it) }

        Button(this).apply {
            text = "Pick file"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(88, 181, 255))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 34, 47))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) }
            setOnClickListener { pickFile() }
        }.also { root.addView(it) }

        Button(this).apply {
            text = "Cancel"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(88, 181, 255))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 34, 47))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(20) }
            setOnClickListener { setResult(RESULT_CANCELED); finish() }
        }.also { root.addView(it) }

        setContentView(root)
    }

    private fun showCodeEntry() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 23, 32))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val header = TextView(this).apply {
            text = "Enter Setup Code"
            textSize = 26f
            setTextColor(Color.rgb(235, 242, 250))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Enter the 6-digit code from the source tablet"
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }
        root.addView(subtitle)

        val codeInput = EditText(this).apply {
            hint = "000000"
            textSize = 32f
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setTextColor(Color.rgb(235, 242, 250))
            setHintTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(16), 0, dp(16))
            setFilters(arrayOf(android.text.InputFilter.LengthFilter(6)))
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 37, 51))
                cornerRadius = dp(12).toFloat()
            }
            setOnEditorActionListener { v, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE) {
                    validateCode(v.text.toString())
                    true
                } else false
            }
        }
        root.addView(codeInput, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8)
            setMargins(dp(48), dp(8), dp(48), dp(16))
        })

        val btnContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(12), dp(48), dp(20))
        }
        root.addView(btnContainer)

        Button(this).apply {
            text = "Continue"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(10, 28, 44))
            background = GradientDrawable().apply {
                setColor(Color.rgb(88, 181, 255))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
            setOnClickListener { validateCode(codeInput.text.toString()) }
        }.also { btnContainer.addView(it) }

        Button(this).apply {
            text = "Cancel"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(88, 181, 255))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 34, 47))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) }
            setOnClickListener { setResult(RESULT_CANCELED); finish() }
        }.also { btnContainer.addView(it) }

        setContentView(root)
        codeInput.requestFocus()
    }

    private fun showSummary(config: Config) {
        state = State.SUMMARY
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 23, 32))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val header = TextView(this).apply {
            text = "Import Settings"
            textSize = 26f
            setTextColor(Color.rgb(235, 242, 250))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Review and apply these settings"
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }
        root.addView(subtitle)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 37, 51))
                cornerRadius = dp(12).toFloat()
            }
        }
        root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val settings = listOf(
            "Home Assistant" to config.dashboard,
            "MQTT Host" to "${config.mqttHost}:${config.mqttPort}",
            "MQTT User" to config.mqttUser,
            "Dashboard" to config.dashboard,
            "Idle Mode" to config.idleMode,
            "Return Home" to "${config.returnHomeSeconds}s",
            "Motion Camera" to if (config.cameraEnabled) "ON" else "OFF",
            "Auto Update" to if (config.autoUpdate) "ON" else "OFF"
        )
        settings.forEach { (label, value) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(4), 0, dp(4))
            }
            val l = TextView(this).apply {
                text = label
                textSize = 14f
                setTextColor(Color.rgb(171, 188, 207))
                layoutParams = LinearLayout.LayoutParams(dp(120), -2)
            }
            val v = TextView(this).apply {
                text = value
                textSize = 14f
                setTextColor(Color.rgb(235, 242, 250))
                gravity = Gravity.END
            }
            row.addView(l)
            row.addView(v)
            card.addView(row)
        }

        val btnContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(48), dp(24), dp(48), dp(20))
        }
        root.addView(btnContainer)

        Button(this).apply {
            text = "Apply"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(10, 28, 44))
            background = GradientDrawable().apply {
                setColor(Color.rgb(88, 181, 255))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48))
            setOnClickListener { applySettings(config) }
        }.also { btnContainer.addView(it) }

        Button(this).apply {
            text = "Cancel"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(88, 181, 255))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 34, 47))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) }
            setOnClickListener { setResult(RESULT_CANCELED); finish() }
        }.also { btnContainer.addView(it) }

        setContentView(root)
        startAutoCloseTimer()
    }

    private fun showApplying() {
        state = State.APPLYING
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 23, 32))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val header = TextView(this).apply {
            text = "Applying Settings…"
            textSize = 26f
            setTextColor(Color.rgb(235, 242, 250))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(40), dp(16), dp(12))
        }
        root.addView(header)

        val progress = ProgressBar(this).apply {
            indeterminateTintList = android.content.res.ColorStateList.valueOf(Color.rgb(88, 181, 255))
        }
        root.addView(progress, LinearLayout.LayoutParams(dp(48), dp(48)).apply {
            topMargin = dp(32)
        })

        setContentView(root)
    }

    private fun showDone(success: Boolean, message: String) {
        state = State.DONE
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 23, 32))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val header = TextView(this).apply {
            text = if (success) "Settings Imported" else "Import Failed"
            textSize = 26f
            setTextColor(if (success) Color.rgb(235, 242, 250) else Color.rgb(255, 174, 174))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(40), dp(16), dp(12))
        }
        root.addView(header)

        val msg = TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }
        root.addView(msg)

        Button(this).apply {
            text = "Done"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(10, 28, 44))
            background = GradientDrawable().apply {
                setColor(Color.rgb(88, 181, 255))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(24) }
            setOnClickListener {
                setResult(if (success) RESULT_OK else RESULT_CANCELED)
                finish()
            }
        }.also { root.addView(it) }

        setContentView(root)
    }

    private fun validateCode(code: String) {
        if (code.length != 6 || !code.all { it in '0'..'9' }) {
            Toast.makeText(this, "Code must be 6 digits", Toast.LENGTH_SHORT).show()
            return
        }
        if (codeAttempts >= MAX_WRONG_ATTEMPTS) {
            showDone(false, "Too many attempts. Payload discarded.")
            return
        }
        try {
            importedConfig = SettingsExport.decrypt(payload, code)
            codeAttempts++
            showSummary(importedConfig!!)
        } catch (e: Exception) {
            codeAttempts++
            PanelLog.i("Import decrypt failed (attempt $codeAttempts/$MAX_WRONG_ATTEMPTS): ${e.message}")
            if (codeAttempts >= MAX_WRONG_ATTEMPTS) {
                showDone(false, "Too many wrong codes. Payload discarded.")
            } else {
                Toast.makeText(this, "Wrong code ($codeAttempts/$MAX_WRONG_ATTEMPTS)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun applySettings(config: Config) {
        state = State.APPLYING
        showApplying()

        Thread {
            try {
                // Test MQTT connection
                val mqttOk = try {
                    PanelService.validateConnectionSync(this@SettingsImportActivity, config)
                } catch (e: Exception) {
                    PanelLog.i("MQTT test failed: ${e.message}")
                    false
                }

                if (!mqttOk) {
                    runOnUiThread { showDone(false, "MQTT connection failed. Settings saved for retry.") }
                    return@Thread
                }

                // Save config
                store.config = config
                PanelLog.i("Settings imported from quick setup")

                // Publish discovery sensor using the same logic as PanelService.publishSettingsImported
                try {
                    val service = PanelService.instance
                    if (service != null) {
                        val identity = store.mqttIdentity(config.deviceName)
                        val configTopic = "${identity.statePrefix}/settings_imported/config"
                        val configJson = JSONObject().apply {
                            put("name", "Settings imported")
                            put("unique_id", identity.uniqueId("settings_imported"))
                            put("device_class", "timestamp")
                            put("value_template", "{{ value_json.time }}")
                            put("json_attributes_topic", "${identity.statePrefix}/settings_imported/attributes")
                            put("json_attributes_template", "{{ value_json.source_tablet }}")
                            put("device", JSONObject().apply {
                                put("identifiers", JSONArray().apply { put(identity.deviceIdentifier) })
                                put("name", "Evans-HAKiosk")
                                put("model", "Evans-HAKiosk")
                                put("manufacturer", "Evans")
                            })
                        }
                        service.mqtt.publish(configTopic, configJson.toString())
                        val now = System.currentTimeMillis().toString()
                        val attr = JSONObject().apply { put("source_tablet", config.deviceName) }
                        service.mqtt.publish("${identity.statePrefix}/settings_imported/state", now)
                        service.mqtt.publish("${identity.statePrefix}/settings_imported/attributes", attr.toString())
                        PanelLog.i("Published 'Settings imported' sensor: $configTopic")
                    }
                } catch (e: Exception) {
                    PanelLog.i("Discovery publish failed: ${e.message}")
                }

                runOnUiThread {
                    showDone(true, "Settings applied. Restarting panel service…")
                    // Restart panel to apply new config
                    try {
                        stopService(Intent(this@SettingsImportActivity, PanelService::class.java))
                        startForegroundService(Intent(this@SettingsImportActivity, PanelService::class.java))
                    } catch (e: Exception) {
                        PanelLog.i("Service restart failed: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { showDone(false, "Error: ${e.message}") }
            }
        }.start()
    }

    private fun startQRScan() {
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 1)
            return
        }
        // Pause motion service camera
        MotionService.stopCamera(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
        }

        val scanner = BarcodeView(this).apply {
            decoderFactory = DefaultDecoderFactory(
                listOf(BarcodeFormat.QR_CODE),
                null,
                "UTF-8",
                0
            )
        }
        root.addView(scanner, LinearLayout.LayoutParams(-1, -1, 1f))

        val overlay = ViewfinderView(this, null).apply {
            layoutParams = LinearLayout.LayoutParams(-1, -1, 0f)
        }
        root.addView(overlay)

        val hint = TextView(this).apply {
            text = "Point camera at QR code…"
            textSize = 16f
            setTextColor(Color.rgb(200, 210, 220))
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.rgb(20, 30, 42))
                cornerRadius = dp(8).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply {
                bottomMargin = dp(16)
            }
        }
        root.addView(hint)

        setContentView(root)
        qrScanner = scanner
        qrScanTime = System.currentTimeMillis()
        scanner.resume()
        scanner.decodeContinuous { result ->
            val elapsed = System.currentTimeMillis() - qrScanTime
            if (elapsed < MIN_SCAN_DISPLAY_MS) {
                hint.text = "Hold steady…"
                hint.postDelayed({
                    if (state == State.SCAN_OR_FILE) hint.text = "Point camera at QR code…"
                }, 2000L)
                return@decodeContinuous
            }
            onQRScanned(result.text)
            scanner.pause()
        }
    }

    private fun onQRScanned(text: String) {
        val rawPayload = if (text.startsWith("ehk1://")) text.substring(5) else text
        if (!rawPayload.startsWith("EHK1:")) {
            runOnUiThread { Toast.makeText(this, "Not a valid settings QR", Toast.LENGTH_SHORT).show() }
            return
        }
        payload = rawPayload
        val apkUrl = extractApkUrl(rawPayload)
        if (apkUrl != null && !isAppInstalled()) {
            runOnUiThread { showApkInstallPrompt(apkUrl) }
        } else {
            runOnUiThread { showCodeEntry() }
        }
    }

    private fun extractApkUrl(payload: String): String? {
        val data = try { java.util.Base64.getUrlDecoder().decode(payload.substring(5)) } catch (_: Exception) { return null }
        if (data.size <= 28) return null
        val ciphertext = data.copyOfRange(28, data.size)
        return try {
            val key = SettingsExport.deriveKey("000000", data.copyOfRange(0, 16))
            val iv = data.copyOfRange(16, 28)
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(key, "AES"), javax.crypto.spec.GCMParameterSpec(128, iv))
            val decompressed = inflateDeflate(cipher.doFinal(ciphertext))
            val json = org.json.JSONObject(decompressed.toString("UTF-8"))
            val url = json.optString("apkUrl", null)
            if (!url.isNullOrEmpty() && java.net.URI(url).scheme == "https") url else null
        } catch (_: Exception) { null }
    }

    private fun inflateDeflate(data: ByteArray): ByteArrayOutputStream {
        val os = ByteArrayOutputStream()
        val `is` = java.io.ByteArrayInputStream(data)
        val `in` = java.util.zip.InflaterInputStream(`is`).use { src ->
            src.copyTo(os)
        }
        return os
    }

    private fun isAppInstalled(): Boolean {
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: android.content.pm.PackageManager.NameNotFoundException) { false }
    }

    private fun showApkInstallPrompt(apkUrl: String) {
        state = State.SCAN_OR_FILE
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 23, 32))
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val header = TextView(this).apply {
            text = "App not installed"
            textSize = 26f
            setTextColor(Color.rgb(255, 174, 174))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }
        root.addView(header)

        val msg = TextView(this).apply {
            text = "This device needs the Evans-HAKiosk app before settings can be imported. Download and install the APK first, then try importing again."
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }
        root.addView(msg)

        Button(this).apply {
            text = "Download APK"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(10, 28, 44))
            background = GradientDrawable().apply {
                setColor(Color.rgb(88, 181, 255))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) }
            setOnClickListener {
                try {
                    try { stopLockTask() } catch (_: Exception) { }
                    startActivity(Intent(Intent.ACTION_VIEW).apply {
                        data = android.net.Uri.parse(apkUrl)
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } catch (e: Exception) {
                    PanelLog.i("APK download failed: ${e.message}")
                    Toast.makeText(this@SettingsImportActivity, "Unable to open download link", Toast.LENGTH_LONG).show()
                }
            }
        }.also { root.addView(it) }

        Button(this).apply {
            text = "Cancel"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.rgb(88, 181, 255))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 34, 47))
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) }
            setOnClickListener { setResult(RESULT_CANCELED); finish() }
        }.also { root.addView(it) }

        setContentView(root)
    }

    private fun pickFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/octet-stream"
        }
        try {
            startActivityForResult(intent, 1)
        } catch (e: Exception) {
            PanelLog.i("Pick file failed: ${e.message}")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == Activity.RESULT_OK && data?.data != null && requestCode == 1) {
            contentResolver.openInputStream(data.data!!)?.use { stream ->
                payload = stream.readBytes().toString(Charsets.UTF_8)
                if (payload.startsWith("EHK1:")) {
                    runOnUiThread { showCodeEntry() }
                } else {
                    runOnUiThread { Toast.makeText(this, "Invalid file format", Toast.LENGTH_SHORT).show() }
                }
            }
        }
        // Resume motion service camera
        MotionService.startCamera(this)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startQRScan()
        }
    }

    private fun startAutoCloseTimer() {
        remainingSeconds = 300L
        timerRunnable = object : Runnable {
            override fun run() {
                if (remainingSeconds <= 0) {
                    setResult(RESULT_CANCELED)
                    finish()
                    return
                }
                remainingSeconds--
                timerHandler.postDelayed(this, 1000L)
            }
        }
        timerHandler.post(timerRunnable!!)
    }

    override fun onDestroy() {
        super.onDestroy()
        timerHandler.removeCallbacksAndMessages(null)
        qrScanner?.pause()
    }

    private fun dp(n: Int) = (resources.displayMetrics.density * n).toInt()
}
