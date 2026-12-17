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

    private lateinit var titleInput: EditText
    private lateinit var caption: EditText
    private lateinit var tags: EditText
    private lateinit var btnAuto: Button
    private var videoUri: String? = null
    private var videoName: String? = null
    private var videoDuration: Long = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_composer)

        videoUri = intent.getStringExtra("uri")
        videoName = intent.getStringExtra("name")
        videoDuration = intent.getLongExtra("duration", 0)
        titleInput = findViewById(R.id.title_input)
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
        btnAuto = findViewById(R.id.btn_auto)
        findViewById<View>(R.id.btn_ai_key).setOnClickListener { askGeminiKey { runAi(it) } }
        findViewById<View>(R.id.btn_save_draft).setOnClickListener { saveDraft() }
        findViewById<View>(R.id.btn_send).setOnClickListener { sendToTikTok() }
        findViewById<View>(R.id.btn_copy).setOnClickListener {
            val cm = getSystemService(android.content.ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("caption", fullText()))
            Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
        }

        val counter = findViewById<android.widget.TextView>(R.id.caption_counter)
        fun updateCounter() {
            counter.text = getString(R.string.caption_counter, caption.text.length)
        }
        caption.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) = updateCounter()
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        updateCounter()

        var diceSeed = 0
        findViewById<View>(R.id.btn_dice).setOnClickListener {
            diceSeed++
            offlineFill(diceSeed)
        }

        // remember the last title/caption so the next upload starts where you left off
        prefs().getString("last_title", null)?.let { titleInput.setText(it) }
        prefs().getString("last_caption", null)?.let { caption.setText(it) }
        prefs().getString("last_tags", null)?.let { tags.setText(it) }
    }

    private fun prefs() = getSharedPreferences(GeminiCaptions.PREFS, MODE_PRIVATE)

    private fun currentEntry(): Store.Entry {
        val e = Store.Entry()
        e.title = titleInput.text.toString().trim()
        e.caption = caption.text.toString().trim()
        e.tags = tags.text.toString().trim()
        e.videoName = videoName ?: ""
        e.uri = videoUri ?: ""
        e.time = System.currentTimeMillis()
        return e
    }

    private fun saveDraft() {
        Store(this).addDraft(currentEntry())
        Toast.makeText(this, R.string.draft_saved, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun autoFill() {
        val key = prefs().getString(GeminiCaptions.KEY_GEMINI, null)
        if (key == null) {
            askGeminiKey { runAi(it) }
        } else {
            runAi(key)
        }
    }

    private fun runAi(key: String) {
        val uriStr = videoUri ?: return
        btnAuto.isEnabled = false
        val old = btnAuto.text
        btnAuto.setText(R.string.generating)
        GeminiCaptions.generate(this, Uri.parse(uriStr), key) { result, error ->
            btnAuto.isEnabled = true
            btnAuto.text = old
            if (result != null) {
                titleInput.setText(
                    result.title.ifEmpty { CaptionGenerator.title(videoName ?: "") }
                )
                caption.setText(result.caption)
                tags.setText(result.tags)
                saveCurrentTitle()
            } else {
                Toast.makeText(this, getString(R.string.ai_failed, error ?: ""), Toast.LENGTH_LONG).show()
                offlineFill()
            }
        }
    }

    private fun offlineFill(seed: Int = 0) {
        val name = videoName ?: ""
        val embedded = readMetadata()
        titleInput.setText(CaptionGenerator.title(name, embedded))
        caption.setText(CaptionGenerator.caption(name, embedded, videoDuration, seed))
        tags.setText(CaptionGenerator.hashtags(name, embedded))
        saveCurrentTitle()
    }

    /** Remembers the title for this video so the list can show it later. */
    private fun saveCurrentTitle() {        val uriStr = videoUri ?: return
        val t = titleInput.text.toString().trim()
        if (t.isEmpty()) return
        val p = prefs()
        val map = try {
            org.json.JSONObject(p.getString("video_titles", "{}"))
        } catch (e: Exception) {
            org.json.JSONObject()
        }
        map.put(uriStr, t)
        p.edit().putString("video_titles", map.toString()).apply()
    }

    private fun askGeminiKey(after: (String) -> Unit) {
        val input = EditText(this)
        input.hint = "AIza…"
        input.inputType = android.text.InputType.TYPE_CLASS_TEXT or
            android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad / 2, pad, 0)

        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.gemini_key_title)
            .setMessage(R.string.gemini_key_note)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val k = input.text.toString().trim()
                if (k.isNotEmpty()) {
                    prefs().edit().putString(GeminiCaptions.KEY_GEMINI, k).apply()
                    after(k)
                }
            }
            .setNeutralButton(R.string.offline_caption) { _, _ -> offlineFill() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Reads the video's own metadata (title/artist tags) if it has any. */
    private fun readMetadata(): String? {
        val uriStr = videoUri ?: return null
        return try {
            val mmr = android.media.MediaMetadataRetriever()
            mmr.setDataSource(this, Uri.parse(uriStr))
            val parts = listOfNotNull(
                mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE),
                mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
            )
            mmr.release()
            parts.joinToString(" ").ifEmpty { null }
        } catch (e: Exception) {
            null
        }
    }

    private fun appendTag(tag: String) {
        val cur = tags.text.toString()
        if (cur.contains(tag)) return
        tags.setText(if (cur.isEmpty()) tag else "$cur $tag")
    }

    private fun fullText(): String {
        val ti = titleInput.text.toString().trim()
        val c = caption.text.toString().trim()
        val t = tags.text.toString().trim()
        return listOf(ti, c, t).filter { it.isNotEmpty() }.joinToString("\n")
    }

    private fun sendToTikTok() {
        val uriStr = videoUri ?: return
        val uri = Uri.parse(uriStr)
        val text = fullText()

        prefs().edit()
            .putString("last_title", titleInput.text.toString().trim())
            .putString("last_caption", caption.text.toString().trim())
            .putString("last_tags", tags.text.toString().trim())
            .apply()
        saveCurrentTitle()

        Store(this).addHistory(currentEntry())

        // TikTok's share screen imports the video but ignores captions sent by
        // other apps, so put the caption on the clipboard ready to paste.
        if (text.isNotEmpty()) {
            val cm = getSystemService(android.content.ClipboardManager::class.java)
            cm.setPrimaryClip(ClipData.newPlainText("caption", text))
        }

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            if (text.isNotEmpty()) putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newUri(contentResolver, "video", uri).apply {
                if (text.isNotEmpty()) addItem(ClipData.Item(text))
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        var target = Intent(send).apply { setPackage("com.zhiliaoapp.musically") }
        if (target.resolveActivity(packageManager) == null) {
            target = Intent(send).apply { setPackage("com.ss.android.ugc.trill") }
        }
        if (target.resolveActivity(packageManager) == null) target = send

        try {
            startActivity(Intent.createChooser(target, getString(R.string.send_title)))
            if (text.isNotEmpty()) {
                Toast.makeText(this, R.string.caption_copied, Toast.LENGTH_LONG).show()
            }
        } catch (ex: Exception) {
            Toast.makeText(this, R.string.no_tiktok, Toast.LENGTH_LONG).show()
        }
    }
}
