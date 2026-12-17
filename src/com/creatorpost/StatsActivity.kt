package com.creatorpost

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Looks up a TikTok account through the EulerStream API: profile stats and
 * recent videos. The API key is entered by the user and stored only on this
 * device - it is never part of the app or its source.
 */
class StatsActivity : Activity() {

    companion object {
        private const val BASE = "https://api.eulerstream.com"
        private const val PREFS = "creatorpost"
        private const val KEY_API = "euler_api_key"
        private const val KEY_HANDLE = "last_handle"
    }

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var handleInput: EditText
    private lateinit var status: TextView
    private lateinit var result: TextView
    private lateinit var lookupBtn: Button

    private fun prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_stats)

        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        handleInput = findViewById(R.id.handle_input)
        status = findViewById(R.id.status_text)
        result = findViewById(R.id.result_text)
        lookupBtn = findViewById(R.id.btn_lookup)

        handleInput.setText(prefs().getString(KEY_HANDLE, ""))
        lookupBtn.setOnClickListener { ensureKeyThenLookup() }
    }

    private fun ensureKeyThenLookup() {
        if (prefs().getString(KEY_API, null) == null) askKey() else lookup()
    }

    private fun askKey() {
        val input = EditText(this)
        input.hint = "euler_…"
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad / 2, pad, 0)

        AlertDialog.Builder(this)
            .setTitle(R.string.api_key_title)
            .setMessage(R.string.api_key_note)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val k = input.text.toString().trim()
                if (k.isNotEmpty()) {
                    prefs().edit().putString(KEY_API, k).apply()
                    lookup()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun lookup() {
        val handle = handleInput.text.toString().trim().trimStart('@')
        if (handle.isEmpty()) {
            Toast.makeText(this, R.string.username_needed, Toast.LENGTH_SHORT).show()
            return
        }
        prefs().edit().putString(KEY_HANDLE, handle).apply()
        status.setText(R.string.looking_up)
        result.text = ""
        lookupBtn.isEnabled = false

        Thread {
            val text = try {
                fetch(handle)
            } catch (e: Exception) {
                getString(R.string.lookup_failed) + "\n" + (e.message ?: "")
            }
            ui.post {
                status.text = ""
                result.text = text
                lookupBtn.isEnabled = true
            }
        }.start()
    }

    private fun fetch(handle: String): String {
        val sb = StringBuilder()

        var profile = getJson("$BASE/tiktok/users/$handle/profile")
        var basic = false
        if (profile.optInt("code") != 200) {
            profile = getJson("$BASE/tiktok/users/$handle/profile/basic")
            basic = true
        }
        if (profile.optInt("code") != 200) {
            return statusMessage(profile.optInt("code"), profile.optString("message"))
        }

        val user = profile.optJSONObject("user")
        if (user != null) {
            sb.append(user.optString("nickname"))
                .append("   @").append(user.optString("unique_id", handle)).append('\n')
            if (!basic) {
                val stats = user.optJSONObject("stats")
                if (stats != null) {
                    sb.append(String.format(
                        Locale.US, "\uD83D\uDC65 %,d followers   \u2764 %,d likes\n",
                        stats.optLong("follower_count"), stats.optLong("like_count")
                    ))
                    sb.append(String.format(
                        Locale.US, "\uD83C\uDFAC %,d videos   \u2194 %,d following\n",
                        stats.optLong("video_count"), stats.optLong("following_count")
                    ))
                    saveSnapshot(
                        handle,
                        stats.optLong("follower_count"),
                        stats.optLong("like_count"),
                        stats.optLong("video_count")
                    )?.let { sb.append(it).append('\n') }
                }
                val bio = user.optString("bio")
                if (bio.isNotEmpty()) sb.append('\n').append(bio).append('\n')
            } else {
                val extra = user.optJSONObject("extra_info")
                if (extra != null && extra.has("follower_count")) {
                    sb.append(String.format(
                        Locale.US, "\uD83D\uDC65 %,d followers (catalog)\n",
                        extra.optLong("follower_count")
                    ))
                }
            }
        }

        sb.append('\n')
        val vids = getJson("$BASE/tiktok/users/$handle/videos")
        if (vids.optInt("code") == 200) {
            val arr = vids.optJSONArray("videos")
            if (arr != null && arr.length() > 0) {
                sb.append(getString(R.string.recent_videos)).append('\n')
                for (i in 0 until minOf(arr.length(), 10)) {
                    val v = arr.getJSONObject(i)
                    val st = v.optJSONObject("stats")
                    val desc = v.optString("description").replace('\n', ' ').take(42)
                    sb.append(
                        String.format(
                            Locale.US, "\u25B6 %s   \u2764 %s   \uD83D\uDCAC %s\n   %s\n",
                            compact(st?.optLong("play_count") ?: 0),
                            compact(st?.optLong("like_count") ?: 0),
                            compact(st?.optLong("comment_count") ?: 0),
                            if (desc.isEmpty()) getString(R.string.no_caption) else desc
                        )
                    )
                }
            } else {
                sb.append(getString(R.string.no_videos_api))
            }
        } else {
            sb.append(getString(R.string.videos_unavailable))
        }
        return sb.toString()
    }

    private fun saveSnapshot(handle: String, followers: Long, likes: Long, vidCount: Long): String? {
        val key = "snap_" + handle.lowercase()
        val p = prefs()
        val old = p.getString(key, null)
        p.edit().putString(
            key,
            JSONObject().put("f", followers).put("l", likes).put("v", vidCount)
                .put("t", System.currentTimeMillis()).toString()
        ).apply()
        if (old == null) return null
        val o = JSONObject(old)
        val whenStr = java.text.DateFormat.getDateInstance().format(java.util.Date(o.optLong("t")))
        return getString(
            R.string.since_last, whenStr,
            signed(followers - o.optLong("f")),
            signed(likes - o.optLong("l")),
            signed(vidCount - o.optLong("v"))
        )
    }

    private fun signed(n: Long) = if (n >= 0) "+$n" else n.toString()

    private fun statusMessage(code: Int, message: String): String = when (code) {        401, 403 -> getString(R.string.stats_key_invalid)
        429 -> getString(R.string.stats_rate_limited)
        else -> getString(R.string.stats_error, code, message)
    }

    private fun compact(n: Long): String = when {
        n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
        n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0)
        else -> n.toString()
    }

    private fun getJson(url: String): JSONObject {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("x-api-key", prefs().getString(KEY_API, ""))
            setRequestProperty("User-Agent", "CreatorPost")
        }
        try {
            val body = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            return try {
                JSONObject(body)
            } catch (e: Exception) {
                JSONObject().put("code", c.responseCode)
            }
        } catch (e: Exception) {
            val err = c.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return try {
                JSONObject(err)
            } catch (ex: Exception) {
                JSONObject().put("code", c.responseCode).put("message", e.message ?: "")
            }
        } finally {
            c.disconnect()
        }
    }
}
