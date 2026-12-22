package com.vishy.formfill

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Groq {
    /** Checks written answers. Groq limits each model separately, so a second one doubles the free allowance. */
    const val CHECKER = "qwen/qwen3.8-27b"

    /** Blocking call; run it off the main thread. Returns the reply text. */
    fun ask(store: Store, system: String, user: String, json: Boolean, model: String = store.model): String {
        check(store.key.isNotBlank()) { "Add your Groq key in the FormFill app first" }
        val body = JSONObject()
            .put("model", model)
            .put("temperature", 0)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
        // Long hidden reasoning doubled the wait without better answers.
        if ("gpt-oss" in model) body.put("reasoning_effort", "low")
        if ("qwen" in model) body.put("reasoning_effort", "none")
        if (json) body.put("response_format", JSONObject().put("type", "json_object"))

        val sent = body.toString().toByteArray()
        // The free plan allows few words per minute; a short wait usually clears it.
        repeat(2) { try { return post(store, sent) } catch (e: Busy) { Thread.sleep(e.waitMs) } }
        return post(store, sent)
    }

    private class Busy(val waitMs: Long, message: String) : IllegalStateException(message)

    private const val LONGEST_WAIT_S = 30.0

    private fun post(store: Store, body: ByteArray): String {
        val c = URL(store.url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer ${store.key}")
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body) }
            val ok = c.responseCode in 200..299
            val text = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            if (!ok) {
                val why = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("")
                val message = "Groq error ${c.responseCode}. $why"
                val wait = c.getHeaderField("Retry-After")?.toDoubleOrNull()
                if (c.responseCode == 429 && wait != null && wait <= LONGEST_WAIT_S) throw Busy((wait * 1000).toLong() + 250, message)
                error(message)
            }
            return JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        } finally {
            c.disconnect()
        }
    }
}
