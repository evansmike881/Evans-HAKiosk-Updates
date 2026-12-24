package com.evans.hakiosk

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import org.json.JSONObject

class SettingsShareActivity : Activity() {
    companion object {
        const val EXTRA_SETUP_CODE = "setup_code"
        const val EXTRA_PAYLOAD = "payload"
        const val EXTRA_APK_URL = "apk_url"
    }

    private lateinit var store: Store
    private var qrView: ImageView? = null
    private var setupCode: String = ""
    private var payload: String = ""
    private var apkUrl: String? = null
    private var isFinishingFlag = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Full-screen overlay that stays on top of the pinned kiosk screen.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        window.decorView.setOnSystemUiVisibilityChangeListener { visibility ->
            // Re-apply immersive if system hides bars
            if ((visibility and View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
                setImmersive(false)
            }
        }
        store = Store(this)
        setupCode = intent.getStringExtra(EXTRA_SETUP_CODE) ?: SettingsExport.generateSetupCode()
        payload = intent.getStringExtra(EXTRA_PAYLOAD) ?: ""
        apkUrl = intent.getStringExtra(EXTRA_APK_URL)
        val cfg = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra("config", Config::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra("config")
        } ?: Config()

        setImmersive(false)
        val scroll = ScrollView(this).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 23, 32))
            gravity = Gravity.CENTER_HORIZONTAL
        }
        scroll.addView(root)

        val header = TextView(this).apply {
            text = "Quick Setup – Share"
            textSize = 26f
            setTextColor(Color.rgb(235, 242, 250))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Show this QR code or save the file on the target tablet"
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), dp(4), dp(16), dp(16))
        }
        root.addView(subtitle)

        qrView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(500), dp(500))
                .apply { topMargin = dp(12); bottomMargin = dp(16) }
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
            val qrPayload = if (apkUrl != null && payload.isNotEmpty()) reencryptWithApkUrl(payload, setupCode, apkUrl!!) else payload
            val qrUri = toEhk1Uri(qrPayload)
            setImageBitmap(if (qrPayload.isEmpty()) createPlaceholderQR() else generateQR(qrUri))
        }
        root.addView(qrView!!)

        val codeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(16))
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 37, 51))
                cornerRadius = dp(12).toFloat()
            }
        }
        root.addView(codeCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val codeLabel = TextView(this).apply {
            text = "Setup Code"
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
        }
        codeCard.addView(codeLabel)

        val codeText = TextView(this).apply {
            text = setupCode
            textSize = 36f
            setTextColor(Color.rgb(235, 242, 250))
            gravity = Gravity.CENTER_HORIZONTAL
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(8))
        }
        codeCard.addView(codeText)

        val codeHint = TextView(this).apply {
            text = "Enter this code when importing on the target tablet"
            textSize = 13f
            setTextColor(Color.rgb(171, 188, 207))
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(4), 0, dp(8))
        }
        codeCard.addView(codeHint)

        val summaryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(12), dp(24), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 37, 51))
                cornerRadius = dp(12).toFloat()
            }
        }
        root.addView(summaryCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        val summaryLabel = TextView(this).apply {
            text = "Included settings"
            textSize = 14f
            setTextColor(Color.rgb(171, 188, 207))
            setPadding(0, dp(4), 0, dp(4))
        }
        summaryCard.addView(summaryLabel)

        val settings = listOf(
            "Home Assistant URL" to cfg.dashboard,
            "MQTT Host" to "${cfg.mqttHost}:${cfg.mqttPort}",
            "MQTT User" to cfg.mqttUser,
            "Dashboard" to cfg.dashboard,
            "Idle Mode" to cfg.idleMode,
            "Motion Camera" to if (cfg.cameraEnabled) "ON" else "OFF"
        )
        settings.forEach { (label, value) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(2), 0, dp(2))
            }
            val l = TextView(this).apply {
                text = label
                textSize = 13f
                setTextColor(Color.rgb(171, 188, 207))
                layoutParams = LinearLayout.LayoutParams(dp(140), -2)
            }
            val v = TextView(this).apply {
                text = value
                textSize = 13f
                setTextColor(Color.rgb(235, 242, 250))
                gravity = Gravity.END
            }
            row.addView(l)
            row.addView(v)
            summaryCard.addView(row)
        }

        val btnContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(16))
        }
        root.addView(btnContainer)

        Button(this).apply {
            text = "Save as file"
            isAllCaps = false
            textSize = 16f
            minHeight = dp(48)
            setTextColor(Color.rgb(10, 28, 44))
            background = GradientDrawable().apply {
                setColor(Color.rgb(88, 181, 255))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { saveAsFile() }
        }.also { btnContainer.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }) }

        Button(this).apply {
            text = "Share QR"
            isAllCaps = false
            textSize = 16f
            minHeight = dp(48)
            setTextColor(Color.rgb(88, 181, 255))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 34, 47))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { shareQR() }
        }.also { btnContainer.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }) }

        Button(this).apply {
            text = "Done"
            isAllCaps = false
            textSize = 16f
            minHeight = dp(48)
            setTextColor(Color.rgb(88, 181, 255))
            background = GradientDrawable().apply {
                setColor(Color.rgb(23, 34, 47))
                cornerRadius = dp(12).toFloat()
            }
            setOnClickListener { finish() }
        }.also { btnContainer.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }) }

        setContentView(scroll)
    }

    override fun onBackPressed() {
        // Block back gesture/button — only "Done" button closes this screen
    }

    override fun onStop() {
        super.onStop()
    }

    private fun createPlaceholderQR(): Bitmap {
        val size = dp(500)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
            val canvas = android.graphics.Canvas(this)
            val paint = android.graphics.Paint().apply {
                color = Color.rgb(235, 242, 250)
                textSize = 32f
                textAlign = android.graphics.Paint.Align.CENTER
            }
            canvas.drawColor(Color.WHITE)
            canvas.drawText("No settings to share", dp(280) / 2f, dp(280) / 2f, paint)
        }
    }

    private fun generateQR(text: String): Bitmap {
        return try {
            val writer = com.google.zxing.qrcode.QRCodeWriter()
            val hints = mapOf<com.google.zxing.EncodeHintType, Any>(
                com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
                com.google.zxing.EncodeHintType.MARGIN to 4,
            )
            val size = dp(500)
            val bitMatrix = writer.encode(text, BarcodeFormat.QR_CODE, size, size, hints)
            val encoder = BarcodeEncoder()
            val bitmap = encoder.createBitmap(bitMatrix)
            if (bitmap.width != size || bitmap.height != size) {
                Bitmap.createScaledBitmap(bitmap, size, size, true)
            } else bitmap
        } catch (e: Exception) {
            android.util.Log.w("Evans-HAKiosk", "QR generation failed via BarcodeEncoder: ${e.message}")
            bitMatrixToBitmap(text) ?: createPlaceholderQR()
        }
    }

    private fun bitMatrixToBitmap(text: String): Bitmap? {
        return try {
            val writer = com.google.zxing.qrcode.QRCodeWriter()
            val hints = mapOf<com.google.zxing.EncodeHintType, Any>(
                com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
                com.google.zxing.EncodeHintType.MARGIN to 4,
            )
            val size = dp(500)
            val bitMatrix = writer.encode(text, BarcodeFormat.QR_CODE, size, size, hints)
            val matrixSize = bitMatrix.width
            val bm = Bitmap.createBitmap(matrixSize, matrixSize, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bm)
            val paint = android.graphics.Paint()
            paint.color = Color.BLACK
            for (x in 0 until matrixSize) {
                for (y in 0 until matrixSize) {
                    if (bitMatrix.get(x, y)) {
                        canvas.drawRect(x.toFloat(), y.toFloat(), (x + 1).toFloat(), (y + 1).toFloat(), paint)
                    }
                }
            }
            if (bm.width != size || bm.height != size) {
                Bitmap.createScaledBitmap(bm, size, size, true)
            } else bm
        } catch (e: Exception) {
            android.util.Log.w("Evans-HAKiosk", "QR generation failed via BitMatrix: ${e.message}")
            null
        }
    }

    private fun bitMatrixToQR(text: String): Bitmap {
        return bitMatrixToBitmap(text) ?: createPlaceholderQR()
    }

    private fun saveAsFile() {
        val fileName = "evans-hakiosk-${System.currentTimeMillis()}.ehk"
        val dir = java.io.File(cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        val file = java.io.File(dir, fileName)
        file.writeText(payload)
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", file)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Setup code: $setupCode")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(share, "Save settings file"))
        } catch (e: Exception) {
            PanelLog.i("Save file failed: ${e.message}")
        }
    }

    private fun shareQR() {
        val dir = java.io.File(cacheDir, "qr")
        if (!dir.exists()) dir.mkdirs()
        val file = java.io.File(dir, "qr-${System.currentTimeMillis()}.png")
        (qrView?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.compress(
            Bitmap.CompressFormat.PNG, 90, java.io.FileOutputStream(file)
        )
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", file)
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Setup code: $setupCode")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(share, "Share QR code"))
        } catch (e: Exception) {
            PanelLog.i("Share failed: ${e.message}")
        }
    }

    private fun dp(n: Int) = (resources.displayMetrics.density * n).toInt()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun toEhk1Uri(payload: String): String {
        return if (payload.startsWith("EHK1:")) {
            "ehk1://${payload.substring(5)}"
        } else payload
    }

    private fun reencryptWithApkUrl(oldPayload: String, setupCode: String, newApkUrl: String): String {
        return try {
            val json = SettingsExport.parseSummaryAsJson(oldPayload) ?: return oldPayload
            val cfg = Config.fromExport(json)
            SettingsExport.encrypt(cfg, json.optString("pinHash", null), setupCode, newApkUrl)
        } catch (_: Exception) {
            oldPayload
        }
    }

    override fun setImmersive(showBars: Boolean) {
        val vis = if (showBars) {
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        } else {
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        window.decorView.systemUiVisibility = vis
    }
}
