package com.creatorpost

import android.Manifest
import android.app.Activity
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
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        private const val REQ_PERM = 10
    }

    private val videos = mutableListOf<VideoItem>()
    private lateinit var adapter: ArrayAdapter<VideoItem>
    private lateinit var emptyView: TextView

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (hasPermission()) loadVideos()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val list = findViewById<ListView>(R.id.video_list)
        emptyView = findViewById(R.id.empty_view)

        adapter = object : ArrayAdapter<VideoItem>(this, 0, videos) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = convertView
                    ?: LayoutInflater.from(this@MainActivity)
                        .inflate(R.layout.item_video, parent, false)
                val v = getItem(position)
                row.findViewById<TextView>(R.id.video_name).text = v?.name
                val meta = if (v != null) {
                    v.durationLabel() +
                        (if (v.sizeLabel().isNotEmpty()) "  \u00b7  " + v.sizeLabel() else "")
                } else ""
                row.findViewById<TextView>(R.id.video_meta).text = meta
                if (v != null) ThumbLoader.load(this@MainActivity, v.uri, row.findViewById(R.id.thumb))
                return row
            }
        }
        list.adapter = adapter
        list.setOnItemClickListener { _, _, position, _ -> openComposer(videos[position]) }

        findViewById<View>(R.id.btn_stats).setOnClickListener {
            startActivity(Intent(this, StatsActivity::class.java))
        }

        if (hasPermission()) loadVideos() else requestPermission()

        Updater.check(this)
    }

    override fun onResume() {
        super.onResume()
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
            emptyView.setText(R.string.permission_needed)
            emptyView.visibility = View.VISIBLE
        }
    }

    private fun loadVideos() {
        videos.clear()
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
                        videos.add(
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
        videos.sortByDescending { it.dateModified }
        adapter.notifyDataSetChanged()
        emptyView.visibility = if (videos.isEmpty()) View.VISIBLE else View.GONE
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
}
