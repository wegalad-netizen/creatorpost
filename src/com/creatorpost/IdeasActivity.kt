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

    private fun addIdea() {
        val input = EditText(this)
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
