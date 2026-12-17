package com.creatorpost

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView

class ComposerActivity : Activity() {

    companion object {
        private val QUICK_TAGS = arrayOf("#fyp", "#foryou", "#viral", "#trending", "#tiktok")
    }

    private lateinit var caption: EditText
    private lateinit var tags: EditText
    private var videoUri: String? = null
    private var videoName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_composer)

        videoUri = intent.getStringExtra("uri")
        videoName = intent.getStringExtra("name")
        caption = findViewById(R.id.caption_input)
        tags = findViewById(R.id.tags_input)

        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }

        val preview = findViewById<VideoView>(R.id.video_preview)
        videoUri?.let {
            preview.setVideoURI(Uri.parse(it))
            val mc = MediaController(this)
            preview.setMediaController(mc)
            mc.setAnchorView(preview)
        }

        val chips = findViewById<LinearLayout>(R.id.tag_chips)
        val pad = (12 * resources.displayMetrics.density).toInt()
        for (tag in QUICK_TAGS) {
            val b = Button(this)
            b.text = tag
            b.setTextColor(getColor(R.color.cyan))
            b.background = getDrawable(R.drawable.bg_pill)
            b.textSize = 13f
            b.setAllCaps(false)
            b.minWidth = 0
            b.minHeight = 0
            b.setPadding(pad, pad / 2, pad, pad / 2)
            b.setOnClickListener { appendTag(tag) }
            chips.addView(b)
        }

        findViewById<View>(R.id.btn_auto).setOnClickListener { autoFill() }
        findViewById<View>(R.id.btn_send).setOnClickListener { sendToTikTok() }
    }

    private fun autoFill() {
        val name = videoName ?: ""
        caption.setText(CaptionGenerator.caption(name))
        tags.setText(CaptionGenerator.hashtags(name))
    }

    private fun appendTag(tag: String) {
        val cur = tags.text.toString()
        if (cur.contains(tag)) return
        tags.setText(if (cur.isEmpty()) tag else "$cur $tag")
    }

    private fun fullText(): String {
        val c = caption.text.toString().trim()
        val t = tags.text.toString().trim()
        return when {
            c.isEmpty() -> t
            t.isEmpty() -> c
            else -> "$c\n$t"
        }
    }

    private fun sendToTikTok() {
        val uriStr = videoUri ?: return
        val uri = Uri.parse(uriStr)

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, fullText())
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        var target = Intent(send).apply { setPackage("com.zhiliaoapp.musically") }
        if (target.resolveActivity(packageManager) == null) {
            target = Intent(send).apply { setPackage("com.ss.android.ugc.trill") }
        }
        if (target.resolveActivity(packageManager) == null) target = send

        try {
            startActivity(Intent.createChooser(target, getString(R.string.send_title)))
        } catch (ex: Exception) {
            Toast.makeText(this, R.string.no_tiktok, Toast.LENGTH_LONG).show()
        }
    }
}
