package com.architector.divora

import android.content.Context

object Prefs {
    private const val NAME = "divora"
    const val DEFAULT_MODEL = "gemini-3.5-flash"

    private fun sp(c: Context) = c.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun getKey(c: Context) = sp(c).getString("key", "") ?: ""
    fun setKey(c: Context, v: String) = sp(c).edit().putString("key", v).apply()

    fun getModel(c: Context) = sp(c).getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
    fun setModel(c: Context, v: String) = sp(c).edit().putString("model", v).apply()

    fun getLang(c: Context) = sp(c).getString("lang", "ru-RU") ?: "ru-RU"
    fun setLang(c: Context, v: String) = sp(c).edit().putString("lang", v).apply()

    fun getPersona(c: Context): String {
        val def = c.getString(R.string.default_persona)
        return sp(c).getString("persona", def) ?: def
    }
    fun setPersona(c: Context, v: String) = sp(c).edit().putString("persona", v).apply()

    fun getVideo(c: Context) = sp(c).getString("video", "") ?: ""
    fun setVideo(c: Context, v: String) = sp(c).edit().putString("video", v).apply()

    fun getHoloOn(c: Context) = sp(c).getBoolean("holo_on", true)
    fun setHoloOn(c: Context, v: Boolean) = sp(c).edit().putBoolean("holo_on", v).apply()

    /** Hologram opacity in percent (0..60). */
    fun getHoloAlpha(c: Context) = sp(c).getInt("holo_alpha", 18)
    fun setHoloAlpha(c: Context, v: Int) = sp(c).edit().putInt("holo_alpha", v).apply()
}
