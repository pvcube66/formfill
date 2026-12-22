package com.vishy.formfill

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.InputType
import android.widget.EditText
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ButtonPrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.ChoicePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.DateTimePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.FilePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import java.util.Calendar
import java.util.Locale

private const val PICK_FILE = 2

/** Pop-ups the browser engine leaves to the app: dropdowns, calendars, messages and file pickers. */
class Prompts(private val activity: Activity) : PromptDelegate {
    private var file: Pair<FilePrompt, GeckoResult<PromptResponse>>? = null

    /** Shows a dialog that answers exactly once; closing it any other way dismisses the prompt. */
    private fun show(
        prompt: PromptDelegate.BasePrompt,
        build: (AlertDialog.Builder, (PromptResponse) -> Unit) -> Unit,
    ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        if (activity.isFinishing) return GeckoResult.fromValue(prompt.dismiss())
        val answer = { r: PromptResponse -> result.complete(r) }
        val builder = AlertDialog.Builder(activity).setTitle(prompt.title)
        build(builder, answer)
        builder.setOnDismissListener { if (!prompt.isComplete) answer(prompt.dismiss()) }
        builder.show()
        return result
    }

    override fun onAlertPrompt(session: GeckoSession, prompt: PromptDelegate.AlertPrompt) =
        show(prompt) { d, _ -> d.setMessage(prompt.message).setPositiveButton("OK", null) }

    override fun onButtonPrompt(session: GeckoSession, prompt: ButtonPrompt) = show(prompt) { d, answer ->
        d.setMessage(prompt.message)
            .setPositiveButton("OK") { _, _ -> answer(prompt.confirm(ButtonPrompt.Type.POSITIVE)) }
            .setNegativeButton("Cancel") { _, _ -> answer(prompt.confirm(ButtonPrompt.Type.NEGATIVE)) }
    }

    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: PromptDelegate.BeforeUnloadPrompt) =
        show(prompt) { d, answer ->
            d.setMessage("Leave this page? What you entered may be lost.")
                .setPositiveButton("Leave") { _, _ -> answer(prompt.confirm(AllowOrDeny.ALLOW)) }
                .setNegativeButton("Stay") { _, _ -> answer(prompt.confirm(AllowOrDeny.DENY)) }
        }

    override fun onTextPrompt(session: GeckoSession, prompt: PromptDelegate.TextPrompt) = show(prompt) { d, answer ->
        val input = EditText(activity).apply { inputType = InputType.TYPE_CLASS_TEXT; setText(prompt.defaultValue) }
        d.setMessage(prompt.message).setView(input)
            .setPositiveButton("OK") { _, _ -> answer(prompt.confirm(input.text.toString())) }
            .setNegativeButton("Cancel", null)
    }

    override fun onChoicePrompt(session: GeckoSession, prompt: ChoicePrompt) = show(prompt) { d, answer ->
        // Grouped dropdowns nest their options one level down.
        val rows = prompt.choices.flatMap { c -> c.items?.toList() ?: listOf(c) }.filter { !it.separator && !it.disabled }
        val names = rows.map { it.label }.toTypedArray<CharSequence>()
        if (prompt.type == ChoicePrompt.Type.MULTIPLE) {
            val on = BooleanArray(rows.size) { rows[it].selected }
            d.setMultiChoiceItems(names, on) { _, i, checked -> on[i] = checked }
                .setPositiveButton("OK") { _, _ ->
                    answer(prompt.confirm(rows.filterIndexed { i, _ -> on[i] }.map { it.id }.toTypedArray()))
                }
        } else {
            d.setSingleChoiceItems(names, rows.indexOfFirst { it.selected }) { dialog, i ->
                answer(prompt.confirm(rows[i].id))
                dialog.dismiss()
            }
        }
    }

    override fun onDateTimePrompt(session: GeckoSession, prompt: DateTimePrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        val now = Calendar.getInstance()
        val old = Regex("\\d+").findAll(prompt.defaultValue.orEmpty()).map { it.value.toInt() }.toList()
        val timeOnly = prompt.type == DateTimePrompt.Type.TIME
        val dismissed = { if (!prompt.isComplete) result.complete(prompt.dismiss()) }

        fun askTime(date: String) {
            val at = if (timeOnly) 0 else 3
            var picked = false
            TimePickerDialog(activity, { _, h, m ->
                picked = true
                result.complete(prompt.confirm(date + String.format(Locale.US, "%02d:%02d", h, m)))
            }, old.getOrElse(at) { 10 }, old.getOrElse(at + 1) { 0 }, true)
                .apply { setOnDismissListener { if (!picked) dismissed() } }.show()
        }

        if (timeOnly) { askTime(""); return result }
        // A week has no day of its own, so its old value cannot open the calendar.
        val start = if (prompt.type == DateTimePrompt.Type.WEEK) emptyList() else old
        var picked = false
        DatePickerDialog(activity, { _, y, m, day ->
            picked = true
            val date = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, day)
            when (prompt.type) {
                DateTimePrompt.Type.MONTH -> result.complete(prompt.confirm(date.take(7)))
                DateTimePrompt.Type.WEEK -> {
                    val d = java.time.LocalDate.of(y, m + 1, day)
                    val iso = java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR
                    val year = d.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR)
                    result.complete(prompt.confirm(String.format(Locale.US, "%04d-W%02d", year, d.get(iso))))
                }
                DateTimePrompt.Type.DATETIME_LOCAL -> askTime(date + "T")
                else -> result.complete(prompt.confirm(date))
            }
        }, start.getOrElse(0) { now.get(Calendar.YEAR) }, start.getOrElse(1) { now.get(Calendar.MONTH) + 1 } - 1,
            start.getOrElse(2) { now.get(Calendar.DAY_OF_MONTH) })
            .apply { setOnDismissListener { if (!picked) dismissed() } }.show()
        return result
    }

    override fun onFilePrompt(session: GeckoSession, prompt: FilePrompt): GeckoResult<PromptResponse> {
        file?.let { (old, waiting) -> if (!old.isComplete) waiting.complete(old.dismiss()) }
        val result = GeckoResult<PromptResponse>()
        // Sites may list endings such as ".pdf", which the Android picker does not understand.
        val types = prompt.mimeTypes.orEmpty().filter { '/' in it }.toTypedArray()
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, prompt.type == FilePrompt.Type.MULTIPLE)
        if (types.isNotEmpty() && types.size == prompt.mimeTypes?.size) pick.putExtra(Intent.EXTRA_MIME_TYPES, types)
        file = prompt to result
        try {
            @Suppress("DEPRECATION") activity.startActivityForResult(pick, PICK_FILE)
        } catch (e: ActivityNotFoundException) {
            file = null
            return GeckoResult.fromValue(prompt.dismiss())
        }
        return result
    }

    fun onFilePicked(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != PICK_FILE) return
        val (prompt, result) = file ?: return
        file = null
        val clip = data?.clipData
        val uris = if (clip != null) List(clip.itemCount) { clip.getItemAt(it).uri } else listOfNotNull(data?.data)
        result.complete(
            if (resultCode != Activity.RESULT_OK || uris.isEmpty()) prompt.dismiss()
            else if (prompt.type == FilePrompt.Type.MULTIPLE) prompt.confirm(activity, uris.toTypedArray())
            else prompt.confirm(activity, uris.first()))
    }
}
