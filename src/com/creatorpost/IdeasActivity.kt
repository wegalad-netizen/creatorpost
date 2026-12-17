package com.creatorpost

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray

/** A simple backlog of video ideas. Tap an idea to copy it, long-press to delete. */
class IdeasActivity : Activity() {

    private val ideas = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>
    private lateinit var empty: TextView

    private fun prefs() = getSharedPreferences("creatorpost", MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ideas)

        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_add).setOnClickListener { addIdea() }
        findViewById<View>(R.id.btn_suggest).setOnClickListener { suggest() }
        empty = findViewById(R.id.empty_view)

        val list = findViewById<ListView>(R.id.idea_list)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, ideas)
        list.adapter = adapter

        list.setOnItemClickListener { _, _, position, _ ->
            val cm = getSystemService(android.content.ClipboardManager::class.java)
            cm.setPrimaryClip(android.content.ClipData.newPlainText("idea", ideas[position]))
            Toast.makeText(this, R.string.copied_generic, Toast.LENGTH_SHORT).show()
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            AlertDialog.Builder(this)
                .setMessage(R.string.delete_confirm)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    ideas.removeAt(position)
                    save()
                    refresh()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            true
        }

        load()
    }

    private fun suggest() {
        val key = prefs().getString(GeminiCaptions.KEY_GEMINI, null)
        if (key == null) {
            Toast.makeText(this, R.string.ai_key_needed, Toast.LENGTH_LONG).show()
            return
        }
        val handle = prefs().getString("my_tiktok_handle", "") ?: ""
        val prompt = buildString {
            append("You are a TikTok growth strategist. ")
            if (handle.isNotEmpty()) append("The creator's account is @$handle. ")
            try {
                val ctx = org.json.JSONObject(
                    prefs().getString("profile_ctx_" + handle.lowercase(), "{}")
                )
                if (ctx.optLong("followers") > 0) {
                    append("They have ${ctx.optLong("followers")} followers. ")
                }
                val bio = ctx.optString("bio")
                if (bio.isNotEmpty()) append("Their bio says: \"$bio\". ")
                val topics = ctx.optJSONArray("topics")
                if (topics != null && topics.length() > 0) {
                    val t = (0 until minOf(topics.length(), 5))
                        .map { topics.optString(it) }
                        .filter { it.isNotEmpty() }
                    if (t.isNotEmpty()) {
                        append("Their recent videos are about: ${t.joinToString("; ")}. ")
                    }
                }
            } catch (e: Exception) {
            }
            append("Suggest 6 specific video ideas that fit THIS account's niche and ")
            append("could go viral, each on one line, max 12 words, no numbering, ")
            append("no explanations.")
            if (ideas.isNotEmpty()) {
                append(" Avoid repeating these existing ideas: ")
                append(ideas.take(5).joinToString("; "))
            }
        }

        val btn = findViewById<View>(R.id.btn_suggest)
        btn.isEnabled = false
        GeminiText.generate(key, prompt) { text, error ->
            btn.isEnabled = true
            if (text == null) {
                Toast.makeText(this, getString(R.string.ai_failed, error ?: ""), Toast.LENGTH_LONG)
                    .show()
                return@generate
            }
            val fresh = text.lines()
                .map { it.trim().trimStart('-', '*', ' ').replace(Regex("^\\d+[.)]\\s*"), "") }
                .filter { it.length > 3 }
                .take(6)
            for (idea in fresh.asReversed()) ideas.add(0, idea)
            save()
            refresh()
        }
    }

    private fun load() {
        ideas.clear()
        try {
            val arr = JSONArray(prefs().getString("ideas", "[]"))
            for (i in 0 until arr.length()) ideas.add(arr.optString(i))
        } catch (e: Exception) {
        }
        refresh()
    }

    private fun save() {
        val arr = JSONArray()
        ideas.forEach { arr.put(it) }
        prefs().edit().putString("ideas", arr.toString()).apply()
    }

    private fun refresh() {
        adapter.notifyDataSetChanged()
        empty.visibility = if (ideas.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun addIdea() {        val input = EditText(this)
        input.hint = getString(R.string.idea_hint)
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad / 2, pad, 0)
        AlertDialog.Builder(this)
            .setTitle(R.string.new_idea)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val t = input.text.toString().trim()
                if (t.isNotEmpty()) {
                    ideas.add(0, t)
                    save()
                    refresh()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
