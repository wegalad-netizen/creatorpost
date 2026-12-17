package com.creatorpost

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Drafts and upload history, persisted as JSON in SharedPreferences. */
class Store(ctx: Context) {

    companion object {
        const val KEY_DRAFTS = "drafts"
        const val KEY_HISTORY = "history"
    }

    class Entry {
        var title = ""
        var caption = ""
        var tags = ""
        var videoName = ""
        var uri = ""
        var time = 0L
        var views = 0

        fun fullText(): String = listOf(title, caption, tags)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private val prefs = ctx.getSharedPreferences("creatorpost", Context.MODE_PRIVATE)

    fun addDraft(e: Entry) = add(KEY_DRAFTS, e)

    fun addHistory(e: Entry) = add(KEY_HISTORY, e)

    fun getDrafts(): List<Entry> = get(KEY_DRAFTS)

    fun getHistory(): List<Entry> = get(KEY_HISTORY)

    fun remove(key: String, index: Int) {
        try {
            val old = load(key)
            val next = JSONArray()
            for (i in 0 until old.length()) if (i != index) next.put(old.get(i))
            prefs.edit().putString(key, next.toString()).apply()
        } catch (e: Exception) {
        }
    }

    fun updateViews(key: String, index: Int, views: Int) {
        try {
            val arr = load(key)
            val o = arr.getJSONObject(index)
            o.put("views", views)
            arr.put(index, o)
            prefs.edit().putString(key, arr.toString()).apply()
        } catch (e: Exception) {
        }
    }

    private fun add(key: String, e: Entry) {
        try {
            val o = JSONObject()
            o.put("title", e.title)
            o.put("caption", e.caption)
            o.put("tags", e.tags)
            o.put("videoName", e.videoName)
            o.put("uri", e.uri)
            o.put("time", if (e.time > 0) e.time else System.currentTimeMillis())
            o.put("views", e.views)
            val old = load(key)
            val arr = JSONArray()
            arr.put(o)
            for (i in 0 until old.length()) arr.put(old.get(i))
            prefs.edit().putString(key, arr.toString()).apply()
        } catch (e: Exception) {
        }
    }

    private fun get(key: String): List<Entry> {
        val out = mutableListOf<Entry>()
        try {
            val arr = load(key)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(Entry().apply {
                    title = o.optString("title")
                    caption = o.optString("caption")
                    tags = o.optString("tags")
                    videoName = o.optString("videoName")
                    uri = o.optString("uri")
                    time = o.optLong("time")
                    views = o.optInt("views")
                })
            }
        } catch (e: Exception) {
        }
        return out
    }

    private fun load(key: String): JSONArray = try {
        JSONArray(prefs.getString(key, "[]"))
    } catch (e: Exception) {
        JSONArray()
    }
}
