package com.vishy.formfill

/** One element of the page as Chrome describes it to Android, in reading order. */
data class Snap(
    val role: String,
    val text: String = "",
    val hint: String = "",
    val state: String = "",
    val editable: Boolean = false,
    val multiline: Boolean = false,
    val checked: Boolean = false,
    val heading: Boolean = false,
    /** False for passwords, disabled controls and trap fields kept outside the page. */
    val usable: Boolean = true,
)

/** A question, and which page elements answer it (several for a group of choices). */
class ChromeField(val field: Field, val at: List<Int>)

/** Turns Chrome's list of page elements into questions. Plain logic, so it can be tested without a phone. */
object ChromePage {
    private val PLACEHOLDER = Regex("\\s*(select|choose|search)( one| an option)?\\s*(\\.{2,}|…)?\\s*$", RegexOption.IGNORE_CASE)
    /** Prompts inside a box that say how to answer, not what is asked. */
    private val GENERIC = Regex("^(type|enter|write|your answer|e\\.?g|dd|mm|yyyy|https?:|\\+?\\d)", RegexOption.IGNORE_CASE)
    private val WORD = Regex("[\\p{L}\\p{N}]")

    /** Whether two labels say the same thing, ignoring stars, colons and capitals. */
    private fun same(a: String, b: String): Boolean {
        fun bare(t: String) = t.lowercase().filter { it.isLetterOrDigit() }
        return bare(a) in bare(b) || bare(b) in bare(a)
    }

    private fun kindOf(s: Snap) = when (s.role) {
        "radioButton" -> "radio"
        "checkBox" -> "checks"
        "textFieldWithComboBox", "comboBoxMenuButton" -> "combo"
        "comboBoxSelect", "popUpButton-spinner" -> "select"
        "date" -> "date"
        "spinButton" -> if (s.editable) "number" else null
        "searchBox" -> "skip"
        else -> if (!s.editable) null else if (s.multiline) "long" else "text"
    }

    private val RESUME = Regex("\\b(resume|résumé|cv|curriculum vitae)\\b", RegexOption.IGNORE_CASE)
    private val ATTACH = Regex("\\b(attach|upload|choose file|browse|click to|select file)\\b", RegexOption.IGNORE_CASE)
    private val DOCUMENT = Regex("\\.(pdf|docx?)\\b", RegexOption.IGNORE_CASE)

    /** The element to touch to attach a resume, or null when the page asks for none or already has one. */
    fun resumeButton(snaps: List<Snap>): Int? {
        for ((i, s) in snaps.withIndex()) {
            if (!s.usable || s.editable || !ATTACH.containsMatchIn(s.text)) continue
            val above = snaps.subList(maxOf(0, i - 6), i).map { it.text }.filter { it.isNotBlank() }
            // The nearest words that name a document decide whether this is for the resume.
            val about = (listOf(s.text) + above.reversed()).firstOrNull { RESUME.containsMatchIn(it) || it.contains("cover letter", true) }
            if (about == null || !RESUME.containsMatchIn(about)) continue
            val near = snaps.subList(maxOf(0, i - 3), minOf(snaps.size, i + 4))
            // "report.pdf" beside the button means a file is already there; "PDF, DOC, max 4 MB" does not.
            if (near.any { DOCUMENT.containsMatchIn(it.text) && !it.text.contains(",") }) continue
            return i
        }
        return null
    }

    /** Positions of the dropdowns built by the website, in page order. */
    fun dropdowns(snaps: List<Snap>) = snaps.indices.filter { kindOf(snaps[it]) == "combo" && snaps[it].usable }

    /** Whether the dropdown at this position has a chosen value, not just text typed to search its list. */
    fun holdsValue(snaps: List<Snap>, at: Int): Boolean {
        val prompt = snaps.subList(maxOf(0, at - 3), at).takeLastWhile { kindOf(it) == null }.any { it.text.isNotBlank() && Logic.isPlaceholder(it.text) }
        return !prompt && read(snaps).any { it.at[0] == at && it.field.current.isNotBlank() }
    }

    /** Whether the page asks for enough to be a form, so a lone search or sign-up box does not count. */
    fun isForm(snaps: List<Snap>) = read(snaps).count { it.field.kind !in setOf("radio", "checks", "checkbox") } >= 2 || resumeButton(snaps) != null

