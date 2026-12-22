package com.vishy.formfill

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Groq {
    /** Blocking call; run it off the main thread. Returns the reply text. */
    fun ask(store: Store, system: String, user: String, json: Boolean): String {
        check(store.key.isNotBlank()) { "Add your Groq key in the FormFill app first" }
        val body = JSONObject()
            .put("model", store.model)
            .put("temperature", 0.2)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
        // Long hidden reasoning doubled the wait without better answers.
        if ("gpt-oss" in store.model) body.put("reasoning_effort", "low")
        if (json) body.put("response_format", JSONObject().put("type", "json_object"))

        val c = URL(store.url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 60000
            c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer ${store.key}")
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val ok = c.responseCode in 200..299
            val text = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            check(ok) {
                val why = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("")
                "Groq error ${c.responseCode}. $why"
            }
            return JSONObject(text).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        } finally {
            c.disconnect()
        }
    }
}
