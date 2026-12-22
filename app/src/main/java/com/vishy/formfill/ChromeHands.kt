package com.vishy.formfill

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityWindowInfo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Reads and operates a page in Chrome. Every call waits for its result, so never use it on the main thread. */
class ChromeHands(private val service: AccessibilityService, private val letTouchesThrough: (Boolean) -> Unit) {

    class Element(val node: AccessibilityNodeInfo, val snap: Snap)

    /** Repeats a check until it gives something or time runs out. */
    private fun <T : Any> wait(ms: Long, check: () -> T?): T? {
        val end = SystemClock.uptimeMillis() + ms
        while (true) {
            check()?.let { return it }
            if (SystemClock.uptimeMillis() > end) return null
            Thread.sleep(25)
        }
    }

    private fun AccessibilityNodeInfo.children() = (0 until childCount).asSequence().mapNotNull { getChild(it) }

    private fun AccessibilityNodeInfo.all(): Sequence<AccessibilityNodeInfo> =
        sequence { yield(this@all); for (c in children()) yieldAll(c.all()) }

    private fun chrome() = service.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.mapNotNull { it.root }

    /** The web page itself, so the address bar is never touched. */
    fun page(): AccessibilityNodeInfo? {
        fun find(n: AccessibilityNodeInfo): AccessibilityNodeInfo? =
            if (n.className == "android.webkit.WebView") n else n.children().firstNotNullOfOrNull { find(it) }
        return chrome().firstNotNullOfOrNull { find(it) }
    }

    fun read(page: AccessibilityNodeInfo): List<Element> = page.all().drop(1).map { Element(it, snap(it)) }.toList()

    private fun snap(n: AccessibilityNodeInfo): Snap {
        val box = Rect().also { n.getBoundsInScreen(it) }
        val chromeRole = n.extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString().orEmpty()
        val cls = n.className?.toString().orEmpty()
        val role = when {
            cls.endsWith("Spinner") && chromeRole == "popUpButton" -> "popUpButton-spinner"
            chromeRole.isNotEmpty() -> chromeRole
            cls.endsWith("RadioButton") -> "radioButton"
            cls.endsWith("CheckBox") -> "checkBox"
            else -> ""
        }
        val described = n.extras.getCharSequence("AccessibilityNodeInfo.roleDescription")?.toString().orEmpty()
        return Snap(
            role = role,
            text = if (n.isShowingHintText) "" else (n.text ?: n.contentDescription)?.toString().orEmpty(),
            hint = n.hintText?.toString().orEmpty(),
            state = n.stateDescriptionOrEmpty(),
            editable = n.isEditable,
            multiline = n.isMultiLine || (n.isEditable && chromeRole == "genericContainer"),
            checked = @Suppress("DEPRECATION") n.isChecked,
            heading = n.isHeading || described.startsWith("heading"),
            usable = n.isEnabled && !n.isPassword && box.right > 0 && box.width() > 1,
        )
    }

    private fun AccessibilityNodeInfo.stateDescriptionOrEmpty() =
        if (android.os.Build.VERSION.SDK_INT >= 30) stateDescription?.toString().orEmpty() else ""

    private fun press(n: AccessibilityNodeInfo) = n.performAction(AccessibilityNodeInfo.ACTION_CLICK)