    fun read(snaps: List<Snap>): List<ChromeField> {
        val out = ArrayList<ChromeField>()
        var texts = ArrayList<String>() // Since the last control.
        var section = ""
        var group = ArrayList<Int>()
        var groupQuestion = ""

        fun add(kind: String, label: String, value: String, at: List<Int>, options: List<String> = emptyList(), hint: String = "") {
            val clean = label.replace(Regex("\\s+"), " ").trim()
            if (WORD.containsMatchIn(clean)) out.add(ChromeField(
                Field(out.size, clean.take(400), kind, value, options, clean.endsWith("*"), section.take(120), hint.take(120)), at))
        }
        fun closeGroup() {
            if (group.isEmpty()) return
            val options = group.map { snaps[it].text.trim() }
            val ticked = group.filter { snaps[it].checked }.joinToString(" | ") { snaps[it].text.trim() }
            if (snaps[group[0]].role == "checkBox" && group.size == 1) {
                val q = groupQuestion.takeIf { it.endsWith("?") || it.endsWith(":") }.orEmpty()
                add("checkbox", "$q ${options[0]}", if (ticked.isEmpty()) "" else "true", group)
            } else {
                add(kindOf(snaps[group[0]])!!, groupQuestion.ifEmpty { options.joinToString(" / ") }, ticked, group, options)
            }
            group = ArrayList()
        }

        for ((i, s) in snaps.withIndex()) {
            val kind = kindOf(s)
            if (kind == null) {
                val t = s.text.trim()
                if (s.heading && t.isNotEmpty()) section = t
                if (WORD.containsMatchIn(t)) texts.add(t)
                continue
            }
            val captions = (group + i).map { snaps[it].text.trim() }
            val said = if (kind == "radio" || kind == "checks") texts.filter { it !in captions } else texts
            val before = said.lastOrNull().orEmpty()
            val hint = s.hint.trim()
            if (kind == "radio" || kind == "checks") {
                if (!s.usable || s.text.isBlank()) { texts = ArrayList(); continue }
                // Text that is not a caption between two choices is the next question.
                if (group.isNotEmpty() && (snaps[group[0]].role != s.role || before.isNotEmpty())) closeGroup()
                if (group.isEmpty()) groupQuestion = before
                group.add(i)
                texts = ArrayList()
                continue
            }
            closeGroup()
            if (s.usable) when (kind) {
                "combo" -> {
                    val label = hint.replace(PLACEHOLDER, "").ifBlank { if (Logic.isPlaceholder(before)) said.dropLast(1).lastOrNull().orEmpty() else before }
                    // The chosen value is drawn as text just before the box.
                    val shown = s.text.ifBlank { before }
                    val chosen = shown.takeUnless { Logic.isPlaceholder(it) || it.trim('*', ' ') in label || label in it || PLACEHOLDER.containsMatchIn(hint) }
                    add(kind, label, chosen.orEmpty(), listOf(i))
                }
                "select", "number" -> {
                    // Chrome writes these as "value, label", or only the label while empty.
                    val label = hint.ifEmpty { before.ifEmpty { s.text } }
                    val value = s.text.trim().removeSuffix(label).trimEnd(',', ' ')
                    add(kind, label, if (Logic.isPlaceholder(value)) "" else value, listOf(i))
                }
                "text", "long", "date" -> {
                    // A box can be known only by its grey sample, like "John Doe", so keep the words above it too.
                    val apart = hint.isNotEmpty() && before.isNotEmpty() && before.length <= 80 && !same(before, hint)
                    val label = when {
                        hint.isEmpty() -> before
                        !apart -> hint
                        GENERIC.containsMatchIn(hint) -> before
                        else -> "$before (box shows: $hint)"
                    }
                    add(kind, label, s.text, listOf(i), hint = if (hint == label) "" else hint)
                }
            }
            texts = ArrayList()
        }
        closeGroup()
        return out
    }

    /** The start of the page, which says what the job is and where. */
    fun about(snaps: List<Snap>): String {
        val out = StringBuilder()
        for (t in snaps.map { it.text.trim() }.filter { it.length > 1 }.distinct()) {
            if (out.length > 3000) break
            out.append(t).append(' ')
        }
        return out.toString().take(3000)
    }

    /**
     * Which suggestion means the wanted place ("City, State, Country"), or -1 if unclear.
     * The same city name in another state is not enough.
     */
    fun bestPlace(wanted: String, offered: List<String>): Int {
        fun parts(s: String) = s.lowercase().split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val want = parts(wanted)
        if (want.isEmpty()) return -1
        val rows = offered.withIndex().filter { it.value.trim().lowercase().startsWith(want[0]) }
            .map { Triple(it.index, parts(it.value), want.count { w -> w in it.value.lowercase() }) }
            .filter { it.third >= minOf(2, want.size) }
        val top = rows.maxOfOrNull { it.third } ?: return -1
        val tied = rows.filter { it.third == top }.sortedBy { it.second.size }
        // Of equal matches take the plainest, but only if the others just add detail to it.
        return if (tied.all { it.second.containsAll(tied[0].second) }) tied[0].first else -1
    }
}
