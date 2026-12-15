package com.evans.hakiosk

import android.app.Activity
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*

/** Keeps form values alive when changing sections; only the selected section takes up space. */
class SettingsLayout(private val activity: Activity, title: String, subtitle: String) {
    private fun dp(n: Int) = (activity.resources.displayMetrics.density * n).toInt()
    private val ink = Color.rgb(235, 242, 250)
    private val muted = Color.rgb(171, 188, 207)
    private val accent = Color.rgb(88, 181, 255)
    private val pages = mutableListOf<Pair<ScrollView, Button>>()
    private val inputs = mutableListOf<EditText>()
    private val fieldPages = mutableMapOf<EditText, Int>()
    private var selected = 0
    private val navigation = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(12), dp(12), dp(12)) }
    private val content = FrameLayout(activity)
    val root = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; isFocusableInTouchMode = true; setBackgroundColor(Color.rgb(15, 23, 32)) }
    val status = TextView(activity).apply { setTextColor(muted); textSize = 14f; visibility = View.GONE; setPadding(dp(20), dp(6), dp(20), dp(6)); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
    val footer = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END; setPadding(dp(16), dp(6), dp(16), dp(8)) }
    private val keyboardBar = Button(activity).apply { text = "⌄ Hide keyboard"; visibility = View.GONE; setOnClickListener { hideKeyboard() } }
    init {
        val header = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(12), dp(22), dp(10)) }
        header.addView(TextView(activity).apply { text = title; textSize = 24f; setTextColor(ink); setTypeface(null, Typeface.BOLD); isAccessibilityHeading = true })
        header.addView(TextView(activity).apply { text = subtitle; textSize = 14f; setTextColor(muted) })
        root.addView(header)
        val columns = LinearLayout(activity)
        columns.addView(ScrollView(activity).apply { isFillViewport = true; addView(navigation) }, LinearLayout.LayoutParams(dp(184), -1))
        columns.addView(content, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(columns, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(status); root.addView(footer); root.addView(keyboardBar, LinearLayout.LayoutParams(-1, dp(44)))
        val keyboardListener = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            val frame = Rect(); root.getWindowVisibleDisplayFrame(frame)
            val open = if (android.os.Build.VERSION.SDK_INT >= 30) root.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true
                else root.rootView.height - frame.bottom > dp(100)
            keyboardBar.visibility = if (open) View.VISIBLE else View.GONE
        }
        var observer = root.viewTreeObserver
        observer.addOnGlobalLayoutListener(keyboardListener)
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) { observer = view.viewTreeObserver }
            override fun onViewDetachedFromWindow(view: View) { if (observer.isAlive) observer.removeOnGlobalLayoutListener(keyboardListener) }
        })
    }
    private fun surface(color: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(12).toFloat() }
    fun page(name: String, summary: String): LinearLayout {
        val index = pages.size
        val form = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(8), dp(20), dp(20)) }
        form.addView(TextView(activity).apply { text = name; textSize = 23f; setTextColor(ink); setTypeface(null, Typeface.BOLD); isAccessibilityHeading = true })
        note(form, summary)
        val scroll = ScrollView(activity).apply { isFillViewport = true; addView(form); visibility = View.GONE; clipToPadding = false }
        content.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        val tab = Button(activity).apply {
            text = name; isAllCaps = false; gravity = Gravity.CENTER_VERTICAL or Gravity.START
            textSize = 15f; minHeight = dp(48); setPadding(dp(12), dp(4), dp(8), dp(4))
            setOnClickListener { select(index) }
        }
        navigation.addView(tab, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
        pages += scroll to tab
        return form
    }
    fun select(index: Int) {
        hideKeyboard(); selected = index
        pages.forEachIndexed { i, (page, tab) ->
            page.visibility = if (i == index) View.VISIBLE else View.GONE
            tab.setTextColor(if (i == index) Color.WHITE else muted)
            tab.background = surface(if (i == index) Color.rgb(28, 78, 119) else Color.rgb(23, 34, 47))
        }
        refreshIme()
    }
    fun card(parent: LinearLayout, title: String, help: String = ""): LinearLayout {
        val card = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(16)); background = surface(Color.rgb(25, 37, 51)) }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        card.addView(TextView(activity).apply { text = title; textSize = 18f; setTextColor(ink); setTypeface(null, Typeface.BOLD); isAccessibilityHeading = true })
        if (help.isNotBlank()) note(card, help)
        return card
    }
    fun advanced(parent: LinearLayout, title: String, expanded: Boolean = false): LinearLayout {
        val body = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; visibility = if (expanded) View.VISIBLE else View.GONE }
        val header = button(parent, "${if (expanded) "▾" else "▸"} $title") {}
        header.setOnClickListener {
            val open = body.visibility != View.VISIBLE
            if (!open) hideKeyboard()
            body.visibility = if (open) View.VISIBLE else View.GONE
            header.text = "${if (open) "▾" else "▸"} $title"; refreshIme()
        }
        parent.addView(body)
        return body
    }
    fun note(parent: LinearLayout, text: String): TextView = TextView(activity).apply {
        this.text = text; textSize = 14f; setTextColor(muted); setPadding(0, dp(6), 0, dp(4))
    }.also { parent.addView(it) }
    fun label(parent: LinearLayout, text: String) { parent.addView(TextView(activity).apply { this.text = text; textSize = 15f; setTextColor(ink); setPadding(0, dp(12), 0, 0) }) }
    fun register(field: EditText, page: LinearLayout) {
        inputs += field; fieldPages[field] = pages.indexOfFirst { it.first.getChildAt(0) === page }
        field.id = View.generateViewId(); field.setTextColor(ink); field.setHintTextColor(muted); field.minHeight = dp(48)
        field.setOnFocusChangeListener { _, focused -> if (focused) field.postDelayed({ field.requestRectangleOnScreen(Rect(0, 0, field.width, field.height + dp(36)), false) }, 250) }
        field.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) { hideKeyboard(); true }
            else if (action == EditorInfo.IME_ACTION_NEXT) {
                val visible = inputs.filter { it.isShown && it.isEnabled }
                visible.getOrNull(visible.indexOf(field) + 1)?.requestFocus() ?: hideKeyboard(); true
            } else false
        }
    }
    fun refreshIme() {
        val visible = inputs.filter { fieldPages[it] == selected && it.isEnabled && it.visibility == View.VISIBLE && ancestorsVisible(it) }
        visible.forEachIndexed { index, field ->
            field.imeOptions = if (index == visible.lastIndex) EditorInfo.IME_ACTION_DONE else EditorInfo.IME_ACTION_NEXT
            field.nextFocusForwardId = visible.getOrNull(index + 1)?.id ?: View.NO_ID
        }
    }
    private fun ancestorsVisible(view: View): Boolean {
        var parent = view.parent
        while (parent is View) { if (parent.visibility != View.VISIBLE) return false; parent = parent.parent }
        return true
    }
    fun error(field: EditText, message: String): Nothing {
        // Reveal a collapsed advanced group before focusing its invalid field.
        var parent = field.parent
        while (parent is View && parent !== root) { parent.visibility = View.VISIBLE; parent = parent.parent }
        select(fieldPages[field] ?: 0)
        field.error = message; field.requestFocus()
        throw IllegalArgumentException(message)
    }
    fun button(parent: LinearLayout, title: String, primary: Boolean = false, danger: Boolean = false, action: () -> Unit): Button = Button(activity).apply {
        text = title; isAllCaps = false; textSize = 15f; minHeight = dp(48)
        setTextColor(if (danger) Color.rgb(255, 174, 174) else if (primary) Color.rgb(10, 28, 44) else accent)
        if (primary) background = surface(accent)
        setOnClickListener { action() }
    }.also { parent.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) }) }
    fun message(text: String, error: Boolean = false) {
        status.text = text; status.setTextColor(if (error) Color.rgb(255, 174, 174) else muted)
        status.visibility = if (text.isBlank()) View.GONE else View.VISIBLE
    }
    fun hideKeyboard() { activity.currentFocus?.let { activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(it.windowToken, 0); it.clearFocus() } }
}
