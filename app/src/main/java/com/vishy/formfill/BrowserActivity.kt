package com.vishy.formfill

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.util.Log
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

class BrowserActivity : Activity() {
    private lateinit var view: GeckoView
    private lateinit var address: EditText
    /** Open pages, newest last. Sign-in windows open on top and close themselves. */
    private val sessions = ArrayList<GeckoSession>()
    private val canGoBack = HashSet<GeckoSession>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        view = GeckoView(this)
        address = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            hint = "Form link"
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, _, _ -> open(text.toString()); true }
        }
        val fill = Button(this).apply { text = "Fill"; setOnClickListener { fill() } }
        val bar = LinearLayout(this).apply {
            addView(address, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(fill)
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(bar)
            addView(view, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        })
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
        val started = System.currentTimeMillis()
        Browser.ask(JSONObject().put("type", "scan")) { result ->
            val message = result.fold({ it.getJSONArray("frames").toString() }, { it.message.orEmpty() })
            Log.i("FormFill", "scan ${System.currentTimeMillis() - started} ms $message")
            toast(message)
        }
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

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
