package com.vishy.formfill

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlin.concurrent.thread

private const val PICK_RESUME = 1

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var key: EditText
    private lateinit var model: EditText
    private lateinit var profile: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        PDFBoxResourceLoader.init(applicationContext)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
            fitsSystemWindows = true
        }
        fun label(t: String) = column.addView(TextView(this).apply { text = t; setPadding(0, 32, 0, 8) })
        fun button(t: String, action: () -> Unit) =
            column.addView(Button(this).apply { text = t; setOnClickListener { action() } })
        fun input(type: Int, lines: Int = 1) = EditText(this).apply {
            inputType = type
            minLines = lines
            column.addView(this)
        }

        label("1. Groq API key")
        key = input(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        label("Groq model")
        model = input(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)
        label("2. Your details (one per line, for example \"Notice period: 30 days\")")
        button("Import resume (PDF)") {
            save()
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/pdf"), PICK_RESUME)
        }
        profile = input(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE, lines = 8)
        button("Save") { save(); toast("Saved") }
        label("3. Open a form here and tap Fill. You can also share a form link to FormFill.")
        button("Open form browser") { save(); startActivity(Intent(this, BrowserActivity::class.java)) }
        label("Backup: turn on FormFill to get a Fill button inside Chrome.")
        button("Open accessibility settings") { save(); startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

        setContentView(ScrollView(this).apply { addView(column) })
    }

    // Reload each time: "Remember" in the browser adds to the details.
    override fun onResume() {
        super.onResume()
        key.setText(store.key)
        model.setText(store.model)
        profile.setText(store.profile)
    }

    override fun onPause() {
        save()
        super.onPause()
    }

    private fun save() {
        store.key = key.text.toString().trim()
        store.model = model.text.toString().trim()
        store.profile = profile.text.toString()
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (requestCode != PICK_RESUME || resultCode != RESULT_OK || uri == null) return
        toast("Reading your resume…")
        thread {
            val result = runCatching {
                val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                val text = PDDocument.load(bytes).use { PDFTextStripper().getText(it) }
                store.resume.writeBytes(bytes) // Kept for forms that ask for the file.
                check(text.isNotBlank()) { "This PDF has no readable text (it may be a scan)." }
                Groq.ask(
                    store,
                    "Turn this resume into plain lines of the form \"Name: value\" covering contact details, " +
                        "links, education, work history, skills and projects. Use only what the resume says.",
                    text,
                    json = false,
                )
            }
            runOnUiThread {
                result.onSuccess {
                    // Added below what is there, so nothing you wrote is lost.
                    store.profile = listOf(it.trim(), store.profile.trim()).filter(String::isNotEmpty).joinToString("\n\n")
                    profile.setText(store.profile)
                    toast("Added. Check the details.")
                }.onFailure { toast(it.message ?: "Could not read the resume.") }
            }
        }
    }
}
