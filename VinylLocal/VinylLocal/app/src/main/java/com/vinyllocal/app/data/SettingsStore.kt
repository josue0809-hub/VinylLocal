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

    fun showDoor(): Boolean = prefs.getBoolean("door", true)
    fun setShowDoor(on: Boolean) = prefs.edit().putBoolean("door", on).apply()

    fun favorites(): Set<String> = HashSet(prefs.getStringSet("favs", emptySet()) ?: emptySet())
    fun setFavorite(id: String, on: Boolean) {
        val cur = favorites()
        prefs.edit().putStringSet("favs", if (on) cur + id else cur - id).apply()
    }

    private companion object { const val KEY = "folders" }
}
