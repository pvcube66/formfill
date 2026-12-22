package com.vishy.formfill

import android.content.Context
import android.content.SharedPreferences
import java.io.File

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
    /** Whether the Fill button is on screen. */
    var showButton: Boolean
        get() = prefs.getBoolean(BUTTON, true)
        set(v) = prefs.edit().putBoolean(BUTTON, v).apply()
    fun watch(listener: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(listener)

    /** The resume to attach to forms, under the name you gave it. */
    var resumeName: String
        get() = prefs.getString("resume", "")!!
        set(v) = prefs.edit().putString("resume", v).apply()
    val resume = File(context.filesDir, "resume")
    /** The folder you keep your resume in; the newest PDF there is the one attached. */
    var resumeSource: String
        get() = prefs.getString("resumeSource", "")!!
        set(v) = prefs.edit().putString("resumeSource", v).apply()

    /** Only changed by tests, to point at a local stand-in server. */
    val url: String
        get() = prefs.getString("url", null) ?: "https://api.groq.com/openai/v1/chat/completions"

    companion object {
        const val BUTTON = "button"
    }
}
