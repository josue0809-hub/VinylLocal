package com.vinyllocal.app.data

import android.content.Context

/** Guarda las carpetas extra que el usuario eligió (URIs de árbol del sistema). */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun folders(): Set<String> = HashSet(prefs.getStringSet(KEY, emptySet()) ?: emptySet())

    fun add(uri: String) = prefs.edit().putStringSet(KEY, folders() + uri).apply()
    fun remove(uri: String) = prefs.edit().putStringSet(KEY, folders() - uri).apply()

    fun sort(): String = prefs.getString("sort", "artist") ?: "artist"
    fun setSort(value: String) = prefs.edit().putString("sort", value).apply()

    private companion object { const val KEY = "folders" }
}
