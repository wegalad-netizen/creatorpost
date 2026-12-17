package com.creatorpost

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class LibraryActivity : Activity() {

    private lateinit var store: Store
    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var draftsBtn: Button
    private lateinit var historyBtn: Button
    private var showingDrafts = true

    private val entries = mutableListOf<Store.Entry>()
    private lateinit var adapter: ArrayAdapter<Store.Entry>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_library)

        store = Store(this)
        list = findViewById(R.id.entry_list)
        empty = findViewById(R.id.empty_view)
        draftsBtn = findViewById(R.id.btn_tab_drafts)
        historyBtn = findViewById(R.id.btn_tab_history)
        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        adapter = object : ArrayAdapter<Store.Entry>(
            this, android.R.layout.simple_list_item_2, android.R.id.text1, entries
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent)
                val e = getItem(position) ?: return v
                val t1 = v.findViewById<TextView>(android.R.id.text1)
                val t2 = v.findViewById<TextView>(android.R.id.text2)
                val text = e.fullText()
                t1.text = if (text.isEmpty()) e.videoName else text
                val whenStr = DateFormat.getDateTimeInstance(
                    DateFormat.SHORT, DateFormat.SHORT
                ).format(Date(e.time))
                var sub = e.videoName + "  \u00b7  " + whenStr
                if (e.views > 0) {
                    sub += String.format(Locale.US, "  \u00b7  %,d views", e.views)
                }
                t2.text = sub
                return v
            }
        }
        list.adapter = adapter

        draftsBtn.setOnClickListener {
            showingDrafts = true
            reload()
        }
        historyBtn.setOnClickListener {
            showingDrafts = false
            reload()
        }

        list.setOnItemClickListener { _, _, position, _ -> showActions(position) }
        list.setOnItemLongClickListener { _, _, position, _ ->
            confirmDelete(position)
            true
        }

        reload()
    }

    private fun showActions(position: Int) {
        val e = entries[position]
        val actions = arrayOf(
            getString(R.string.copy_caption),
            getString(R.string.log_views),
            getString(R.string.delete)
        )
        AlertDialog.Builder(this)
            .setTitle(if (e.fullText().isEmpty()) e.videoName else e.fullText())
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        val cm = getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("caption", e.fullText()))
                        Toast.makeText(this, R.string.copied_generic, Toast.LENGTH_SHORT).show()
                    }
                    1 -> logViews(position, e)
                    else -> confirmDelete(position)
                }
            }
            .show()
    }

    private fun logViews(position: Int, e: Store.Entry) {
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_NUMBER
        input.setHint(R.string.views_hint)
        if (e.views > 0) input.setText(e.views.toString())
        val box = LinearLayout(this)
        val pad = (16 * resources.displayMetrics.density).toInt()
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(input)

        AlertDialog.Builder(this)
            .setTitle(R.string.log_views)
            .setView(box)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val views = input.text.toString().trim().toIntOrNull()
                if (views == null) {
                    Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show()
                } else {
                    store.updateViews(
                        if (showingDrafts) Store.KEY_DRAFTS else Store.KEY_HISTORY,
                        position, views
                    )
                    reload()
                    Toast.makeText(this, R.string.views_saved, Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmDelete(position: Int) {
        AlertDialog.Builder(this)
            .setMessage(R.string.delete_confirm)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                store.remove(if (showingDrafts) Store.KEY_DRAFTS else Store.KEY_HISTORY, position)
                reload()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun reload() {
        entries.clear()
        entries.addAll(if (showingDrafts) store.getDrafts() else store.getHistory())
        adapter.notifyDataSetChanged()
        empty.setText(if (showingDrafts) R.string.no_drafts else R.string.no_history)
        empty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        draftsBtn.isEnabled = !showingDrafts
        historyBtn.isEnabled = showingDrafts
    }
}
