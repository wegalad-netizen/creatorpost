package com.creatorpost

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridView
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class MainActivity : Activity() {

    companion object {
        private const val REQ_PERM = 10
    }

    private sealed class Row {
        data class Header(val name: String, val count: Int) : Row()
        data class Video(val item: VideoItem) : Row()
    }

    private val CATEGORIES = linkedMapOf(
        "Dance" to listOf("dance", "choreo", "move"),
        "Food" to listOf("food", "cook", "recipe", "eat", "meal", "coffee", "pizza"),
        "Travel" to listOf("travel", "trip", "beach", "city", "sunset", "sea", "sky", "road", "sun"),
        "Music" to listOf("music", "song", "beat", "sing", "audio"),
        "Pets" to listOf("cat", "dog", "pet", "puppy", "kitten"),
        "Fitness" to listOf("gym", "workout", "fit", "run", "sport"),
        "Comedy" to listOf("funny", "comedy", "joke", "meme", "lol"),
        "Art" to listOf("art", "draw", "paint", "edit"),
        "Vlog" to listOf("vlog", "day", "life", "story", "clip")
    )

    private val videos = mutableListOf<VideoItem>()
    private val all = mutableListOf<VideoItem>()
    private val rows = mutableListOf<Row>()
    private var titles = org.json.JSONObject()
    private var starred = org.json.JSONObject()
    private var query = ""
    private var sortMode = 0
    private var starredOnly = false
    private var gridMode = false

    private lateinit var adapter: ArrayAdapter<Row>
    private lateinit var gridAdapter: ArrayAdapter<VideoItem>
    private lateinit var listView: ListView
    private lateinit var gridView: GridView
    private lateinit var emptyView: View
    private lateinit var emptyText: TextView
    private lateinit var summary: TextView
    private lateinit var starBtn: Button
    private lateinit var matchBtn: Button
    private lateinit var viewBtn: Button
    private var matchOnly = false
    private var accountHaystack = ""

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (hasPermission()) loadVideos()
        }
    }

    private fun prefs() = getSharedPreferences("creatorpost", MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        listView = findViewById(R.id.video_list)
        gridView = findViewById(R.id.video_grid)
        emptyView = findViewById(R.id.empty_view)
        emptyText = findViewById(R.id.empty_text)
        summary = findViewById(R.id.summary_text)
        starBtn = findViewById(R.id.btn_star)
        matchBtn = findViewById(R.id.btn_match)
        viewBtn = findViewById(R.id.btn_view)

        adapter = object : ArrayAdapter<Row>(this, 0, rows) {
            override fun getViewTypeCount() = 2

            override fun getItemViewType(position: Int) =
                if (rows[position] is Row.Header) 0 else 1

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                when (val r = rows[position]) {
                    is Row.Header -> {
                        val v = convertView ?: LayoutInflater.from(this@MainActivity)
                            .inflate(R.layout.item_header, parent, false)
                        v.findViewById<TextView>(R.id.header_text).text =
                            "${r.name}  \u00b7  ${r.count}"
                        v
                    }
                    is Row.Video -> {
                        val row = convertView ?: LayoutInflater.from(this@MainActivity)
                            .inflate(R.layout.item_video, parent, false)
                        val v = r.item
                        val gen = titles.optString(v.uri.toString(), "")
                        val star = if (starred.has(v.uri.toString())) "★  " else ""
                        row.findViewById<TextView>(R.id.video_name).text =
                            star + if (gen.isNotEmpty()) gen else v.name
                        val base = v.durationLabel() +
                            (if (v.sizeLabel().isNotEmpty()) "  \u00b7  " + v.sizeLabel() else "")
                        row.findViewById<TextView>(R.id.video_meta).text =
                            if (gen.isNotEmpty()) v.name + "  \u00b7  " + base else base
                        ThumbLoader.load(this@MainActivity, v.uri, row.findViewById(R.id.thumb))
                        row
                    }
                }
        }
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val r = rows[position]
            if (r is Row.Video) openComposer(r.item)
        }
        listView.setOnItemLongClickListener { _, _, position, _ ->
            val r = rows[position]
            if (r is Row.Video) showVideoActions(r.item)
            true
        }

        gridAdapter = object : ArrayAdapter<VideoItem>(this, 0, videos) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = convertView ?: LayoutInflater.from(this@MainActivity)
                    .inflate(R.layout.item_grid, parent, false)
                val v = getItem(position) ?: return row
                row.findViewById<TextView>(R.id.grid_title).text =
                    titles.optString(v.uri.toString(), "").ifEmpty { v.name }
                row.findViewById<TextView>(R.id.grid_duration).text = v.durationLabel()
                ThumbLoader.load(this@MainActivity, v.uri, row.findViewById(R.id.grid_thumb))
                return row
            }
        }
        gridView.adapter = gridAdapter
        gridView.setOnItemClickListener { _, _, position, _ -> openComposer(videos[position]) }
        gridView.setOnItemLongClickListener { _, _, position, _ ->
            showVideoActions(videos[position])
            true
        }

        findViewById<View>(R.id.btn_settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        findViewById<View>(R.id.btn_more).setOnClickListener {
            AlertDialog.Builder(this)
                .setItems(
                    arrayOf(
                        getString(R.string.ideas),
                        getString(R.string.best_time),
                        getString(R.string.import_menu),
                        getString(R.string.title_all),
                        getString(R.string.clear_titles)
                    )
                ) { _, which ->
                    when (which) {
                        0 -> startActivity(Intent(this, IdeasActivity::class.java))
                        1 -> startActivity(Intent(this, TimingActivity::class.java))
                        2 -> importFromUrl()
                        3 -> titleAllVideos()
                        4 -> clearAllTitles()
                    }
                }
                .show()
        }

        findViewById<View>(R.id.btn_stats).setOnClickListener {
            startActivity(Intent(this, StatsActivity::class.java))
        }

        findViewById<EditText>(R.id.search_input)
            .addTextChangedListener(object : android.text.TextWatcher {
                override fun afterTextChanged(s: android.text.Editable) {
                    query = s.toString()
                    applyFilter()
                }

                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })

        val sortBtn = findViewById<Button>(R.id.btn_sort)
        sortBtn.setOnClickListener {
            sortMode = (sortMode + 1) % 3
            sortBtn.setText(
                when (sortMode) {
                    1 -> R.string.sort_oldest
                    2 -> R.string.sort_largest
                    else -> R.string.sort_newest
                }
            )
            applyFilter()
        }

        starBtn.setOnClickListener {
            starredOnly = !starredOnly
            starBtn.setTextColor(getColor(if (starredOnly) R.color.pink else R.color.text_dim))
            applyFilter()
        }

        matchBtn.setOnClickListener {
            if (accountHaystack.isBlank()) {
                Toast.makeText(this, R.string.match_needs_account, Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            matchOnly = !matchOnly
            matchBtn.setTextColor(getColor(if (matchOnly) R.color.pink else R.color.text_dim))
            prefs().edit().putBoolean("match_filter", matchOnly).apply()
            applyFilter()
        }

        viewBtn.setOnClickListener {
            gridMode = !gridMode
            viewBtn.text = if (gridMode) "☰" else "▦"
            applyFilter()
        }

        if (hasPermission()) loadVideos() else requestPermission()

        Updater.check(this)
    }

    override fun onResume() {
        super.onResume()
        titles = try {
            org.json.JSONObject(prefs().getString("video_titles", "{}"))
        } catch (e: Exception) {
            org.json.JSONObject()
        }
        starred = try {
            org.json.JSONObject(prefs().getString("starred_videos", "{}"))
        } catch (e: Exception) {
            org.json.JSONObject()
        }
        val myHandle = prefs().getString("my_tiktok_handle", "") ?: ""
        accountHaystack = try {
            val ctx = org.json.JSONObject(
                prefs().getString("profile_ctx_" + myHandle.lowercase(), "{}")
            )
            val sb = StringBuilder(ctx.optString("bio")).append(' ')
            val topics = ctx.optJSONArray("topics")
            if (topics != null) {
                for (i in 0 until topics.length()) sb.append(topics.optString(i)).append(' ')
            }
            sb.toString().lowercase()
        } catch (e: Exception) {
            ""
        }
        matchOnly = prefs().getBoolean("match_filter", true) && accountHaystack.isNotBlank()
        matchBtn.setTextColor(getColor(if (matchOnly) R.color.pink else R.color.text_dim))
        if (hasPermission()) {
            loadVideos()
            registerObserver()
        }
    }

    override fun onPause() {
        contentResolver.unregisterContentObserver(observer)
        super.onPause()
    }

    private fun registerObserver() {
        contentResolver.unregisterContentObserver(observer)
        contentResolver.registerContentObserver(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer
        )
    }

    // ---------- video list ----------

    private fun permission() = if (Build.VERSION.SDK_INT >= 33)
        Manifest.permission.READ_MEDIA_VIDEO
    else
        Manifest.permission.READ_EXTERNAL_STORAGE

    private fun hasPermission() =
        checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED

    private fun requestPermission() = requestPermissions(arrayOf(permission()), REQ_PERM)

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_PERM) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadVideos()
            registerObserver()
        } else {
            Toast.makeText(this, R.string.permission_needed, Toast.LENGTH_LONG).show()
            emptyText.setText(R.string.permission_needed)
            emptyView.visibility = View.VISIBLE
        }
    }

    private fun loadVideos() {
        all.clear()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED
        )
        val collections: List<Uri> = if (Build.VERSION.SDK_INT >= 29) {
            MediaStore.getExternalVolumeNames(this).map { MediaStore.Video.Media.getContentUri(it) }
        } else {
            listOf(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        }
        for (collection in collections) {
            try {
                contentResolver.query(
                    collection, projection, null, null,
                    MediaStore.Video.Media.DATE_MODIFIED + " DESC"
                )?.use { c ->
                    val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                    while (c.moveToNext()) {
                        all.add(
                            VideoItem(
                                ContentUris.withAppendedId(collection, c.getLong(idCol)),
                                c.getString(nameCol) ?: "video",
                                c.getLong(durCol),
                                c.getLong(sizeCol),
                                c.getLong(dateCol)
                            )
                        )
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(this, e.message ?: "", Toast.LENGTH_LONG).show()
            }
        }
        val totalBytes = all.sumOf { it.sizeBytes }
        summary.text = getString(
            R.string.video_summary, all.size,
            String.format(Locale.US, "%.1f GB", totalBytes / (1024.0 * 1024.0 * 1024.0))
        )
        applyFilter()
    }

    private fun applyFilter() {
        videos.clear()
        val q = query.trim().lowercase()
        var filtered = all.filter { q.isEmpty() || it.name.lowercase().contains(q) }
        if (starredOnly) filtered = filtered.filter { starred.has(it.uri.toString()) }
        if (matchOnly) filtered = filtered.filter { matchesAccount(it) }
        videos.addAll(
            when (sortMode) {
                1 -> filtered.sortedBy { it.dateModified }
                2 -> filtered.sortedByDescending { it.sizeBytes }
                else -> filtered.sortedByDescending { it.dateModified }
            }
        )

        rows.clear()
        if (!gridMode) {
            val grouped = videos.groupBy { categoryOf(it) }
            for (cat in CATEGORIES.keys + "Other") {
                val vs = grouped[cat] ?: continue
                rows.add(Row.Header(cat, vs.size))
                vs.forEach { rows.add(Row.Video(it)) }
            }
        }
        adapter.notifyDataSetChanged()
        gridAdapter.notifyDataSetChanged()

        listView.visibility = if (gridMode) View.GONE else View.VISIBLE
        gridView.visibility = if (gridMode) View.VISIBLE else View.GONE
        emptyView.visibility = if (videos.isEmpty()) View.VISIBLE else View.GONE
        emptyText.setText(
            when {
                matchOnly -> R.string.no_matching
                starredOnly -> R.string.no_starred
                else -> R.string.no_videos
            }
        )
    }

    private fun matchesAccount(v: VideoItem): Boolean {
        val hay = (titles.optString(v.uri.toString(), "") + " " + v.name).lowercase()
        val words = hay.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 }
        if (words.any { accountHaystack.contains(it) }) return true
        return accountHaystack.contains(categoryOf(v).lowercase())
    }

    private fun categoryOf(v: VideoItem): String {
        val hay = (titles.optString(v.uri.toString(), "") + " " + v.name).lowercase()
        for ((cat, keys) in CATEGORIES) {
            if (keys.any { hay.contains(it) }) return cat
        }
        return "Other"
    }

    private fun openComposer(v: VideoItem) {
        startActivity(
            Intent(this, ComposerActivity::class.java).apply {
                putExtra("uri", v.uri.toString())
                putExtra("name", v.name)
                putExtra("duration", v.durationMs)
            }
        )
    }

    private fun showVideoActions(v: VideoItem) {
        val isStar = starred.has(v.uri.toString())
        val actions = arrayOf(
            getString(if (isStar) R.string.unstar else R.string.star),
            getString(R.string.set_title),
            getString(R.string.copy_filename),
            getString(R.string.share_video)
        )
        AlertDialog.Builder(this)
            .setTitle(v.name)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> toggleStar(v)
                    1 -> setTitleDialog(v)
                    2 -> {
                        val cm = getSystemService(android.content.ClipboardManager::class.java)
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("file", v.name))
                        Toast.makeText(this, R.string.copied_generic, Toast.LENGTH_SHORT).show()
                    }
                    else -> shareVideo(v)
                }
            }
            .show()
    }

    private fun toggleStar(v: VideoItem) {
        try {
            val key = v.uri.toString()
            if (starred.has(key)) starred.remove(key) else starred.put(key, true)
            prefs().edit().putString("starred_videos", starred.toString()).apply()
            applyFilter()
        } catch (e: Exception) {
        }
    }

    private fun shareVideo(v: VideoItem) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, v.uri)
            clipData = android.content.ClipData.newRawUri(null, v.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, getString(R.string.share_video)))
    }

    private fun titleAllVideos() {
        Thread {
            val snapshot = all.toList()
            val map = org.json.JSONObject()
            val keys = titles.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map.put(k, titles.optString(k))
            }
            for (v in snapshot) {
                try {
                    map.put(v.uri.toString(), CaptionGenerator.title(v.name))
                } catch (e: Exception) {
                }
            }
            prefs().edit().putString("video_titles", map.toString()).apply()
            runOnUiThread {
                titles = map
                applyFilter()
                Toast.makeText(
                    this, getString(R.string.titles_done, snapshot.size), Toast.LENGTH_SHORT
                ).show()
            }
        }.start()
    }

    private fun clearAllTitles() {
        titles = org.json.JSONObject()
        prefs().edit().putString("video_titles", titles.toString()).apply()
        applyFilter()
    }

    private fun importFromUrl() {
        val input = EditText(this)
        input.setHint(R.string.url_hint)
        input.inputType = android.text.InputType.TYPE_TEXT_VARIATION_URI
        val note = TextView(this)
        note.setText(R.string.import_note)
        note.textSize = 12f
        note.setTextColor(getColor(R.color.text_dim))
        val box = android.widget.LinearLayout(this)
        box.orientation = android.widget.LinearLayout.VERTICAL
        val pad = (16 * resources.displayMetrics.density).toInt()
        box.setPadding(pad, pad / 2, pad, 0)
        box.addView(input)
        box.addView(note)

        AlertDialog.Builder(this)
            .setTitle(R.string.import_url)
            .setView(box)
            .setPositiveButton(R.string.open_snapvault) { _, _ ->
                sendToSnapVault(input.text.toString().trim())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun sendToSnapVault(url: String) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, R.string.url_invalid, Toast.LENGTH_SHORT).show()
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            setPackage("com.vidgrab.app")
        }
        if (send.resolveActivity(packageManager) == null) {
            Toast.makeText(this, R.string.snapvault_missing, Toast.LENGTH_LONG).show()
            return
        }
        startActivity(send)
        Toast.makeText(this, R.string.downloading_started, Toast.LENGTH_SHORT).show()
    }

    private fun setTitleDialog(v: VideoItem) {
        val input = EditText(this)
        input.setHint(R.string.title_hint)
        input.setText(titles.optString(v.uri.toString(), ""))
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad / 2, pad, 0)

        AlertDialog.Builder(this)
            .setTitle(R.string.set_title)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val t = input.text.toString().trim()
                try {
                    titles.put(v.uri.toString(), t)
                } catch (e: Exception) {
                }
                prefs().edit().putString("video_titles", titles.toString()).apply()
                applyFilter()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
