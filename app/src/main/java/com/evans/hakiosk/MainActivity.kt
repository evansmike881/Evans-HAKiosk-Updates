package com.evans.hakiosk

import android.Manifest
import android.annotation.SuppressLint
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.graphics.Rect
import android.webkit.*
import android.widget.*
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.net.URI
import java.util.UUID
import kotlin.math.abs

class MainActivity : Activity() {
    companion object {
        private var reference: WeakReference<MainActivity>? = null
        val current get() = reference?.get()
    }
    private lateinit var store: Store
    private lateinit var root: FrameLayout
    private var web: WebView? = null
    private var dashboardRoot: FrameLayout? = null
    private var restoredWebState: Bundle? = null
    private var restoredUrl: String? = null
    private var loadedDashboardConfig = ""
    private var bridgeToken = ""
    private var bridgeFailureLogged = false
    private var bridgeFailedAttempts = 0
    private var timersSuspended = false
    private var navigationEpoch = 0
    private var expectedPageStart = false
    private var validationProbe: WebView? = null
    private val bridgeScript by lazy { assets.open("dashboard-bridge.js").bufferedReader().use { it.readText() } }
    private var offline: LinearLayout? = null
    private var dim: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private fun safeWorker(r: () -> Unit) {
        worker.execute {
            try { r() } catch (ex: Exception) {
                val msg = "${ex.javaClass.simpleName}: ${ex.message}"
                PanelLog.i("Worker exception: $msg")
                ExceptionTracker.record(ex)
                handler.post { if (!this@MainActivity.isDestroyed) Toast.makeText(this@MainActivity, "An error occurred. Check diagnostic logs.", Toast.LENGTH_LONG).show() }
            }
        }
    }
    private var retries = 0
    private var retryPending = false
    private var pageFailed = false
    private var pageReady = false
    private var retryDeferred = false
    private var settingsOpen = false
    private var requestSettingsReturn: (() -> Unit)? = null
    private var clearCacheReturn: String? = null
    private var loadedDisplayMode = ""
    private val controlFields = mutableMapOf<String, EditText>()
    private var displayModeField: Spinner? = null
    private var barsVisible: Boolean? = null
    val editingSettings get() = settingsOpen
    @Volatile var settingsAuthenticated = false; private set
    var pinVisible = false; private set
    private var kioskStarted = false
    @Volatile private var appResumed = false
    val isForeground get() = appResumed
    private var systemPrompt = false
    private var pinDialog: AlertDialog? = null
    private val settingsDialogs = mutableListOf<Dialog>()
    private val escapeGesture = EscapeGesture()
    private var downX = 0f
    private var downY = 0f
    private var versionWarning = ""
    var dashboardUrl = ""; private set
    @Volatile private var validationGeneration = 0
    private var adbConfigGeneration = 0
    private var adbConfigLoading = false
    private val retryPage = Runnable {
        retryPending = false
        if (pageFailed && !timersSuspended) loadPage(dashboardUrl, "error")
        else if (pageFailed) retryDeferred = true
    }
    private val expireSettings = Runnable {
        settingsDialogs.forEach { it.dismiss() }; settingsDialogs.clear()
        if (settingsOpen) { settingsAuthenticated = false; enterDashboard(false); showPin() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        reference = WeakReference(this); store = Store(this)
        restoredWebState = savedInstanceState?.getBundle("dashboard_state")
        restoredUrl = savedInstanceState?.getString("dashboard_url")
        setShowWhenLocked(true)
        immersive()
        val webPackage = WebView.getCurrentWebViewPackage()
        val major = webPackage?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0
        versionWarning = if (major < 100) "Warning: WebView ${webPackage?.versionName ?: "unknown"}. Home Assistant needs Chromium 100+. Update Android System WebView from the Amazon Appstore." else "WebView ${webPackage?.versionName}"
        PanelLog.i("WebView ${webPackage?.packageName} ${webPackage?.versionName}; ${Build.MANUFACTURER} ${Build.MODEL} API ${Build.VERSION.SDK_INT}")
        if (privilegedConfig(intent)) { setShowWhenLocked(true); return }
        if (store.config == null) showForm(true) else enterDashboard(true)
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent); setIntent(intent)
        if (!privilegedConfig(intent) && store.config != null && !settingsOpen) PanelService.instance?.screen?.attach(this)
    }
    private fun privilegedConfig(intent: Intent): Boolean {
        // Direct MainActivity requires signature-level DUMP. The public Launcher alias never consumes extras.
        if (intent.component?.className != MainActivity::class.java.name) return false
        val json = intent.getStringExtra("config_json") ?: return false
        intent.removeExtra("config_json")
        val generation = ++adbConfigGeneration
        adbConfigLoading = true
        validationGeneration++; destroyValidationProbe()
        newRoot().addView(TextView(this).apply { text = "Reading ADB configuration…" })
        worker.execute {
            val parsed = runCatching {
                require(json.length <= 262_144) { "ADB configuration is too large" }
                val j = JSONObject(json); val cfg = Config.from(j); cfg.validate()
                val pin = j.getString("pin")
                require(pin.matches(Regex("[0-9]{4,12}")))
                cfg to pin
            }
            handler.post {
                if (isDestroyed || isFinishing || generation != adbConfigGeneration) return@post
                adbConfigLoading = false
                parsed.onSuccess { (cfg, pin) ->
                    showForm(true, cfg)
                    validateAndSave(cfg, pin, true) { message -> Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
                }.onFailure { showForm(true); Toast.makeText(this, "Invalid ADB configuration", Toast.LENGTH_LONG).show() }
            }
        }
        return true
    }
    @Suppress("DEPRECATION")
    private fun immersive() {
        val visible = settingsOpen || pinVisible || (this::store.isInitialized && store.config == null)
        if (barsVisible != visible) { KioskPolicy(this).settingsBars(visible); barsVisible = visible }
        if (visible) { window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE; return }
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) immersive() }
    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()
    private fun newRoot(): FrameLayout {
        root = FrameLayout(this).apply { setBackgroundColor(Color.rgb(15, 23, 32)) }; setContentView(root); return root
    }
    private fun destroyWeb() {
        handler.removeCallbacks(retryPage); retryPending = false
        bridgeToken = ""; CookieManager.getInstance().flush()
        web?.let { w -> w.pauseTimers(); w.removeJavascriptInterface("EvansKioskBridge"); (w.parent as? ViewGroup)?.removeView(w); w.stopLoading(); w.destroy() }
        web = null; timersSuspended = false
    }
    private fun enterDashboard(lock: Boolean) {
        settingsAuthenticated = false; settingsOpen = false; handler.removeCallbacks(expireSettings)
        requestSettingsReturn = null
        hideKeyboard(); controlFields.clear(); displayModeField = null; immersive()
        val cfg = store.config ?: return
        if (web == null || dashboardRoot == null) {
            newRoot(); dashboardRoot = root; pageReady = false; pageFailed = false; retries = 0
            dashboardUrl = restoredUrl ?: cfg.dashboard
            createWeb()
            offline = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.rgb(15, 23, 32))
            addView(TextView(this@MainActivity).apply { text = "Connecting to Home Assistant…"; textSize = 24f; gravity = Gravity.CENTER })
                addView(Button(this@MainActivity).apply { text = "Retry now"; setOnClickListener { reloadDashboard("error/manual retry") } })
            }.also { root.addView(it, FrameLayout.LayoutParams(-1, -1)) }
            dim = View(this).apply {
                setBackgroundColor(Color.BLACK); visibility = View.GONE; isClickable = false; isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }.also { root.addView(it, FrameLayout.LayoutParams(-1, -1)) }
            val state = restoredWebState; restoredWebState = null; restoredUrl = null
            if (state != null && web?.restoreState(state) != null) PanelDiagnostics.record(this, "reload: activity-recreated (restore WebView history)")
            else loadPage(dashboardUrl, if (state == null) "initial" else "activity-recreated")
            loadedDashboardConfig = cfg.dashboard
            loadedDisplayMode = cfg.displayMode
        } else {
            root = dashboardRoot!!; setContentView(root)
            if (loadedDashboardConfig != cfg.dashboard) { loadedDashboardConfig = cfg.dashboard; navigate(cfg.dashboard, "settings dashboard change") }
            if (loadedDisplayMode != cfg.displayMode) { loadedDisplayMode = cfg.displayMode; applyDisplayMode() }
        }
        if (lock || !kioskStarted) { KioskPolicy(this).apply(this); kioskStarted = true }
        barsVisible = null; immersive()
        startForegroundService(Intent(this, PanelService::class.java))
        DailyReceiver.schedule(this)
        PanelService.instance?.screen?.attach(this)
        if (appResumed) startCameraFromForeground()
    }
    @SuppressLint("SetJavaScriptEnabled")
    private fun createWeb() {
        bridgeToken = UUID.randomUUID().toString()
        web = WebView(this).apply {
            settings.javaScriptEnabled = true; settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false; settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptCookie(true)
            addJavascriptInterface(DashboardBridge(), "EvansKioskBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url.toString()
                    if (!Config.allowedUrl(url)) return true
                    val cfg = store.config ?: return false
                    if (request.isForMainFrame && DisplayUrls.sameHost(cfg.dashboard, url)) {
                        val target = DisplayUrls.apply(cfg.dashboard, cfg.displayMode, url, clearCacheReturn != null)
                        if (target != url) { loadPage(target, "frontend/navigation", clearCacheReturn != null); return true }
                    }
                    return false
                }
                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    if (!expectedPageStart && url != "about:blank") PanelDiagnostics.record(this@MainActivity, "reload: frontend/navigation")
                    expectedPageStart = false
                    pageFailed = false; pageReady = false; bridgeToken = UUID.randomUUID().toString(); bridgeFailureLogged = false; bridgeFailedAttempts = 0
                }
                override fun onPageFinished(view: WebView, url: String?) {
                    if (!pageFailed && url != "about:blank") {
                        retries = 0; pageReady = true; offline?.visibility = View.GONE; CookieManager.getInstance().flush()
                        dashboardUrl = url ?: dashboardUrl
                        clearCacheReturn?.let { target -> clearCacheReturn = null; loadPage(target, "clear kiosk cache restore"); return }
                        PanelService.instance?.pagePathChanged(DashboardRoutes.path(dashboardUrl))
                        refreshDashboardViews()
                        if (PanelService.instance?.screen?.shouldSuspendTimers == true) pauseAfterLongOff()
                    }
                }
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) pageError("load error ${error.errorCode}") }
                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) { if (request.isForMainFrame) pageError("HTTP ${response.statusCode}") }
                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) { handler.cancel(); pageError("TLS certificate rejected") }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    PanelLog.i("WebView renderer terminated (crashed=${detail.didCrash()}); recreating")
                    (view.parent as? ViewGroup)?.removeView(view)
                    handler.post {
                        if (!isFinishing) {
                            destroyWeb(); createWeb(); offline?.bringToFront(); dim?.bringToFront()
                            loadPage(dashboardUrl, "render-gone (crashed=${detail.didCrash()})")
                        }
                    }
                    return true
                }
            }
        }.also { (dashboardRoot ?: root).addView(it, 0, FrameLayout.LayoutParams(-1, -1)) }
    }
    private fun pageError(reason: String) {
        pageFailed = true; pageReady = false; offline?.visibility = View.VISIBLE
        (offline?.getChildAt(0) as? TextView)?.text = "Home Assistant is offline\nRetrying automatically…"
        PanelLog.i("Dashboard $reason; scheduling exponential retry")
        if (!retryPending) {
            retryPending = true
            handler.postDelayed(retryPage, (1000L shl retries.coerceAtMost(8)).coerceAtMost(300_000)); retries++
        }
    }
    fun networkLost() { PanelLog.i("Network lost; preserving HA document and allowing frontend websocket recovery") }
    fun networkRestored() {
        if (pageFailed) { retries = 0; handler.removeCallbacks(retryPage); retryPending = false; pageError("error/network restored") }
        else { PanelLog.i("Network restored; no dashboard reload"); refreshDashboardViews() }
    }
    private fun loadPage(url: String, reason: String, clearCache: Boolean = false) {
        val w = web ?: return
        val cfg = store.config ?: return
        val target = DisplayUrls.apply(cfg.dashboard, cfg.displayMode, url, clearCache)
        ++navigationEpoch
        expectedPageStart = true
        handler.removeCallbacks(retryPage); retryPending = false; retryDeferred = false
        pageReady = false; pageFailed = false; dashboardUrl = target
        w.onResume(); w.resumeTimers(); timersSuspended = false
        PanelDiagnostics.record(this, "reload: $reason")
        w.loadUrl(target)
    }
    fun reloadDashboard(reason: String = "MQTT command") { loadPage(dashboardUrl, reason) }
    fun reloadHome(reason: String) { store.config?.let { loadPage(it.dashboard, reason) } }
    fun applyDisplayMode() {
        val cfg = store.config ?: return
        loadedDisplayMode = cfg.displayMode
        if (DisplayUrls.sameHost(cfg.dashboard, dashboardUrl)) loadPage(dashboardUrl, "display mode")
    }
    fun clearKioskCache() {
        val cfg = store.config ?: return
        val current = dashboardUrl.takeIf { DisplayUrls.sameHost(cfg.dashboard, it) } ?: cfg.dashboard
        clearCacheReturn = DisplayUrls.strip(current)
        loadPage(current, "clear kiosk cache", clearCache = true)
    }
    fun navigate(url: String, reason: String = "navigation") {
        if (!Config.allowedUrl(url)) return
        val w = web ?: return
        val cfg = store.config ?: return
        val r = DashboardRoutes(cfg.dashboard)
        val target = DisplayUrls.apply(cfg.dashboard, cfg.displayMode, url)
        val request = ++navigationEpoch
        if (!pageFailed && pageReady && r.onDashboard(dashboardUrl) && r.onDashboard(target)) {
            val quoted = JSONObject.quote(target)
            w.evaluateJavascript("(function(){return !!(window.__evansKiosk && window.__evansKiosk.navigate($quoted));})()") { result ->
                if (request != navigationEpoch || web !== w) return@evaluateJavascript
                if (result == "true") { dashboardUrl = target; PanelService.instance?.pagePathChanged(DashboardRoutes.path(target)) }
                else loadPage(target, reason)
            }
        } else loadPage(target, reason)
    }
    fun pauseAfterLongOff() {
        if (PanelService.instance?.screen?.shouldSuspendTimers != true || timersSuspended) return
        web?.onPause(); web?.pauseTimers(); timersSuspended = true
        PanelLog.i("Display off; WebView timers paused, document retained")
    }
    fun trimDashboardMemory() {
        // clearCache(false) frees memory without deleting persisted login/session data.
        web?.clearCache(false)
        if (PanelService.instance?.screen?.shouldSuspendTimers == true) pauseAfterLongOff()
        PanelLog.i("Low memory: trimmed WebView memory cache; active dashboard timers preserved")
    }
    fun showSleeping(displayOff: Boolean = false) {
        if (settingsOpen || pinVisible || store.config == null) return
        dim?.visibility = View.VISIBLE
        window.attributes = window.attributes.apply { screenBrightness = (store.config?.dimBrightness ?: 1) / 255f }
        setTurnScreenOn(false)
        if (displayOff) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
    fun showAwake() {
        setShowWhenLocked(true); setTurnScreenOn(true)
        dim?.visibility = View.GONE; window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        applyBrightness(); web?.onResume(); web?.resumeTimers()
        timersSuspended = false
        // Only an existing main-frame error may schedule recovery. Healthy wake never loads a URL.
        if (retryDeferred && pageFailed) { retryDeferred = false; pageError("error recovery after timer resume") }
    }
    fun refreshDashboardViews() {
        val cfg = store.config ?: return
        val r = DashboardRoutes(cfg.dashboard)
        val w = web ?: return
        if (!pageReady || !r.sameOrigin(w.url ?: dashboardUrl)) return
        val options = JSONObject().put("token", bridgeToken).put("origin", r.origin).put("root", r.rootPath)
            .put("urlPath", r.lovelaceUrlPath ?: JSONObject.NULL)
        w.evaluateJavascript(bridgeScript + "\nwindow.evansKioskInstall($options);", null)
    }
    private fun validBridge(token: String): Boolean {
        val cfg = store.config ?: return false
        return token.isNotEmpty() && token == bridgeToken && DashboardRoutes(cfg.dashboard).sameOrigin(web?.url ?: "")
    }
    private inner class DashboardBridge {
        @JavascriptInterface fun viewsReceived(token: String, json: String) {
            if (json.length > 262_144) return
            handler.post {
                if (!validBridge(token)) return@post
                try {
                    val r = DashboardRoutes(store.config!!.dashboard)
                    val views = r.parseConfig(JSONObject(json))
                    PanelService.instance?.autoViewsReceived(r.scope, views) ?: run {
                        val array = org.json.JSONArray().apply { views.forEach { put(it.json()) } }
                        store.prefs.edit().putString("auto_views_scope", r.scope).putString("auto_views", array.toString()).apply()
                    }
                    bridgeFailureLogged = false
                } catch (_: Exception) { logViewsFailure() }
            }
        }
        @JavascriptInterface fun pathChanged(token: String, path: String) {
            if (path.length > 8192 || !path.startsWith('/') || path.startsWith("//")) return
            handler.post {
                if (!validBridge(token)) return@post
                val r = DashboardRoutes(store.config!!.dashboard)
                if (r.validPath(path)) dashboardUrl = r.url(path)
                PanelService.instance?.pagePathChanged(path)
            }
        }
        @JavascriptInterface fun fetchFailed(token: String) { handler.post { if (validBridge(token)) { bridgeFailedAttempts++; logViewsFailure() } } }
        @JavascriptInterface fun viewsRecovered(token: String) { handler.post { if (validBridge(token)) { val n = bridgeFailedAttempts; bridgeFailedAttempts = 0; PanelLog.i("HA view fetch recovered after $n attempt(s)") } } }
    }
    private fun logViewsFailure() {
        if (!bridgeFailureLogged) { PanelLog.i("HA view fetch unavailable (login/offline/config); keeping saved options"); bridgeFailureLogged = true }
    }
    fun applyBrightness() {
        if (settingsOpen || PanelService.instance?.screen?.awake != false)
            window.attributes = window.attributes.apply { screenBrightness = ((store.config?.brightness ?: 160).coerceAtLeast(1) / 255f) }
    }
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (settingsOpen && event.actionMasked == MotionEvent.ACTION_DOWN) {
            val field = currentFocus as? EditText
            val bounds = Rect()
            if (field != null && field.getGlobalVisibleRect(bounds) && !bounds.contains(event.rawX.toInt(), event.rawY.toInt())) hideKeyboard()
        }
        if (store.config != null && !settingsOpen && !pinVisible && event.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = event.x; downY = event.y; PanelService.instance?.screen?.touch()
        } else if (settingsOpen && event.actionMasked == MotionEvent.ACTION_DOWN) PanelService.instance?.onTouch()
        val result = super.dispatchTouchEvent(event) // Every event reaches the dashboard, including all five escape taps.
        if (!settingsOpen && !pinVisible && event.actionMasked == MotionEvent.ACTION_UP && store.config != null) {
            val slop = ViewConfiguration.get(this).scaledTouchSlop
            if (abs(event.x - downX) <= slop && abs(event.y - downY) <= slop && event.eventTime - event.downTime <= 600 &&
                escapeGesture.tap(event.x, event.y, root.width, root.height, dp(48), store.config!!.escapeCorner, SystemClock.elapsedRealtime())) handler.post { showPin() }
        }
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) escapeGesture.reset()
        return result
    }
    @Deprecated("Native back is intercepted for kiosk")
    override fun onBackPressed() {
        if (store.config == null) return
        if (settingsAuthenticated) { requestSettingsReturn?.invoke() ?: run { enterDashboard(false); PanelService.instance?.screen?.sleep() } } else showPin()
    }
    private fun showPin() {
        if (pinVisible || store.config == null) return
        pinVisible = true; PanelService.instance?.screen?.wake(); hideKeyboard(); immersive()
        var enteredPin = ""
        val field = TextView(this).apply { textSize = 26f; gravity = Gravity.CENTER; text = "PIN" }
        val status = TextView(this).apply { text = "5 incorrect attempts lock entry for 5 minutes." }
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(8), dp(24), dp(8)); addView(field); addView(status) }
        listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫")).forEach { digits ->
            val row = LinearLayout(this)
            digits.forEach { digit ->
                if (digit.isEmpty()) {
                    row.addView(ImageView(this).apply { setImageResource(android.R.drawable.presence_offline); alpha = 0f }, LinearLayout.LayoutParams(0, dp(48), 1f))
                } else row.addView(Button(this).apply {
                    text = digit; setOnClickListener {
                        enteredPin = when (digit) { "⌫" -> enteredPin.dropLast(1); else -> (enteredPin + digit).take(12) }
                        field.text = "•".repeat(enteredPin.length).ifEmpty { "PIN" }
                    }
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            layout.addView(row)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Unlock Settings").setView(layout).setNegativeButton("Cancel", null).setPositiveButton("Unlock", null).create()
        pinDialog = dialog
        dialog.setOnDismissListener { pinVisible = false; pinDialog = null; immersive() }
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val gate = store.gate(); val now = System.currentTimeMillis()
                if (gate.remaining(now) > 0) { status.text = "Locked for ${(gate.remaining(now) + 999) / 1000} seconds"; return@setOnClickListener }
                val entered = enteredPin; enteredPin = ""; field.text = "PIN"; val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE); button.isEnabled = false
                worker.execute {
                    val correct = PinHash.verify(entered, store.pin)
                    val allowed = gate.attempt(correct, System.currentTimeMillis()); store.saveGate(gate)
                    handler.post {
                        button.isEnabled = true
                        if (allowed && appResumed && pinVisible && !isFinishing) { dialog.dismiss(); settingsAuthenticated = true; showForm(false) }
                        else status.text = if (gate.remaining(System.currentTimeMillis()) > 0) "Locked for 5 minutes" else "Incorrect PIN · ${5 - gate.failures} attempts remaining"
                    }
                }
            }
        }
        dialog.show()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        dialog.window?.decorView?.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    private fun showForm(first: Boolean, initial: Config? = null) {
        if (!first && !settingsAuthenticated) { showPin(); return }
        validationGeneration++; destroyValidationProbe(); settingsOpen = true; kioskStarted = false; newRoot()
        controlFields.clear(); requestSettingsReturn = null; immersive()
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 0.65f }
        if (!first) { handler.removeCallbacks(expireSettings); handler.postDelayed(expireSettings, 5 * 60_000) }
        val cfg = initial ?: store.config ?: Config()
        val ui = SettingsLayout(this, if (first) "Set up Evans-HAKiosk" else "Settings", if (first) "Start with Dashboard, Connection and Security. Save when you’re ready." else "${cfg.deviceName} · Changes take effect when you save.")
        root.addView(ui.root, FrameLayout.LayoutParams(-1, -1))
        val tracked = mutableListOf<() -> String>()
        fun input(parent: LinearLayout, page: LinearLayout, title: String, value: String, secret: Boolean = false, numeric: Boolean = false, url: Boolean = false): EditText {
            ui.label(parent, title)
            return EditText(this).apply {
                setText(value); isSingleLine = true
                inputType = when {
                    secret && numeric -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
                    secret -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                    numeric -> InputType.TYPE_CLASS_NUMBER
                    url -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                    else -> InputType.TYPE_CLASS_TEXT
                }
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            }.also { field -> parent.addView(field); ui.register(field, page); tracked += { field.text.toString() } }
        }
        fun choice(parent: LinearLayout, title: String, options: List<String>, selected: Int): Spinner {
            ui.label(parent, title)
            return Spinner(this).apply {
                minimumHeight = dp(48); adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, options)
                setSelection(selected.coerceAtLeast(0))
            }.also { spinner -> parent.addView(spinner); tracked += { spinner.selectedItemPosition.toString() } }
        }
        fun toggle(parent: LinearLayout, title: String, value: Boolean): Switch = Switch(this).apply {
            text = title; isChecked = value; minHeight = dp(52); setPadding(0, dp(8), 0, dp(8))
        }.also { field -> parent.addView(field); tracked += { field.isChecked.toString() } }
        fun action(parent: LinearLayout, title: String, danger: Boolean = false, run: () -> Unit) = ui.button(parent, title, danger = danger) { if (first || settingsAuthenticated) run() }
        fun number(field: EditText, name: String, range: IntRange): Int {
            val n = field.text.toString().toIntOrNull()
            if (n == null || n !in range) ui.error(field, "$name must be ${range.first}–${range.last}.")
            return n
        }

        val dashboardPage = ui.page("Dashboard", "Choose the Home Assistant page and how it appears.")
        val homeCard = ui.card(dashboardPage, "Home dashboard", "Used at startup and whenever the tablet returns home.")
        val dashboard = input(homeCard, dashboardPage, "Home Assistant dashboard URL", cfg.dashboard, url = true)
        dashboard.hint = "http://homeassistant.local:8123/wall-tablet/home"
        controlFields["dashboard"] = dashboard
        val displayMode = choice(homeCard, "Display mode", DisplayUrls.modes, DisplayUrls.modes.indexOf(cfg.displayMode))
        displayModeField = displayMode
        ui.note(homeCard, "Hide sidebar, Hide header and Kiosk need the Home Assistant kiosk-mode plugin.")
        val returnHome = input(homeCard, dashboardPage, "Return home after (seconds)", cfg.returnHomeSeconds.toString(), numeric = true)
        ui.note(homeCard, "Time since the last touch. Set 0 to stay on the current page.")
        val viewsCard = ui.card(dashboardPage, "Dashboard views", "View names are read automatically from Home Assistant.")
        val viewAdvanced = ui.advanced(viewsCard, "Override the automatic view list", cfg.manualViews.isNotBlank())
        ui.note(viewAdvanced, "Optional: one Name=/dashboard/path per line. Leave blank for automatic views.")
        val manualViews = EditText(this).apply {
            setText(cfg.manualViews); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3; gravity = Gravity.TOP; hint = "Home=/wall-tablet/home\nLights=/wall-tablet/lights"
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        }.also { viewAdvanced.addView(it); ui.register(it, dashboardPage); tracked += { it.text.toString() } }
        if (!first) action(viewsCard, "Clear kiosk-mode cache") { clearKioskCache(); ui.message("Kiosk-mode cache refresh requested. Your saved display mode will be restored.") }

        val screenPage = ui.page("Screen & wake", "Set brightness and what happens when the tablet is idle.")
        val brightnessCard = ui.card(screenPage, "Brightness")
        val brightness = input(brightnessCard, screenPage, "Normal brightness (0–255)", cfg.brightness.toString(), numeric = true)
        val dimBrightness = input(brightnessCard, screenPage, "Dim brightness (1–255)", cfg.dimBrightness.toString(), numeric = true)
        val idleCard = ui.card(screenPage, "When idle")
        val mode = choice(idleCard, "Idle mode", listOf("Dim — touch to wake", "Off — dim, then switch display off"), if (cfg.idleMode == "off") 1 else 0)
        val idle = input(idleCard, screenPage, "Dim after (seconds)", cfg.dimAfterSeconds.toString(), numeric = true)
        val offAfter = input(idleCard, screenPage, "Switch off after dimming (seconds)", cfg.offAfterSeconds.toString(), numeric = true)
        ui.note(idleCard, "Dim: touch the screen to wake. Off: requires screen-control permission; wake with Home Assistant, motion or the power button. Set switch-off time to 0 to keep the display dimmed.")
        controlFields["dim_after"] = idle; controlFields["off_after"] = offAfter; controlFields["dim_brightness"] = dimBrightness
        mode.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { offAfter.isEnabled = position == 1; offAfter.alpha = if (position == 1) 1f else 0.45f; ui.refreshIme() }
        }
        if (!first) {
            val background = ui.card(screenPage, "Reliable background connection")
            val exempt = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
            ui.note(background, if (exempt) "Battery optimisation exemption is enabled." else "Allow background operation to help Home Assistant keep the tablet connected while the screen is off.")
            action(background, "Open battery optimisation settings") { leaveLockTaskForSystemPrompt(); openSystemIntent(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) }
        }

        val motionPage = ui.page("Motion", "Optionally use the front camera to wake the screen. Images stay on the tablet.")
        val motionCard = ui.card(motionPage, "Camera motion detection")
        val camera = toggle(motionCard, "Wake the screen when motion is detected", cfg.cameraEnabled)
        ui.note(motionCard, "Off by default. Enabling motion needs camera permission and uses more battery.")
        val schedule = ui.card(motionPage, "Active hours", "Use 24-hour times, for example 07:00. Set both times the same for all day.")
        val start = input(schedule, motionPage, "Start time", cfg.cameraStart)
        val end = input(schedule, motionPage, "End time", cfg.cameraEnd)
        val tuning = ui.advanced(motionPage, "Advanced motion sensitivity")
        ui.note(tuning, "Lower difference thresholds are more sensitive. More consecutive detections reduce false wakes.")
        val threshold = input(tuning, motionPage, "Difference threshold (0.1–255)", cfg.motionThreshold.toString())
        threshold.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        val hits = input(tuning, motionPage, "Consecutive detections (1–20)", cfg.motionHits.toString(), numeric = true)
        val warmup = input(tuning, motionPage, "Exposure warmup (0–30000 ms)", cfg.warmupPeriodMs.toString(), numeric = true)

        val connectionPage = ui.page("Connection", "Connect this tablet to Home Assistant through your MQTT broker.")
        val deviceCard = ui.card(connectionPage, "Tablet identity", "This name appears in Home Assistant. Renaming preserves the tablet’s entities and history.")
        val deviceName = input(deviceCard, connectionPage, "Device name", cfg.deviceName)
        val brokerCard = ui.card(connectionPage, "MQTT broker")
        val host = input(brokerCard, connectionPage, "Host or IP address", cfg.mqttHost, url = true)
        val port = input(brokerCard, connectionPage, "Port", cfg.mqttPort.toString(), numeric = true)
        val user = input(brokerCard, connectionPage, "Username (if required)", cfg.mqttUser)
        val password = input(brokerCard, connectionPage, "Password (if required)", cfg.mqttPassword, secret = true)
        val tls = toggle(brokerCard, "Use a secure TLS connection", cfg.mqttTls)
        ui.note(brokerCard, "Common ports: 1883 without TLS, 8883 with TLS. TLS requires a trusted certificate.")

        val updatePage = ui.page("Updates", "Check and install updates for Evans-HAKiosk.")
        val updateCard = ui.card(updatePage, "App version", "Installed: ${BuildConfig.VERSION_NAME}")
        if (!first) {
            val manager = UpdateManager(this)
            val releaseText = ui.note(updateCard, "")
            val install = action(updateCard, "Install update") { manager.install(this@MainActivity) { if (settingsAuthenticated) ui.message(it) } }
            fun updateDetails(message: String = "", showStatus: Boolean = true) {
                val release = manager.latest()
                val failed = message.startsWith("Update check failed")
                releaseText.text = (if (release == null) "No update check saved yet." else "Latest available: ${release.version}\n\n${release.notes}") +
                    (if (failed) "\n\n$message" else "")
                install.visibility = if (manager.availableState() == "yes") View.VISIBLE else View.GONE
                if (showStatus && message.isNotBlank()) ui.message(if (failed) "Update check failed. See the details in Updates." else message, failed)
            }
            updateDetails(store.prefs.getString("update_error", "").orEmpty(), showStatus = false)
            action(updateCard, "Check for updates now") { manager.check { if (settingsAuthenticated) updateDetails(it) } }
        } else ui.note(updateCard, "After setup, check for updates here and install when you’re ready.")
        val auto = toggle(updateCard, "Check automatically each day at 03:00", cfg.autoUpdate)
        ui.note(updateCard, "Checks use the tablet’s local time. Installation always needs your request.")
        val feed = ui.advanced(updatePage, "Advanced: update source")
        val updateUrl = input(feed, updatePage, "Update manifest URL (HTTPS)", cfg.updateUrl, url = true)
        action(feed, "Use the Evans-HAKiosk update feed") { updateUrl.setText(Config.DEFAULT_UPDATE_URL); ui.message("Official update feed selected. Save changes to apply it.") }

        val securityPage = ui.page("Security", "Manage the Settings PIN, escape gesture and kiosk permissions.")
        val pinCard = ui.card(securityPage, if (first) "Create a Settings PIN" else "Settings PIN", "Use 4–12 digits. Five incorrect attempts lock entry for five minutes.")
        val pinBody = if (first) pinCard else ui.advanced(pinCard, "Change PIN")
        val pin = input(pinBody, securityPage, if (first) "PIN" else "New PIN (leave blank to keep current)", "", secret = true, numeric = true)
        val pinAgain = input(pinBody, securityPage, "Repeat PIN", "", secret = true, numeric = true)
        val escapeCard = ui.card(securityPage, "Open Settings", "Tap the chosen corner five times within three seconds, then enter your PIN.")
        val corners = listOf("top-left", "top-right", "bottom-left", "bottom-right")
        val corner = choice(escapeCard, "Escape corner", listOf("Top left", "Top right", "Bottom left", "Bottom right"), corners.indexOf(cfg.escapeCorner))
        val permissions = ui.card(securityPage, "Kiosk permissions", "Current level: ${KioskPolicy(this).level}")
        ui.note(permissions, when {
            KioskPolicy(this).owner -> "Full kiosk control is enabled, including silent updates and boot launch."
            KioskPolicy(this).active -> "Screen control is enabled. Full lockdown and silent updates need optional device-owner setup through ADB."
            else -> "Basic mode uses Android screen pinning. Enable screen control below to allow real screen-off. Full lockdown is an optional ADB setup."
        })
        if (!KioskPolicy(this).active) action(permissions, "Enable screen control") {
            leaveLockTaskForSystemPrompt()
            openSystemIntent(Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, KioskPolicy(this).admin)
                .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Allow Evans-HAKiosk to switch the display fully off."))
        }
        if (!first) {
            val kioskActions = ui.advanced(securityPage, "Advanced kiosk actions")
            if (KioskPolicy(this).owner) {
                action(kioskActions, "Restore hidden Amazon apps") { KioskPolicy(this).setAmazonHidden(false); ui.message("Restore requested. Check the diagnostic logs for the result.") }
                action(kioskActions, "Remove device owner", danger = true) {
                    settingsDialogs.add(AlertDialog.Builder(this).setTitle("Remove device owner?").setMessage("Restores hidden apps and system controls. ADB is required to enable device owner again.")
                        .setNegativeButton("Cancel", null).setPositiveButton("Remove") { _, _ -> if (settingsAuthenticated) { KioskPolicy(this).removeOwner(this); kioskStarted = false; showForm(false) } }.show())
                }
            }
            action(kioskActions, "Exit kiosk", danger = true) {
                try { stopLockTask() } catch (_: Exception) {}
                kioskStarted = false; settingsAuthenticated = false
                stopService(Intent(this, PanelService::class.java)); stopService(Intent(this, MotionService::class.java)); finishAndRemoveTask()
            }
        }
        val quickPage = ui.page("Quick setup", "Share settings to another tablet or import from a shared file.")
        if (!first) {
            val shareCard = ui.card(quickPage, "Share from this tablet")
            val shareCode = ui.note(shareCard, "")
            action(shareCard, "Generate share code") {
                safeWorker {
                    val cfg = store.config ?: Config()
                    val pinHash = if (store.pin.matches(Regex("[0-9]{4,12}"))) PinHash.create(store.pin) else null
                    val code = SettingsExport.generateSetupCode()
                    val updateUrl = store.config?.updateUrl.orEmpty()
                    val apkUrl = if (updateUrl.isNotEmpty()) {
                        try {
                            val u = java.net.URI(updateUrl)
                            u.toURL().toString().replace("latest/download/latest.json", "latest/download/Evans-HAKiosk.apk")
                        } catch (_: Exception) { null }
                    } else null
                    val payload = SettingsExport.encrypt(cfg, pinHash, code, apkUrl)
                    handler.post {
                        kioskStarted = false
                        settingsAuthenticated = false
                        try { stopLockTask() } catch (_: Exception) {}
                        val intent = Intent(this@MainActivity, SettingsShareActivity::class.java).apply {
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            putExtra(SettingsShareActivity.EXTRA_SETUP_CODE, code)
                            putExtra(SettingsShareActivity.EXTRA_PAYLOAD, payload)
                            putExtra(SettingsShareActivity.EXTRA_APK_URL, apkUrl)
                        }
                        startActivity(intent)
                    }
                }
            }
            val importCard = ui.card(quickPage, "Import to this tablet")
            action(importCard, "Import settings") {
                val intent = Intent(this@MainActivity, SettingsImportActivity::class.java)
                startActivityForResult(intent, 3)
            }
            ui.note(importCard, "Importing will replace current settings. A new 6-digit code is generated for each share.")
        } else {
            val quickCard = ui.card(quickPage, "Quick setup")
            ui.note(quickCard, "After setup, use Quick setup to copy settings to another tablet without retyping.")
        }

        val aboutPage = ui.page("About & logs", "Version information and tools to help diagnose tablet problems.")
        val aboutCard = ui.card(aboutPage, "Evans-HAKiosk", "Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}")
        ui.note(aboutCard, "${Build.MANUFACTURER} ${Build.MODEL}\nAndroid API ${Build.VERSION.SDK_INT}\n$versionWarning")
        ui.note(aboutCard, "Home Assistant login stays in the dashboard’s cookies. Camera images are never saved or sent.")
        if (!first) action(aboutCard, "View diagnostic logs") {
            val logs = TextView(this).apply { text = PanelLog.read(); textSize = 12f; setTextIsSelectable(true); setPadding(dp(16), dp(8), dp(16), dp(8)) }
            settingsDialogs.add(AlertDialog.Builder(this).setTitle("Evans-HAKiosk logs").setView(ScrollView(this).apply { addView(logs) }).setPositiveButton("Close", null).show())
        }
        if (!first) action(aboutCard, "Export diagnostic logs") {
            safeWorker {
                val exported = runCatching { PanelLog.export(this) }
                handler.post {
                    if (isDestroyed || !settingsAuthenticated) return@post
                    exported.onSuccess { file ->
                        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", file)
                        val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        share.clipData = ClipData.newRawUri("Diagnostic logs", uri)
                        leaveLockTaskForSystemPrompt(); openSystemIntent(Intent.createChooser(share, "Export diagnostic logs"))
                    }.onFailure { ui.message("Unable to export logs", error = true) }
                }
            }
        }
        val baseline = tracked.map { it() }
        var saving = false
        if (!first) {
            val returnToDashboard: () -> Unit = {
                if (saving) ui.message("Checking connections. Please wait before leaving Settings.")
                else if (tracked.map { it() } != baseline) settingsDialogs.add(AlertDialog.Builder(this@MainActivity).setTitle("Discard unsaved changes?")
                    .setMessage("Your saved settings will stay in use.").setNegativeButton("Keep editing", null)
                    .setPositiveButton("Discard") { _, _ -> if (settingsAuthenticated) { enterDashboard(false); PanelService.instance?.screen?.sleep() } }.show())
                else { enterDashboard(false); PanelService.instance?.screen?.sleep() }
            }
            requestSettingsReturn = returnToDashboard
            val back = Button(this).apply {
                text = "Return to dashboard"; isAllCaps = false; minHeight = dp(48)
                setOnClickListener { returnToDashboard() }
            }
            ui.footer.addView(back, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val save = Button(this).apply {
            text = if (first) "Save & start kiosk" else "Save & return"; isAllCaps = false; minHeight = dp(48)
            backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(88, 181, 255)); setTextColor(Color.rgb(10, 28, 44))
        }
        ui.footer.addView(save, LinearLayout.LayoutParams(0, -2, 1f))
        save.setOnClickListener {
            if ((!first && !settingsAuthenticated) || saving) return@setOnClickListener
            try {
                val p = pin.text.toString()
                if (p != pinAgain.text.toString()) ui.error(pinAgain, "PIN entries do not match.")
                if ((first || p.isNotEmpty()) && !p.matches(Regex("[0-9]{4,12}"))) ui.error(pin, "Enter a PIN with 4–12 digits.")
                val rawDashboard = dashboard.text.toString().trim()
                if (!Config.allowedUrl(rawDashboard)) ui.error(dashboard, "Enter a full http:// or https:// dashboard URL.")
                if (host.text.isBlank()) ui.error(host, "Enter your MQTT broker’s host or IP address.")
                if (deviceName.text.isBlank() || deviceName.text.length > 64) ui.error(deviceName, "Device name must contain 1–64 characters.")
                if (!Config.validTime(start.text.toString())) ui.error(start, "Use a 24-hour time such as 07:00.")
                if (!Config.validTime(end.text.toString())) ui.error(end, "Use a 24-hour time such as 23:00.")
                val thresholdValue = threshold.text.toString().toDoubleOrNull()
                if (thresholdValue == null || thresholdValue !in 0.1..255.0) ui.error(threshold, "Difference threshold must be 0.1–255.")
                val feedUrl = updateUrl.text.toString().trim()
                if (feedUrl.isNotEmpty() && !Config.secureUrl(feedUrl)) ui.error(updateUrl, "Update manifest URL must use HTTPS, or leave it blank.")
                val cleanDashboard = DisplayUrls.strip(rawDashboard)
                try { DashboardRoutes(cleanDashboard).parseManual(manualViews.text.toString()) } catch (e: Exception) { ui.error(manualViews, e.message ?: "Check the view list.") }
                val dimSeconds = number(idle, "Dim after", 10..3600)
                val newCfg = Config(
                    dashboard = cleanDashboard,
                    mqttHost = host.text.toString().trim(),
                    mqttPort = number(port, "MQTT port", 1..65535),
                    mqttUser = user.text.toString(),
                    mqttPassword = password.text.toString(),
                    mqttTls = tls.isChecked,
                    idleSeconds = dimSeconds,
                    idleMode = if (mode.selectedItemPosition == 1) "off" else "dim",
                    brightness = number(brightness, "Brightness", 0..255),
                    cameraEnabled = camera.isChecked,
                    motionThreshold = thresholdValue,
                    motionHits = number(hits, "Consecutive detections", 1..20),
                    cameraStart = start.text.toString(),
                    cameraEnd = end.text.toString(),
                    updateUrl = feedUrl,
                    autoUpdate = auto.isChecked,
                    deviceName = deviceName.text.toString().trim(),
                    escapeCorner = corners[corner.selectedItemPosition],
                    manualViews = manualViews.text.toString(),
                    returnHomeSeconds = number(returnHome, "Return home after", 0..86400),
                    displayMode = DisplayUrls.legacyMode(rawDashboard) ?: displayMode.selectedItem.toString(),
                    dimAfterSeconds = dimSeconds,
                    offAfterSeconds = number(offAfter, "Switch off after dimming", 0..7200),
                    dimBrightness = number(dimBrightness, "Dim brightness", 1..255),
                    warmupPeriodMs = number(warmup, "Exposure warmup", 0..30000).toLong()
                )
                newCfg.validate(); saving = true; save.isEnabled = false; hideKeyboard()
                validateAndSave(newCfg, p, first) { message ->
                    ui.message(message, !message.startsWith("Validating"))
                    if (!message.startsWith("Validating")) { saving = false; save.isEnabled = true }
                }
            } catch (e: Exception) { ui.message(e.message ?: "Check your settings and try again.", error = true); saving = false; save.isEnabled = true }
        }
        ui.select(0)
    }
    private fun hideKeyboard() {
        currentFocus?.let { getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0); it.clearFocus() }
    }
    fun savedControlsChanged(cfg: Config) {
        if (!settingsOpen) return
        mapOf("dashboard" to cfg.dashboard, "dim_after" to cfg.dimAfterSeconds.toString(), "off_after" to cfg.offAfterSeconds.toString(), "dim_brightness" to cfg.dimBrightness.toString()).forEach { (key, value) ->
            controlFields[key]?.let { if (!it.hasFocus()) it.setText(value) }
        }
        displayModeField?.setSelection(DisplayUrls.modes.indexOf(cfg.displayMode))
    }
    @SuppressLint("SetJavaScriptEnabled")
    private fun validateAndSave(cfg: Config, pin: String, first: Boolean, status: (String) -> Unit) {
        val generation = ++validationGeneration
        cfg.validate(); status("Validating dashboard and MQTT…")
        var urlOk = false; var mqttOk = false; var failed = false; var saving = false
        val probe = WebView(this)
        validationProbe = probe
        probe.settings.javaScriptEnabled = true; probe.settings.domStorageEnabled = true
        probe.settings.allowFileAccess = false; probe.settings.allowContentAccess = false
        root.addView(probe, FrameLayout.LayoutParams(1, 1))
        probe.resumeTimers()
        fun cleanup() { if (validationProbe === probe) destroyValidationProbe() }
        fun failure(message: String) {
            if (failed || saving || generation != validationGeneration) return
            failed = true; cleanup(); PanelService.cancelValidation(this); status(message); PanelLog.i("Setup validation failed: $message")
        }
        fun complete() {
            if (!urlOk || !mqttOk || failed || saving || generation != validationGeneration) return
            saving = true; cleanup()
            safeWorker {
                if (generation == validationGeneration && !isDestroyed && (first || settingsAuthenticated)) {
                    try {
                        val hash = if (pin.isNotEmpty()) PinHash.create(pin) else store.pin
                        val previousUpdateUrl = store.config?.updateUrl
                        store.pin = hash; store.config = cfg
                        if (previousUpdateUrl != cfg.updateUrl) store.prefs.edit().remove("release").commit()
                        handler.post {
                            if (generation == validationGeneration && (first || settingsAuthenticated)) {
                                PanelService.instance?.reconfigure(cfg)
                                enterDashboard(first); startCameraFromForeground()
                            }
                        }
                    } catch (_: Exception) { handler.post { saving = false; status("Unable to store configuration securely") } }
                }
            }
        }
        probe.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (!Config.allowedUrl(request.url.toString())) { failure("Dashboard redirected to a disallowed URL"); return true }; return false
            }
            override fun onPageFinished(view: WebView, url: String?) { if (url != null && Config.allowedUrl(url) && !failed) { urlOk = true; complete() } }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) failure("Dashboard failed to load; check URL and network") }
            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) { if (request.isForMainFrame) failure("Dashboard returned HTTP ${response.statusCode}") }
            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) { handler.cancel(); failure("Dashboard TLS certificate rejected") }
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { failure("Setup WebView renderer stopped; retry validation"); return true }
        }
        probe.loadUrl(DisplayUrls.apply(cfg.dashboard, cfg.displayMode, cfg.dashboard))
        handler.postDelayed({ if (!failed && !saving) failure("Connection validation timed out") }, 25_000)
        PanelService.validateConnection(this, cfg) { connected ->
            if (connected) { mqttOk = true; complete() } else failure("MQTT connection failed; check host, port, TLS and credentials")
        }
    }
    fun leaveLockTaskForSystemPrompt() { try { stopLockTask() } catch (_: Exception) { }; systemPrompt = true; kioskStarted = false }
    private fun destroyValidationProbe() {
        validationProbe?.let { it.stopLoading(); (it.parent as? ViewGroup)?.removeView(it); it.destroy() }; validationProbe = null
    }
    fun openSystemIntent(intent: Intent): Boolean = try { startActivity(intent); true }
        catch (e: Exception) { PanelLog.i("Fire OS system prompt unavailable: ${intent.action} (${e.javaClass.simpleName})"); Toast.makeText(this, "This system prompt is unavailable on this firmware; see logs", Toast.LENGTH_LONG).show(); false }
    fun startCameraFromForeground() { if (appResumed && !isFinishing) MotionService.sync(this) }
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 20 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startCameraFromForeground()
        else if (requestCode == 20) { PanelLog.i("Camera permission denied; motion wake unavailable"); PanelService.instance?.state("camera_status", "permission denied") }
    }
    override fun onResume() {
        super.onResume(); appResumed = true; reference = WeakReference(this); immersive()
        if (adbConfigLoading) return
        if (settingsOpen && store.config != null && !settingsAuthenticated && !pinVisible) { enterDashboard(false); showPin() }
        if (store.config != null && !settingsOpen) {
            val am = getSystemService(android.app.ActivityManager::class.java)
            if (am?.lockTaskModeState != android.app.ActivityManager.LOCK_TASK_MODE_NONE) {
                PanelLog.i("Resume: lock task already active; skipping policy re-apply")
            } else {
                PanelLog.i("Resume: re-evaluating kiosk policy (${KioskPolicy(this).level})")
                KioskPolicy(this).apply(this); kioskStarted = true; barsVisible = null; immersive()
                if (PanelService.instance?.screen?.awake == true) showAwake()
                startCameraFromForeground()
            }
        }
        systemPrompt = false
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 21)
    }
    override fun onPause() { CookieManager.getInstance().flush(); appResumed = false; super.onPause() }
    override fun onSaveInstanceState(outState: Bundle) {
        val state = Bundle(); web?.saveState(state); outState.putBundle("dashboard_state", state)
        outState.putString("dashboard_url", dashboardUrl); CookieManager.getInstance().flush()
        super.onSaveInstanceState(outState)
    }
    override fun onStop() {
        kioskStarted = false
        if (settingsOpen && store.config != null) { settingsAuthenticated = false; settingsDialogs.forEach { it.dismiss() }; settingsDialogs.clear() }
        super.onStop()
    }
    override fun onDestroy() {
        if (validationProbe != null) PanelService.cancelValidation(this)
        destroyValidationProbe()
        adbConfigGeneration++; validationGeneration++; handler.removeCallbacksAndMessages(null); pinDialog?.dismiss(); destroyWeb(); worker.shutdown()
        settingsDialogs.forEach { it.dismiss() }; settingsDialogs.clear()
        if (current === this) reference = null
        super.onDestroy()
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 3 && resultCode == RESULT_OK) {
            PanelLog.i("Quick setup import completed successfully")
            handler.post {
                Toast.makeText(this, "Settings imported. Reloading…", Toast.LENGTH_LONG).show()
                store.config?.let { validateAndSave(it, store.pin, false) { } } ?: showForm(false)
            }
        } else if (requestCode == 3 && resultCode == RESULT_CANCELED) {
            PanelLog.i("Quick setup import cancelled or failed")
        } else if (requestCode == 4) {
            PanelLog.i("Share activity finished; kiosk state preserved")
        }
    }
}
