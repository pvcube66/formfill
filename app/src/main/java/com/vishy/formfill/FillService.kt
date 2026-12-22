package com.vishy.formfill

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView
import android.widget.LinearLayout
import android.widget.Toast
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private val BROWSERS = setOf(
    "com.android.chrome", "com.chrome.beta", "com.brave.browser", "com.microsoft.emmx",
    "com.sec.android.app.sbrowser",
)
private const val TAG = "FormFill"

/** Puts a Fill button over the browser and fills the page behind it. */
class FillService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val hands by lazy { ChromeHands(this, ::letTouchesThrough) }
    private var bar: LinearLayout? = null
    private lateinit var fillButton: TextView
    @Volatile private var busy = false
    /** What we filled last time, by label, so only your changes are learned. */
    private val typed = HashMap<String, String>()

    private val looker = Executors.newSingleThreadScheduledExecutor()
    @Volatile private var watching = false
    private var misses = 0
    private var lastSeen = ""

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (busy) return
        if (!inBrowser()) {
            watching = false
            hideBar()
        } else if (!watching) {
            watching = true
            look()
        }
    }

    private fun inBrowser() = rootInActiveWindow?.packageName?.toString() in BROWSERS

    /**
     * Keeps checking while a browser is open. Pages often finish loading without telling us,
     * so a few looks after each change were not enough on a real phone.
     */
    private fun look() {
        looker.schedule({
            if (!watching) return@schedule
            val form = busy || runCatching {
                // Android can keep handing back an old copy of the page.
                if (Build.VERSION.SDK_INT >= 33) clearCache()
                val page = hands.page() ?: return@runCatching false
                // A cursor in a box on the page is reason enough.
                val typing = page.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.isEditable == true
                val snaps = if (typing) emptyList() else hands.read(page).map { it.snap }
                val form = typing || ChromePage.isForm(snaps)
                if (BuildConfig.DEBUG) "typing=$typing elements=${snaps.size} form=$form".let { if (it != lastSeen) { lastSeen = it; record(it) } }
                form
            }.getOrElse { Log.e(TAG, "look failed", it); false }
            main.post {
                if (!watching || busy) return@post
                // One empty-looking read while a page redraws should not make the button blink.
                misses = if (form) 0 else misses + 1
                if (form) showBar() else if (misses > 1) hideBar()
            }
            look()
        }, 1, TimeUnit.SECONDS)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        watching = false
        looker.shutdownNow()
        hideBar()
        super.onDestroy()
    }

    private val place = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }

    /** One small button: tap to fill, hold to save the answers you typed yourself. */
    private fun showBar() {
        if (bar != null) return
        val dp = resources.displayMetrics.density
        fillButton = TextView(this).apply {
            text = "Fill"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(0xCC1A73E8.toInt()); cornerRadius = 20 * dp }
            minWidth = (48 * dp).toInt()
            minHeight = (40 * dp).toInt()
            setOnClickListener { run(::fill) }
            setOnLongClickListener { run(::remember); true }
        }
        val view = LinearLayout(this).apply { addView(fillButton) }
        getSystemService(WindowManager::class.java).addView(view, place)
        bar = view
    }

    private fun hideBar() {
        bar?.let { getSystemService(WindowManager::class.java).removeView(it) }
        bar = null
    }

    /** While we touch the page ourselves, our own buttons must not catch the touch. */
    private fun letTouchesThrough(on: Boolean) {
        val done = java.util.concurrent.CountDownLatch(1)
        main.post {
            val flag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            place.flags = if (on) place.flags or flag else place.flags and flag.inv()
            bar?.let { getSystemService(WindowManager::class.java).updateViewLayout(it, place) }
            done.countDown()
        }
        done.await(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        if (on) Thread.sleep(30) // The change takes a moment to reach the screen.
    }

    /** Runs work off the main thread, one at a time, and shows what it returns. */
    private fun run(work: () -> String) {
        if (busy) return
        busy = true
        fillButton.text = "…"
        // The keyboard would cover the things we still have to touch.
        softKeyboardController.showMode = SHOW_MODE_HIDDEN
        thread {
            val message = runCatching(work).getOrElse { Log.e(TAG, "failed", it); it.message ?: "Something went wrong." }
            main.post {
                softKeyboardController.showMode = SHOW_MODE_AUTO
                busy = false
                if (bar != null) fillButton.text = "Fill"
                Log.i(TAG, message)
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Debug builds only. */
    private fun record(line: String) = java.io.File(filesDir, "dbg.txt").appendText(line + "\n")

    private fun fill(): String {
        val started = SystemClock.elapsedRealtime()
        fun lap(what: String) { if (BuildConfig.DEBUG) { Log.i(TAG, "$what at ${SystemClock.elapsedRealtime() - started} ms"); record(what) } }
        val store = Store(this)
        check(store.profile.isNotBlank()) { "Add your details in the FormFill app first." }
        val page = checkNotNull(hands.page()) { "No web page found. Scroll a little and try again." }
        val elements = hands.read(page)
        val snaps = elements.map { it.snap }
        val found = ChromePage.read(snaps)
        val title = page.text?.toString().orEmpty()
        val about = ChromePage.about(snaps)
        val form = PageForm(title, about, found.map { it.field })
        val open = form.fillable()
        val attachAt = ChromePage.resumeButton(snaps).takeIf { store.resume.exists() || store.resumeSource.isNotEmpty() }
        check(open.isNotEmpty() || attachAt != null) { "No empty fields found on this page." }
        lap("read ${snaps.size} elements, ${found.size} fields")

        val answers = if (open.isEmpty()) emptyMap() else form.ask(store)
        lap("answered ${answers.size}")
        if (BuildConfig.DEBUG) found.forEach { record("field ${it.field.id} ${it.field.kind} [${it.field.label.take(90)}] has=${it.field.current.take(20)} answer=${answers[it.field.id]?.take(60)}") }

        typed.clear()
        /** Real options of dropdowns where the first answer did not match any. */
        val unmatched = HashMap<Int, List<String>>()
        fun put(answers: Map<Int, String>) {
            for (f in found) {
                val value = answers[f.field.id] ?: continue
                val node = elements[f.at[0]].node
                val ok = when (f.field.kind) {
                    "radio", "checks", "checkbox" -> {
                        val wanted = if (f.field.kind == "checkbox") f.at else
                            value.split(" | ").mapNotNull { f.at.getOrNull(f.field.options.indexOf(it)) }
                        wanted.isNotEmpty() && wanted.all { hands.tick(elements[it].node) }
                    }
                    "select", "combo" -> {
                        val choice = if (f.field.kind == "combo") hands.chooseCustom(elements, f.at[0], value)
                        else hands.chooseStandard(node, value)
                        if (!choice.done && choice.options.isNotEmpty()) unmatched[f.field.id] = choice.options
                        choice.done
                    }
                    "date" -> hands.pickDate(node, value)
                    else -> hands.type(node, value)
                }
                if (ok) typed[f.field.label] = value
                if (BuildConfig.DEBUG && f.field.id in unmatched) Log.i(TAG, "offered ${unmatched[f.field.id]?.size}: ${unmatched[f.field.id]?.takeLast(12)}")
                lap("${if (ok) "ok" else "NOT ok"} ${f.field.kind} ${f.field.label.take(40)}" + if (f.field.kind in setOf("select", "combo")) " = $value" else "")
            }
        }
        put(answers)

        // Now that those lists have been open, ask again with their real options.
        // "2" means the "1 - 3 years" choice, which needs no second question.
        val ranged = unmatched.mapNotNull { (id, options) -> answers[id]?.let { Logic.inRange(it, options) }?.let { id to it } }.toMap()
        unmatched.keys.removeAll(ranged.keys)
        put(ranged)

        if (unmatched.isNotEmpty()) {
            val second = PageForm(title, about, form.fields.filter { it.id in unmatched }
                .map { it.copy(options = unmatched.getValue(it.id)) })
            unmatched.clear()
            put(second.ask(store).filter { (id, value) -> second.fields.any { it.id == id && value in it.options } })
        }

        hands.letGo()
        // Text meant for one box has turned up in another on a real phone, so read every box back.
        fun strays() = found.filter { it.field.label in typed && it.field.kind in setOf("text", "number", "long") }.filter {
            val shown = hands.textOf(elements[it.at[0]].node)
            shown != typed.getValue(it.field.label) && shown in typed.values
        }
        Thread.sleep(300)
        for (f in strays()) {
            lap("wrong text in ${f.field.label.take(40)}, typing again")
            hands.type(elements[f.at[0]].node, typed.getValue(f.field.label))
            Thread.sleep(300)
        }
        for (f in strays()) {
            hands.type(elements[f.at[0]].node, "")
            typed.remove(f.field.label)
        }
        hands.letGo()

        // Some boxes empty themselves unless a suggestion is picked.
        for (f in found.filter { it.field.kind in setOf("text", "number", "long") && it.field.label in typed }) {
            val node = elements[f.at[0]].node
            if (hands.textOf(node).isBlank() && (f.field.kind != "text" || !hands.chooseSuggestion(node, typed.getValue(f.field.label)))) {
                typed.remove(f.field.label)
                lap("did not stick: ${f.field.label.take(40)}")
            }
        }
        hands.letGo()
        val left = found.count { it.field.current.isEmpty() } - typed.size
        // Last, because some sites change the form once they have read a resume.
        val latest = attachAt == null || store.resumeSource.isEmpty() || refreshResume(this, store)
        val resume = when {
            attachAt == null -> ""
            publishResume(this, store) && hands.attach(elements[attachAt].node, store.resumeName) -> if (latest) " Resume attached." else " Attached your last saved resume; choose your resume folder again in FormFill."
            else -> " Attach your resume yourself."
        }
        lap("done")
        return "Filled ${typed.size}, left $left for you.$resume Check the answers, then submit yourself."
    }

    /** Saves the answers on screen that you typed or changed yourself. */
    private fun remember(): String {
        val page = checkNotNull(hands.page()) { "No web page found." }
        val answers = ChromePage.read(hands.read(page).map { it.snap }).map { it.field }
            .filter { it.current.isNotBlank() && it.kind != "checkbox" && typed[it.label] != it.current }
            .associate { it.label to it.current }
        check(answers.isNotEmpty()) { "Nothing new to remember." }
        val store = Store(this)
        store.profile = Logic.remember(store.profile, answers)
        return "Remembered ${answers.size} answer(s)."
    }
}