    fun type(n: AccessibilityNodeInfo, value: String): Boolean {
        val words = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        fun once(): Boolean {
            n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, words)
        }
        // A dropdown that is still closing covers the page for a moment, and Chrome refuses the text.
        return once() || wait(1500) { true.takeIf { n.refresh() && once() } } == true
    }

    /** Moves focus from the last box to a link or button (without pressing it), so the site checks the box and the keyboard goes. */
    fun letGo() {
        val all = page()?.all().orEmpty().toList()
        val at = all.indexOfFirst { it.isFocused && it.isEditable }
        if (at < 0) return
        val near = all.drop(at) + all.take(at).reversed()
        near.firstOrNull { it.isFocusable && !it.isEditable && it.isClickable && it.isEnabled }?.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        wait(400) { true.takeIf { !all[at].refresh() || !all[at].isFocused } }
    }

    /** Types like a keyboard does, which Android allows services from version 13. */
    private fun pressKeys(text: String): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 33) return false
        val keys = wait(600) { service.inputMethod?.currentInputConnection } ?: return false
        keys.commitText(text, 1, null)
        return true
    }

    fun textOf(n: AccessibilityNodeInfo): String = if (!n.refresh() || n.isShowingHintText) "" else n.text?.toString().orEmpty()

    /** Ticks a radio button or checkbox and confirms Chrome shows it ticked. */
    fun tick(n: AccessibilityNodeInfo): Boolean {
        @Suppress("DEPRECATION") fun on() = n.refresh() && n.isChecked
        if (on()) return true
        press(n)
        if (wait(300) { true.takeIf { on() } } != null) return true
        tap(n) // Some styled choices only react to a real touch.
        return wait(300) { true.takeIf { on() } } != null
    }

    /** Scrolls to the element and touches it, as a finger would. */
    private fun tap(n: AccessibilityNodeInfo): Boolean {
        n.performAction(AccessibilityAction.ACTION_SHOW_ON_SCREEN.id)
        var last = Rect()
        // Wait until the page has stopped moving.
        val box = wait(800) {
            val now = Rect()
            if (n.refresh()) n.getBoundsInScreen(now)
            val still = now == last && n.isVisibleToUser && now.width() > 1 && now.height() > 1
            last = now
            now.takeIf { still }
        } ?: return false
        val done = CountDownLatch(1)
        var ok = false
        letTouchesThrough(true)
        val touch = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(
            Path().apply { moveTo(box.exactCenterX(), box.exactCenterY()) }, 0, 40)).build()
        service.dispatchGesture(touch, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(g: GestureDescription) { ok = true; done.countDown() }
            override fun onCancelled(g: GestureDescription) = done.countDown()
        }, null)
        done.await(1, TimeUnit.SECONDS)
        letTouchesThrough(false)
        return ok
    }

    /** What happened with a dropdown: chosen, or the options it really offers. */
    class Choice(val done: Boolean, val options: List<String> = emptyList())

    // ---- Dropdowns built by the website ----

    private fun rows(): List<AccessibilityNodeInfo> = page()?.all().orEmpty()
        .filter { it.extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString() in setOf("listBoxOption", "menuListOption") }.toList()

    private fun Sequence<AccessibilityNodeInfo>?.orEmpty() = this ?: emptySequence()

    private fun nameOf(n: AccessibilityNodeInfo) = (n.text ?: n.contentDescription)?.toString()?.trim()
        ?: n.all().drop(1).mapNotNull { it.text?.toString() }.joinToString(" ").trim()

    /** The list row for a value: the same words, or the only row that starts with it, like "India (+91)". */
    private fun match(value: String, names: List<String>): Int {
        Logic.sameOption(value, names)?.let { return names.indexOf(it) }
        val starts = names.indices.filter {
            names[it].startsWith(value, ignoreCase = true) && names[it].getOrNull(value.length)?.isLetterOrDigit() == false
        }
        return starts.singleOrNull() ?: ChromePage.bestPlace(value, names)
    }

    fun chooseCustom(elements: List<Element>, at: Int, value: String): Choice {
        val box = elements[at].node
        // The arrow next to the box opens the list without a touch.
        val arrow = elements.drop(at + 1).take(6).takeWhile { !it.snap.editable }
            .firstOrNull { it.snap.role in setOf("button", "popUpButton") }?.node
        fun open() = look(120, 250) { rows().ifEmpty { null } }
        var list = arrow?.let { press(it); open() } ?: run { tap(box); open() }.orEmpty()
        var names = list.map(::nameOf)
        var hit = match(value, names)
        val offered = names
        if (hit < 0 && elements[at].snap.editable && (names.isEmpty() || names.size > 60)) {
            search(box, value.substringBefore(","), keys = false) {
                list = rows(); names = list.map(::nameOf); hit = match(value, names)
                true.takeIf { hit >= 0 }
            }
        }
        // A closed list proves nothing: only the value showing in the box does.
        val order = ChromePage.dropdowns(elements.map { it.snap }).indexOf(at)
        if (hit >= 0 && tap(list[hit]) && look(100, 250, 600) { true.takeIf { rows().isEmpty() && holdsValue(order) } } != null) return Choice(true)
        if (elements[at].snap.editable && textOf(box).isNotEmpty()) type(box, "")
        if (rows().isNotEmpty()) arrow?.let(::press)
        return Choice(false, offered)
    }

    private fun holdsValue(order: Int): Boolean {
        val snaps = read(page() ?: return false).map { it.snap }
        val at = ChromePage.dropdowns(snaps).getOrNull(order) ?: return false
        return ChromePage.holdsValue(snaps, at)
    }

    /**
     * Looks once after each pause. Reading the page again and again while a site is still building a
     * list makes Chrome keep answering with the old page, so quiet pauses find it sooner.
     */
    private fun <T : Any> look(vararg pauses: Long, check: () -> T?): T? {
        for (pause in pauses) {
            Thread.sleep(pause)
            check()?.let { return it }
        }
        return null
    }

    /** Types a search and looks for its result. Each retry changes the text, which makes Chrome report the page afresh. */
    private fun <T : Any> search(box: AccessibilityNodeInfo, words: String, keys: Boolean, check: () -> T?): T? {
        for ((turn, pause) in listOf(350L, 800L, 1400L).withIndex()) {
            val part = words.dropLast(turn).ifEmpty { words }
            // Some sites only look things up after a real key press.
            if (!keys || !type(box, part.dropLast(1)) || !pressKeys(part.takeLast(1))) type(box, part)
            look(pause, check = check)?.let { return it }
        }
        return null
    }

    /** Boxes that only accept a suggestion (such as a city): type, then touch the one that matches. */
    fun chooseSuggestion(box: AccessibilityNodeInfo, value: String): Boolean {
        val before = page()?.all().orEmpty().filter { !it.isEditable }.mapNotNull { it.text?.toString() }.toSet()
        // An address may start with a village the site does not know, so then try the next part of it.
        val parts = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        for (start in 0 until maxOf(1, minOf(3, parts.size - 1))) {
            if (pickSuggestion(box, parts.drop(start).joinToString(", "), before)) return true
        }
        type(box, "")
        return false
    }

    private fun pickSuggestion(box: AccessibilityNodeInfo, value: String, before: Set<String>): Boolean {
        val city = value.substringBefore(",")
        val row = search(box, city, keys = true) {
            val new = page()?.all().orEmpty().filter { !it.isEditable && it.text != null && it.text.toString() !in before }.toList()
            ChromePage.bestPlace(value, new.map { it.text.toString() }).takeIf { it >= 0 }?.let { new[it] }
        } ?: return false
        tap(row)
        return look(100, 400) { true.takeIf { textOf(box).length > city.length } } != null
    }

    // ---- Ordinary dropdowns: Chrome shows these in an Android list ----

    private fun popup(className: String) = chrome().firstNotNullOfOrNull { root ->
        root.all().takeIf { all -> all.none { it.className == "android.webkit.WebView" } }
            ?.firstOrNull { it.className?.toString()?.endsWith(className) == true }
    }

    private fun byId(id: String) = chrome().firstNotNullOfOrNull { it.findAccessibilityNodeInfosByViewId("android:id/$id").firstOrNull() }

    private fun back() = service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)

    fun chooseStandard(box: AccessibilityNodeInfo, value: String): Choice {
        // Chrome ignores a press on a dropdown that is off screen.
        box.performAction(AccessibilityAction.ACTION_SHOW_ON_SCREEN.id)
        Thread.sleep(80)
        press(box)
        val list = wait(700) { popup("ListView") }
            ?: run { tap(box); wait(1200) { popup("ListView") } } ?: return Choice(false)
        val seen = LinkedHashSet<String>()
        jumpNear(list, value, seen)
        val giveUp = SystemClock.uptimeMillis() + 3000
        for (turn in 0 until 80) {
            if (SystemClock.uptimeMillis() > giveUp) break
            // After a jump the answer is on this page or the next, or not in the list.
            if (seen.isNotEmpty() && turn > 2 && isLong(list)) break
            list.refresh()
            val rows = list.all().filter { !it.text.isNullOrBlank() }.toList()
            // The row already ticked: something was chosen before us, so leave it.
            @Suppress("DEPRECATION")
            val ticked = rows.firstOrNull { it.isChecked && !Logic.isPlaceholder(it.text.toString()) }
            if (turn == 0 && ticked != null && rows.indexOf(ticked) > 0) break
            val names = rows.map { it.text.toString().trim() }
            val hit = Logic.sameOption(value, names)
            if (hit != null) {
                var row: AccessibilityNodeInfo? = rows[names.indexOf(hit)]
                while (row != null && !row.isClickable) row = row.parent
                val ok = row != null && press(row)
                if (ok && wait(800) { true.takeIf { popup("ListView") == null } } != null) return Choice(true)
                break
            }
            if ((!seen.addAll(names) && turn > 0) || !list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) break
            Thread.sleep(80)
        }
        if (popup("ListView") != null) back() // Only ever closes the list, never leaves the page.
        wait(800) { true.takeIf { popup("ListView") == null } }
        return Choice(false, seen.filterNot(Logic::isPlaceholder))
    }

    private fun isLong(list: AccessibilityNodeInfo) = (list.collectionInfo?.rowCount ?: 0) > 60

    private fun rowTexts(list: AccessibilityNodeInfo): List<String> {
        list.refresh()
        return list.all().mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.toList()
    }

    /**
     * Long alphabetical lists (universities, countries): halves the list until it reaches the value,
     * instead of scrolling through thousands of rows. Collects the rows it passes in [seen].
     */
    private fun jumpNear(list: AccessibilityNodeInfo, value: String, seen: MutableSet<String>) {
        if (!isLong(list)) return
        fun go(row: Int): List<String> {
            val before = rowTexts(list)
            list.performAction(AccessibilityAction.ACTION_SCROLL_TO_POSITION.id, Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_ROW_INT, row)
            })
            return wait(250) { rowTexts(list).takeIf { it != before && it.isNotEmpty() } } ?: rowTexts(list)
        }
        var low = 0
        var high = list.collectionInfo.rowCount - 1
        while (low < high) {
            val middle = (low + high) / 2
            val shown = go(middle)
            if (shown.isEmpty()) return
            seen += shown
            if (Logic.sameOption(value, shown) != null) return
            when {
                value.compareTo(shown.first(), ignoreCase = true) < 0 -> high = middle - 1
                value.compareTo(shown.last(), ignoreCase = true) > 0 -> low = middle + 1
                else -> return
            }
        }
    }

    // ---- Files: Chrome opens the phone's file picker ----

    private fun picker() = chrome().firstOrNull { root -> root.all().none { it.className == "android.webkit.WebView" } }

    private fun named(text: String) = picker()?.all()?.firstOrNull { it.text?.toString()?.equals(text, ignoreCase = true) == true }

    /** Touches the attach button, picks the file by name, and checks that the page now shows it. */
    fun attach(button: AccessibilityNodeInfo, name: String): Boolean {
        if (!tap(button)) return false
        // Some phones first ask where the file should come from.
        wait(4000) {
            named(name) ?: run { (named("FormFill") ?: named("Files") ?: named("File Manager") ?: named("Documents"))?.let(::tap); null }
        }
        for (turn in 1..3) {
            // The list moves while it loads, so let it settle and find the file again. The newest is listed first.
            Thread.sleep(700)
            var row: AccessibilityNodeInfo? = named(name) ?: break
            while (row != null && !row.isClickable) row = row.parent
            // A press on the whole row works where the file list allows it; otherwise touch it.
            val pressed = row != null && press(row)
            if (wait(1500) { true.takeIf { picker() == null } } == null) tap(named(name) ?: break)
            if (wait(2000) { true.takeIf { picker() == null } } != null) break
        }
        // Closes the picker only, never the page.
        for (turn in 1..2) if (picker() != null) { back(); Thread.sleep(600) }
        return wait(5000) {
            true.takeIf { page()?.all()?.any { (it.text ?: it.contentDescription)?.toString()?.contains(name) == true } == true }
        } != null
    }

    // ---- Dates: Chrome opens the Android calendar ----

    /** value is YYYY-MM-DD. */
    fun pickDate(box: AccessibilityNodeInfo, value: String): Boolean {
        val (y, m, d) = value.split("-").map { it.toInt() }
        press(box)
        val ok = wait(1200) { byId("date_picker_header_year") }?.let { setDate(it, y, m, d) } ?: false
        if (!ok && byId("button1") != null) back()
        wait(800) { true.takeIf { byId("button1") == null } }
        return ok
    }

    private val dayName = SimpleDateFormat("dd MMMM yyyy", Locale.getDefault())

    private fun days(): List<Pair<Date, AccessibilityNodeInfo>> = byId("month_view")?.let { it.children() }.orEmpty()
        .ifEmptyThen { chrome().asSequence().flatMap { it.all() }.filter { it.className == "android.view.View" } }
        .mapNotNull { n -> n.contentDescription?.let { runCatching { dayName.parse(it.toString()) }.getOrNull() }?.let { it to n } }.toList()

    private fun <T> Sequence<T>.ifEmptyThen(other: () -> Sequence<T>) = if (any()) this else other()

    private fun setDate(yearLabel: AccessibilityNodeInfo, y: Int, m: Int, d: Int): Boolean {
        if (yearLabel.text?.toString() != y.toString()) {
            press(yearLabel)
            val years = wait(800) { popup("ListView") } ?: return false
            val row = wait(5000) {
                years.refresh()
                val shown = years.all().filter { it.text?.toString()?.toIntOrNull() != null }.toList()
                shown.firstOrNull { it.text.toString() == "$y" } ?: run {
                    val first = shown.firstOrNull()?.text?.toString()?.toInt() ?: return@run null
                    years.performAction(if (y < first) AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD else AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    null
                }
            } ?: return false
            press(row)
        }
        val at = Calendar.getInstance()
        fun month(): Int? = days().firstOrNull()?.let { at.time = it.first; at.get(Calendar.YEAR) * 12 + at.get(Calendar.MONTH) }
        val want = y * 12 + m - 1
        for (turn in 0 until 14) {
            val now = wait(800) { month()?.takeIf { turn > 0 || it / 12 == y } } ?: return false
            if (now == want) break
            press(byId(if (now > want) "prev" else "next") ?: return false)
            wait(800) { month()?.takeIf { it != now } }
        }
        val day = days().firstOrNull { at.time = it.first; at.get(Calendar.DAY_OF_MONTH) == d && at.get(Calendar.YEAR) * 12 + at.get(Calendar.MONTH) == want }
        return day != null && press(day.second) && byId("button1")?.let(::press) == true
    }
}
