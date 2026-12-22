package com.vishy.formfill

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.util.Base64
import android.util.Log
import android.view.View
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import kotlin.concurrent.thread

class BrowserActivity : Activity() {
    private lateinit var view: GeckoView
    private lateinit var address: EditText
    private lateinit var fillButton: Button
    private lateinit var prompts: Prompts
    private var busy = false
    /** Open pages, newest last. Sign-in windows open on top and close themselves. */
    private val sessions = ArrayList<GeckoSession>()
    private val canGoBack = HashSet<GeckoSession>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        prompts = Prompts(this)
        view = GeckoView(this)
        address = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            hint = "Form link"
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, _, _ -> open(text.toString()); true }
        }
        fillButton = Button(this).apply { text = "Fill"; setOnClickListener { fill() } }
        val bar = LinearLayout(this).apply {
            addView(address, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(fillButton)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(bar)
            addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        // Dark status icons on a light screen; by default they are white and vanish.
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        @Suppress("DEPRECATION")
        if (!night) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        val first = prepare(GeckoSession())
        first.open(Browser.runtime(this))
        show(first)
        open(linkFrom(intent).orEmpty())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        linkFrom(intent)?.let(::open)
    }

    /** A link that was opened with, or shared to, the app. */
    private fun linkFrom(intent: Intent): String? =
        intent.dataString ?: intent.getStringExtra(Intent.EXTRA_TEXT)
            ?.let { Regex("https?://\\S+").find(it)?.value }

    private fun open(typed: String) {
        val text = typed.trim()
        if (text.isEmpty()) return
        val url = when {
            Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(text) -> text
            '.' in text && ' ' !in text -> "https://$text"
            else -> "https://www.google.com/search?q=" + Uri.encode(text)
        }
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(address.windowToken, 0)
        view.requestFocus()
        sessions.last().loadUri(url)
    }

    private fun prepare(session: GeckoSession): GeckoSession {
        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                s: GeckoSession, url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, hasUserGesture: Boolean,
            ) {
                // Links can carry sign-in codes, so never log them in a real build.
                if (BuildConfig.DEBUG) Log.i("FormFill", "at $url")
                if (s === sessions.lastOrNull() && !address.hasFocus()) address.setText(url)
            }
            override fun onCanGoBack(s: GeckoSession, can: Boolean) {
                if (can) canGoBack.add(s) else canGoBack.remove(s)
            }
            // Only real web pages: a page must not be able to open other apps or files.
            override fun onLoadRequest(s: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest) =
                GeckoResult.fromValue(
                    if (Regex("^(https?|about|blob|data):").containsMatchIn(request.uri)) AllowOrDeny.ALLOW
                    else AllowOrDeny.DENY)
            override fun onNewSession(s: GeckoSession, uri: String): GeckoResult<GeckoSession> {
                val child = prepare(GeckoSession()) // The engine opens it itself.
                view.post { show(child) }
                return GeckoResult.fromValue(child)
            }
        }
        session.promptDelegate = prompts
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(s: GeckoSession) = close(s)
            override fun onCrash(s: GeckoSession) = recover(s)
            override fun onKill(s: GeckoSession) = recover(s)
        }
        return session
    }

    private fun recover(s: GeckoSession) {
        toast("The page stopped and was reopened.")
        s.open(Browser.runtime(this))
        s.loadUri(address.text.toString())
    }

    private fun show(session: GeckoSession) {
        if (session !in sessions) sessions.add(session)
        val controller = Browser.runtime(this).webExtensionController
        sessions.forEach { controller.setTabActive(it, it === session) }
        view.releaseSession()
        view.setSession(session)
    }

    private fun close(session: GeckoSession) {
        if (sessions.size < 2 || !sessions.remove(session)) return
        canGoBack.remove(session)
        show(sessions.last())
        session.close()
    }

    private fun fill() {
        if (busy) return
        val store = Store(this)
        if (store.profile.isBlank()) return toast("Add your details in the FormFill app first.")
        val started = SystemClock.elapsedRealtime()
        working(true)
        ask(JSONObject().put("type", "scan")) { scanned ->
            val page = PageForm.read(scanned)
            val open = page.fillable()
            if (open.isEmpty() && page.files().isEmpty()) return@ask done("No empty fields found on this page.")
            thread {
                val result = runCatching {
                    if (open.isEmpty()) return@runCatching emptyMap()
                    val prompt = Logic.userPrompt(store.profile, "${page.title}\n${page.about}", open.map { it.field })
                    val answers = page.answers(Groq.ask(store, PageForm.systemPrompt(), prompt, json = true), store.profile)
                    val written = page.written(answers)
                    if (written.isEmpty()) return@runCatching answers
                    val request = PageForm.checkerRequest(store.profile, written, answers)
                    page.checked(answers, Groq.ask(store, PageForm.checkerPrompt(), request, json = true))
                }
                runOnUiThread {
                    result.onSuccess { put(page, open.size + page.files().size, it + resumeFor(page, store), started) }
                        .onFailure { done(it.message ?: "Could not reach Groq.") }
                }
            }
        }
    }

    /** The saved resume for each upload button that asks for one. */
    private fun resumeFor(page: PageForm, store: Store): Map<Int, Any> {
        if (!store.resume.exists() || page.resumes().isEmpty()) return emptyMap()
        val data = Base64.encodeToString(store.resume.readBytes(), Base64.NO_WRAP)
        val file = JSONObject().put("name", "resume.pdf").put("data", data)
        return page.resumes().associate { it.field.id to file }
    }

    private fun put(page: PageForm, asked: Int, answers: Map<Int, Any>, started: Long) {
        if (answers.isEmpty()) return done("Your details do not answer any field on this page.")
        ask(JSONObject().put("type", "fill").put("answers", page.toFrames(answers))) { reply ->
            val kept = PageForm.filledKeys(reply)
            val filled = kept.size
            if (BuildConfig.DEBUG) page.fields
                .filter { it.field.id in answers && "${it.frame}:${it.local}" !in kept }
                .forEach { Log.i("FormFill", "did not stick: ${it.field.kind} ${it.field.label.take(60)}") }
            Log.i("FormFill", "filled $filled of $asked in ${SystemClock.elapsedRealtime() - started} ms")
            val left = asked - filled + page.declarations()
            done("Filled $filled, left $left for you. Check the answers, then submit yourself.")
        }
    }

    /** Asks the page something; if that fails, ends the run and says why. */
    private fun ask(request: JSONObject, then: (JSONObject) -> Unit) = Browser.ask(request) { result ->
        if (!isDestroyed) result.mapCatching(then).onFailure { done(it.message ?: "Something went wrong.") }
    }

    private fun working(on: Boolean) {
        busy = on
        fillButton.isEnabled = !on
        fillButton.text = if (on) "…" else "Fill"
    }

    private fun done(message: String) {
        working(false)
        toast(message)
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) =
        prompts.onFilePicked(requestCode, resultCode, data)

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val top = sessions.last()
        when {
            top in canGoBack -> top.goBack()
            sessions.size > 1 -> close(top)
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    override fun onDestroy() {
        view.releaseSession()
        sessions.forEach { it.close() }
        super.onDestroy()
    }
}
