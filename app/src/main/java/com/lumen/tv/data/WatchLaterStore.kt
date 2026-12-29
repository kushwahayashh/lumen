package com.lumen.tv.data

import android.content.Context

/**
 * Lightweight SharedPreferences store for Watch Later bookmarks on DetailsScreen.
 */
object WatchLaterStore {
    private const val PREFS_NAME = "lumen_watch_later"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun key(mediaType: String, id: Int) = "$mediaType:$id"

    fun isSaved(context: Context, mediaType: String, id: Int): Boolean =
        prefs(context).getBoolean(key(mediaType, id), false)

    fun toggle(context: Context, mediaType: String, id: Int): Boolean {
        val k = key(mediaType, id)
        val p = prefs(context)
        val next = !p.getBoolean(k, false)
        if (next) {
            p.edit().putBoolean(k, true).apply()
        } else {
            p.edit().remove(k).apply()
        }
        return next
    }
}
