package com.vishy.formfill

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.view.View
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import kotlin.concurrent.thread

private val BROWSERS = setOf(
    "com.android.chrome", "com.chrome.beta", "com.brave.browser", "com.microsoft.emmx",
    "com.sec.android.app.sbrowser", "org.mozilla.firefox",
)

private class Found(val field: Field, val node: AccessibilityNodeInfo)

class FillService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private var bar: LinearLayout? = null
    private lateinit var fillButton: Button
    private var busy = false
    /** What we typed last time, by label, so only your changes are learned. */
    private val typed = HashMap<String, String>()
    private var typedOn = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val inBrowser = browserRoot() != null
        if (inBrowser && bar == null) showBar()
        // Keep the bar while working: a dropdown popup briefly covers the page.
        if (!inBrowser && !busy) hideBar()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        hideBar()
        super.onDestroy()
    }

    private fun browserRoot(): AccessibilityNodeInfo? =
        rootInActiveWindow?.takeIf { it.packageName?.toString() in BROWSERS }

    private fun showBar() {
        fillButton = Button(this).apply { text = "Fill"; setOnClickListener { fill() } }
        val remember = Button(this).apply { text = "Remember"; setOnClickListener { remember() } }
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(fillButton)
            addView(remember)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        getSystemService(WindowManager::class.java).addView(view, params)
        bar = view
    }

    private fun hideBar() {
        bar?.let { getSystemService(WindowManager::class.java).removeView(it) }
        bar = null
    }

    private fun say(message: String) {
        Log.i("FormFill", message)
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun done(message: String) {
        busy = false
        if (bar != null) fillButton.text = "Fill"
        say(message)
    }

    /** The web page part of the browser, so the address bar is never touched. */
    private fun webPage(): AccessibilityNodeInfo? {
        fun find(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (n.className == "android.webkit.WebView") return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { c -> find(c)?.let { return it } }
            return null
        }
        return browserRoot()?.let { find(it) }
    }

    /**
     * Walks the page in reading order. A field with no label of its own takes the
     * text just before it; checkboxes also get the question above their group.
     */
    private fun scan(root: AccessibilityNodeInfo): List<Found> {
        val out = ArrayList<Found>()
        var before = ""
        var question = ""
        fun walk(n: AccessibilityNodeInfo) {
            val cls = n.className?.toString().orEmpty()
            // Chrome does not always flag these through the standard Android fields.
            val role = n.extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString().orEmpty()
            val kind = when {
                n.isPassword || cls == "android.widget.CheckBox" -> "skip"
                cls == "android.widget.RadioButton" -> "radio"
                cls == "android.widget.Spinner" || role == "comboBoxSelect" || role == "popUpButton" -> "select"
                n.isEditable -> "text"
                else -> null
            }
            if (kind == null) {
                val t = (n.text ?: n.contentDescription)?.toString()?.trim().orEmpty()
                if (t.length > 1) {
                    if (t.endsWith("?") || t.endsWith(":") || t.endsWith("*")) question = t
                    before = t
                }
                for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it) }
                return
            }
            if (kind == "skip" || !n.isEnabled) return
            val value = when {
                kind == "radio" -> if (n.isChecked) "true" else ""
                kind == "select" && Logic.isPlaceholder(n.text?.toString().orEmpty()) -> ""
                n.isShowingHintText -> ""
                else -> n.text?.toString().orEmpty()
            }
            val own = listOfNotNull(
                n.labeledBy?.text,
                n.hintText,
                n.contentDescription,
                if (kind == "radio") n.text else null,
            ).map { it.toString().trim() }.firstOrNull { it.isNotEmpty() }
            var label = own ?: before
            if (kind == "radio" && question.isNotEmpty() && question != label) label = "$question $label"
            if (label.isNotBlank()) out.add(Found(Field(out.size, label.take(300), kind, value), n))
            // A checkbox's caption follows it, so do not reuse it for the next field.
            before = ""
            if (kind != "radio") question = ""
        }
        walk(root)
        return out
    }

    private fun fill() {
        if (busy) return
        val page = webPage() ?: return say("No web page found. Scroll a little and try again.")
        val title = page.text?.toString().orEmpty()
        if (title != typedOn) { typed.clear(); typedOn = title }
        val found = scan(page)
        // Never overwrite something already filled in.
        val empty = found.filter { it.field.current.isEmpty() && typed[it.field.label] == null }
        if (empty.isEmpty()) return say("No empty fields found on this screen.")
        val store = Store(this)
        if (store.profile.isBlank()) return say("Add your details in the FormFill app first.")
        busy = true
        fillButton.text = "…"
        val fields = empty.map { it.field }
        thread {
            val result = runCatching {
                val reply = Groq.ask(store, Logic.systemPrompt(), Logic.userPrompt(store.profile, title, fields), json = true)
                Logic.parseFills(reply, fields)
            }
            main.post {
                result.onSuccess { apply(empty, it) }
                    .onFailure { done(it.message ?: "Could not reach Groq.") }
            }
        }
    }

    private fun apply(fields: List<Found>, fills: Map<Int, String>) {
        var count = 0
        val taps = ArrayList<Pair<Found, String>>()
        // The keyboard would cover the things we still have to tap.
        softKeyboardController.showMode = SHOW_MODE_HIDDEN
        for (f in fields) {
            val value = fills[f.field.id] ?: continue
            when (f.field.kind) {
                "text" -> if (setText(f.node, value)) { count++; typed[f.field.label] = value }
                "radio" -> if (value.equals("true", true)) taps.add(f to "true")
                "select" -> taps.add(f to value)
            }
        }
        // Checkboxes and dropdowns need a real tap, one at a time.
        fun next(i: Int) {
            if (i >= taps.size) {
                softKeyboardController.showMode = SHOW_MODE_AUTO
                val left = fields.size - count
                return done("Filled $count, left $left blank. Tick any checkboxes, check the answers, then submit yourself.")
            }
            val (f, value) = taps[i]
            if (f.field.kind == "radio") {
                // Chrome will not say whether it is now selected, so trust the touch.
                tap(f.node) { sent ->
                    if (sent) { count++; typed[f.field.label] = "true" }
                    main.postDelayed({ next(i + 1) }, 300)
                }
            } else {
                choose(f, value) { chosen ->
                    if (chosen != null) { count++; typed[f.field.label] = chosen }
                    next(i + 1)
                }
            }
        }
        main.postDelayed({ next(0) }, 600)
    }

    /** Scrolls the element into view and touches it, as a finger would. */
    private fun tap(node: AccessibilityNodeInfo, then: (Boolean) -> Unit) {
        node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id)
        main.postDelayed({
            val box = Rect()
            if (!node.refresh() || !node.isVisibleToUser) return@postDelayed then(false)
            node.getBoundsInScreen(box)
            bar?.visibility = View.GONE // so the touch cannot land on our own buttons
            val touch = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(
                    Path().apply { moveTo(box.exactCenterX(), box.exactCenterY()) }, 0, 60))
                .build()
            val finished = { ok: Boolean -> bar?.visibility = View.VISIBLE; then(ok) }
            main.postDelayed({
                val sent = dispatchGesture(touch, object : GestureResultCallback() {
                    override fun onCompleted(g: GestureDescription) = finished(true)
                    override fun onCancelled(g: GestureDescription) = finished(false)
                }, main)
                if (!sent) finished(false)
            }, 100)
        }, 500)
    }

    private fun setText(node: AccessibilityNodeInfo, value: String): Boolean {
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun choose(f: Found, value: String, then: (String?) -> Unit) {
        tap(f.node) { sent ->
            if (!sent) return@tap then(null)
            main.postDelayed({
                val options = popupOptions()
                val i = Logic.matchOption(value, options.map { it.first })
                val ok = i >= 0 && clickSelfOrParent(options[i].second)
                if (!ok && options.isNotEmpty()) performGlobalAction(GLOBAL_ACTION_BACK)
                main.postDelayed({ then(if (ok) options[i].first else null) }, 600)
            }, 800)
        }
    }

    /** Rows of the browser's dropdown popup: any app window holding a list. */
    private fun popupOptions(): List<Pair<String, AccessibilityNodeInfo>> {
        val out = ArrayList<Pair<String, AccessibilityNodeInfo>>()
        fun walk(n: AccessibilityNodeInfo, inList: Boolean) {
            if (n.className == "android.webkit.WebView") return
            val list = inList || n.className?.toString()?.let { "ListView" in it || "RecyclerView" in it } == true
            val t = n.text?.toString()
            if (list && !t.isNullOrBlank()) out.add(t to n)
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, list) }
        }
        windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
            .mapNotNull { it.root }
            .forEach { walk(it, false) }
        return out
    }

    private fun clickSelfOrParent(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null) {
            if (n.isClickable) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            n = n.parent
        }
        return false
    }

    /** Saves the answers on screen that you typed or changed yourself. */
    private fun remember() {
        if (busy) return
        val page = webPage() ?: return say("No web page found.")
        val answers = scan(page)
            .map { it.field }
            .filter { it.kind != "radio" && it.current.isNotBlank() && typed[it.label] != it.current }
            .associate { it.label to it.current }
        if (answers.isEmpty()) return say("Nothing new to remember.")
        val store = Store(this)
        store.profile = Logic.remember(store.profile, answers)
        say("Remembered ${answers.size} answer(s).")
    }
}
