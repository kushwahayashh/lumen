package com.lumen.tv.data

import android.content.Context

/**
 * Lightweight SharedPreferences store for per-file playback progress.
 * Powers auto-resume in PlayerScreen and the thin progress bar on Library rows.
 */
object WatchProgressStore {
    private const val PREFS_NAME = "lumen_watch_progress"
    private const val MIN_SAVE_MS = 10_000L
    private const val COMPLETE_FRACTION = 0.95f

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(context: Context, path: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val editor = prefs(context).edit()
        val fraction = positionMs.toFloat() / durationMs.toFloat()
        if (positionMs < MIN_SAVE_MS || fraction >= COMPLETE_FRACTION) {
            editor.remove("pos:$path").remove("dur:$path").apply()
        } else {
            editor.putLong("pos:$path", positionMs).putLong("dur:$path", durationMs).apply()
        }
    }

    fun getPositionMs(context: Context, path: String): Long =
        prefs(context).getLong("pos:$path", 0L).coerceAtLeast(0L)

    fun getFraction(context: Context, path: String): Float {
        val p = prefs(context)
        val pos = p.getLong("pos:$path", 0L)
        val dur = p.getLong("dur:$path", 0L)
        if (pos <= 0L || dur <= 0L) return 0f
        return (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
    }

    fun hasAny(context: Context): Boolean = prefs(context).all.isNotEmpty()

    fun clearAll(context: Context) {
        prefs(context).edit().clear().apply()
    }
}
