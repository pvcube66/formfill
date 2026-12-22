package com.vishy.formfill

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.WebExtension

/** The browser engine and the link to our extension. One per app process. */
object Browser {
    private const val TAG = "FormFill"
    private const val TIMEOUT_MS = 15_000L
    private val main = Handler(Looper.getMainLooper())
    private var engine: GeckoRuntime? = null
    private var port: WebExtension.Port? = null
    private var lastId = 0
    private val waiting = HashMap<Int, (Result<JSONObject>) -> Unit>()

    fun runtime(context: Context): GeckoRuntime = engine ?: GeckoRuntime.create(
        context.applicationContext,
        GeckoRuntimeSettings.Builder().consoleOutput(BuildConfig.DEBUG).build(),
    ).also { engine = it; loadExtension(it) }

    private fun loadExtension(runtime: GeckoRuntime) {
        runtime.webExtensionController
            .ensureBuiltIn("resource://android/assets/filler/", "filler@formfill.vishy.com")
            .accept(
                { ext -> main.post { ext?.setMessageDelegate(onConnect, "browser") } },
                { e -> Log.e(TAG, "Extension did not load", e) },
            )
    }

    private val onConnect = object : WebExtension.MessageDelegate {
        override fun onConnect(p: WebExtension.Port) {
            port = p
            p.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, from: WebExtension.Port) {
                    val reply = message as? JSONObject ?: return
                    val then = waiting.remove(reply.optInt("id")) ?: return
                    val error = reply.optString("error")
                    then(if (error.isEmpty()) Result.success(reply) else Result.failure(IllegalStateException(error)))
                }
                override fun onDisconnect(from: WebExtension.Port) { if (port === from) port = null }
            })
        }
    }

    /** Sends a request to the page and always answers, even if the page never does. Main thread only. */
    fun ask(request: JSONObject, then: (Result<JSONObject>) -> Unit) {
        val p = port ?: return then(Result.failure(IllegalStateException("The browser is still starting. Try again.")))
        val id = ++lastId
        waiting[id] = then
        p.postMessage(request.put("id", id))
        main.postDelayed({
            waiting.remove(id)?.invoke(Result.failure(IllegalStateException("The page did not answer.")))
        }, TIMEOUT_MS)
    }
}
