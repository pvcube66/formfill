package com.vishy.formfill

import android.content.Context

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("formfill", Context.MODE_PRIVATE)

    var key: String
        get() = prefs.getString("key", "")!!
        set(v) = prefs.edit().putString("key", v).apply()
    var model: String
        get() = prefs.getString("model", "")!!.ifBlank { "openai/gpt-oss-120b" }
        set(v) = prefs.edit().putString("model", v).apply()
    var profile: String
        get() = prefs.getString("profile", "")!!
        set(v) = prefs.edit().putString("profile", v).apply()
    /** Only changed by tests, to point at a local stand-in server. */
    val url: String
        get() = prefs.getString("url", null) ?: "https://api.groq.com/openai/v1/chat/completions"
}
