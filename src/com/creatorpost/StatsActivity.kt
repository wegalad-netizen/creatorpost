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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * TikTok-style profile page for any account, powered by the EulerStream API.
 * The API key is entered by the user and stored only on this device.
 */
class StatsActivity : Activity() {

    companion object {
        private const val BASE = "https://api.eulerstream.com"
        private const val PREFS = "creatorpost"
        private const val KEY_API = "euler_api_key"
        private const val KEY_HANDLE = "last_handle"
    }

    private data class Lookup(
        val error: String? = null,
        val nickname: String = "",
        val handle: String = "",
        val verified: Boolean = false,
        val live: Boolean = false,
        val followers: Long = 0,
        val following: Long = 0,
        val likes: Long = 0,
        val hasStats: Boolean = false,
        val delta: String = "",
        val bio: String = "",
        val avatar: String? = null,
        val videosText: String = "",
        val audience: String = ""
    )

    private val AUD_BUCKETS = arrayOf(
        "Night (23\u20135)",
        "Morning (6\u201310)",
        "Midday (11\u201314)",
        "Afternoon (15\u201318)",
        "Evening (19\u201322)"
    )

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var handleInput: EditText
    private lateinit var status: TextView
    private lateinit var lookupBtn: Button
    private lateinit var chipsRow: LinearLayout
    private lateinit var avatarView: ImageView
    private lateinit var profileCard: LinearLayout
    private lateinit var nicknameView: TextView
    private lateinit var handleView: TextView
    private lateinit var verifiedView: TextView
    private lateinit var liveView: TextView
    private lateinit var statsRow: LinearLayout
    private lateinit var followingView: TextView
    private lateinit var followersView: TextView
    private lateinit var likesView: TextView
    private lateinit var deltaView: TextView
    private lateinit var bioView: TextView
    private lateinit var videosView: TextView

    private var avatarUrl: String? = null
    private var lastSummary = ""
    private lateinit var chartBox: android.widget.FrameLayout

    private fun prefs() = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_stats)

        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        handleInput = findViewById(R.id.handle_input)
        status = findViewById(R.id.status_text)
        lookupBtn = findViewById(R.id.btn_lookup)
        chipsRow = findViewById(R.id.recent_chips)
        avatarView = findViewById(R.id.avatar)
        profileCard = findViewById(R.id.profile_card)
        nicknameView = findViewById(R.id.nickname)
        handleView = findViewById(R.id.handle)
        verifiedView = findViewById(R.id.verified)
        liveView = findViewById(R.id.live_badge)
        statsRow = findViewById(R.id.stats_row)
        followingView = findViewById(R.id.stat_following)
        followersView = findViewById(R.id.stat_followers)
        likesView = findViewById(R.id.stat_likes)
        deltaView = findViewById(R.id.delta_text)
        bioView = findViewById(R.id.bio_text)
        videosView = findViewById(R.id.videos_text)
        chartBox = findViewById(R.id.chart_box)
        avatarView.clipToOutline = true

        handleInput.setText(
            prefs().getString(KEY_HANDLE, null)
                ?: prefs().getString("my_tiktok_handle", "")
        )
        lookupBtn.setOnClickListener { ensureKeyThenLookup() }

        findViewById<View>(R.id.btn_copy_stats).setOnClickListener {
            if (lastSummary.isNotEmpty()) {
                val cm = getSystemService(android.content.ClipboardManager::class.java)
                cm.setPrimaryClip(android.content.ClipData.newPlainText("stats", lastSummary))
                Toast.makeText(this, R.string.copied_generic, Toast.LENGTH_SHORT).show()
            }
        }
        renderRecent()

        findViewById<View>(R.id.btn_open_tiktok).setOnClickListener {
            val h = handleInput.text.toString().trim().trimStart('@')
            if (h.isNotEmpty()) {
                try {
                    startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://www.tiktok.com/@$h")
                        )
                    )
                } catch (e: Exception) {
                    Toast.makeText(this, R.string.no_tiktok, Toast.LENGTH_SHORT).show()
                }
            }
        }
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
        pushRecent(handle)
        status.setText(R.string.looking_up)
        lookupBtn.isEnabled = false

        Thread {
            val l = try {
                fetch(handle)
            } catch (e: Exception) {
                Lookup(error = getString(R.string.lookup_failed) + "\n" + (e.message ?: ""))
            }
            ui.post {
                status.text = ""
                lookupBtn.isEnabled = true
                render(l)
                renderRecent()
            }
        }.start()
    }

    private fun fetch(handle: String): Lookup {
        var profile = getJson("$BASE/tiktok/users/$handle/profile")
        var basic = false
        if (profile.optInt("code") != 200) {
            profile = getJson("$BASE/tiktok/users/$handle/profile/basic")
            basic = true
        }
        if (profile.optInt("code") != 200) {
            return Lookup(error = statusMessage(profile.optInt("code"), profile.optString("message")))
        }
        val user = profile.optJSONObject("user")
            ?: return Lookup(error = getString(R.string.lookup_failed))

        var followers = 0L
        var following = 0L
        var likes = 0L
        var hasStats = false
        var delta = ""
        if (!basic) {
            val stats = user.optJSONObject("stats")
            if (stats != null) {
                hasStats = true
                followers = stats.optLong("follower_count")
                following = stats.optLong("following_count")
                likes = stats.optLong("like_count")
                delta = saveSnapshot(handle, followers, likes, stats.optLong("video_count")) ?: ""
            }
        } else {
            val extra = user.optJSONObject("extra_info")
            if (extra != null && extra.has("follower_count")) {
                hasStats = true
                followers = extra.optLong("follower_count")
            }
        }

        val sb = StringBuilder()
        val vids = getJson("$BASE/tiktok/users/$handle/videos")
        if (vids.optInt("code") == 200) {
            val arr = vids.optJSONArray("videos")
            if (arr != null && arr.length() > 0) {
                for (i in 0 until minOf(arr.length(), 10)) {
                    val v = arr.getJSONObject(i)
                    val st = v.optJSONObject("stats")
                    val desc = v.optString("description").replace('\n', ' ').take(60)
                    sb.append(
                        String.format(
                            Locale.US, "\u25B6 %s   \u2764 %s   \uD83D\uDCAC %s\n",
                            compact(st?.optLong("play_count") ?: 0),
                            compact(st?.optLong("like_count") ?: 0),
                            compact(st?.optLong("comment_count") ?: 0)
                        )
                    )
                    if (desc.isNotEmpty()) sb.append("   ").append(desc).append('\n')
                }
            } else {
                sb.append(getString(R.string.no_videos_api))
            }
        } else {
            sb.append(getString(R.string.videos_unavailable))
        }

        // remember what this account is about, so ideas and filters can match it
        if (!basic) {
            try {
                val topics = org.json.JSONArray()
                val arr = vids.optJSONArray("videos")
                if (vids.optInt("code") == 200 && arr != null) {
                    for (i in 0 until minOf(arr.length(), 10)) {
                        val d = arr.getJSONObject(i).optString("description")
                        if (d.isNotEmpty()) topics.put(d)
                    }
                }
                prefs().edit().putString(
                    "profile_ctx_" + handle.lowercase(),
                    JSONObject().put("bio", user.optString("bio"))
                        .put("followers", followers)
                        .put("topics", topics).toString()
                ).apply()
            } catch (e: Exception) {
            }
        }

        return Lookup(
            nickname = user.optString("nickname"),
            handle = user.optString("unique_id", handle),
            verified = user.optBoolean("is_verified"),
            live = user.optString("room_id").isNotEmpty(),
            followers = followers,
            following = following,
            likes = likes,
            hasStats = hasStats,
            delta = delta,
            bio = if (basic) "" else user.optString("bio"),
            avatar = extractAvatar(user),
            videosText = sb.toString(),
            audience = if (vids.optInt("code") == 200) {
                audienceSummary(vids.optJSONArray("videos") ?: org.json.JSONArray())
            } else ""
        )
    }

    /** Which posting windows got the most views across this account's videos. */
    private fun audienceSummary(videos: org.json.JSONArray): String {
        val totals = LongArray(5)
        val counts = IntArray(5)
        for (i in 0 until videos.length()) {
            val v = videos.getJSONObject(i)
            val ts = parseDate(v.optString("created_at")) ?: continue
            val views = v.optJSONObject("stats")?.optLong("play_count") ?: 0
            if (views <= 0) continue
            val c = java.util.Calendar.getInstance()
            c.timeInMillis = ts
            val b = when (c.get(java.util.Calendar.HOUR_OF_DAY)) {
                in 0..5 -> 0
                in 6..10 -> 1
                in 11..14 -> 2
                in 15..18 -> 3
                else -> 4
            }
            totals[b] += views
            counts[b]++
        }
        val rows = (0 until 5).filter { counts[it] > 0 }
            .map { Triple(totals[it] / counts[it], it, counts[it]) }
            .sortedByDescending { it.first }
            .take(3)
        if (rows.isEmpty()) return ""
        val sb = StringBuilder(getString(R.string.audience_title)).append('\n')
        for ((avg, b, n) in rows) {
            sb.append(
                String.format(
                    Locale.US, "\u2022 %s: avg %s views (%d videos)\n",
                    AUD_BUCKETS[b], compact(avg), n
                )
            )
        }
        return sb.toString().trim()
    }

    private fun parseDate(s: String): Long? {
        if (s.isEmpty()) return null
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        )
        for (p in patterns) {
            try {
                val f = java.text.SimpleDateFormat(p, Locale.US)
                if (p.endsWith("'Z'")) f.timeZone = java.util.TimeZone.getTimeZone("UTC")
                return f.parse(s)?.time
            } catch (e: Exception) {
            }
        }
        return null
    }

    private fun render(l: Lookup) {
        if (l.error != null) {
            profileCard.visibility = View.GONE
            videosView.text = l.error
            lastSummary = l.error
            return
        }
        profileCard.visibility = View.VISIBLE
        nicknameView.text = l.nickname
        handleView.text = "@" + l.handle
        verifiedView.visibility = if (l.verified) View.VISIBLE else View.GONE
        liveView.visibility = if (l.live) View.VISIBLE else View.GONE
        statsRow.visibility = if (l.hasStats) View.VISIBLE else View.GONE
        followingView.text = compact(l.following)
        followersView.text = compact(l.followers)
        likesView.text = compact(l.likes)
        deltaView.text = l.delta
        deltaView.visibility = if (l.delta.isEmpty()) View.GONE else View.VISIBLE
        bioView.text = l.bio
        bioView.visibility = if (l.bio.isEmpty()) View.GONE else View.VISIBLE
        videosView.text = l.videosText
        val audienceView = findViewById<TextView>(R.id.audience_text)
        audienceView.text = l.audience
        audienceView.visibility = if (l.audience.isEmpty()) View.GONE else View.VISIBLE

        lastSummary = "@${l.handle} (${l.nickname})\n" +
            "Followers: ${l.followers}  Following: ${l.following}  Likes: ${l.likes}\n" +
            (if (l.delta.isNotEmpty()) l.delta + "\n" else "") +
            (if (l.bio.isNotEmpty()) l.bio + "\n" else "")

        avatarUrl = l.avatar
        loadAvatar()

        val hist = followerHistory(l.handle)
        if (hist.size >= 2) {
            chartBox.visibility = View.VISIBLE
            chartBox.removeAllViews()
            val chart = LineChartView(this)
            chart.setValues(hist)
            chartBox.addView(
                chart,
                android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
        } else {
            chartBox.visibility = View.GONE
        }
    }

    private fun followerHistory(handle: String): List<Long> {
        val out = mutableListOf<Long>()
        try {
            val arr = org.json.JSONArray(
                prefs().getString("snap_hist_" + handle.lowercase(), "[]")
            )
            for (i in 0 until arr.length()) out.add(arr.getJSONObject(i).optLong("f"))
        } catch (e: Exception) {
        }
        return out
    }

    private fun compact(n: Long): String = when {
        n >= 1_000_000_000 -> String.format(Locale.US, "%.1fB", n / 1_000_000_000.0)
        n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
        n >= 1_000 -> String.format(Locale.US, "%.1fK", n / 1_000.0)
        else -> n.toString()
    }

    private fun extractAvatar(user: JSONObject): String? {
        val av = user.optJSONObject("avatar")
        if (av != null) {
            for (k in listOf("thumb", "medium", "large")) {
                val u = av.optString(k)
                if (u.isNotEmpty()) return u
            }
        }
        val arr = user.optJSONArray("avatar_thumb")
        if (arr != null && arr.length() > 0) return arr.optString(0)
        return null
    }

    private fun loadAvatar() {
        val url = avatarUrl ?: return
        avatarView.setImageDrawable(null)
        Thread {
            try {
                val c = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 30000
                }
                val bytes = c.inputStream.use { it.readBytes() }
                val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ui.post { if (bmp != null) avatarView.setImageBitmap(bmp) }
            } catch (_: Exception) {
            }
        }.start()
    }

    private fun pushRecent(handle: String) {
        val p = prefs()
        val arr = try {
            org.json.JSONArray(p.getString("recent_handles", "[]"))
        } catch (e: Exception) {
            org.json.JSONArray()
        }
        val next = org.json.JSONArray()
        next.put(handle)
        for (i in 0 until arr.length()) {
            val h = arr.optString(i)
            if (h.isNotEmpty() && h != handle && next.length() < 5) next.put(h)
        }
        p.edit().putString("recent_handles", next.toString()).apply()
    }

    private fun renderRecent() {
        chipsRow.removeAllViews()
        val arr = try {
            org.json.JSONArray(prefs().getString("recent_handles", "[]"))
        } catch (e: Exception) {
            org.json.JSONArray()
        }
        val pad = (12 * resources.displayMetrics.density).toInt()
        for (i in 0 until arr.length()) {
            val h = arr.optString(i)
            if (h.isEmpty()) continue
            val b = Button(this)
            b.text = "@$h"
            b.setTextColor(getColor(R.color.cyan))
            b.background = getDrawable(R.drawable.bg_pill)
            b.textSize = 13f
            b.setAllCaps(false)
            b.minWidth = 0
            b.minHeight = 0
            b.setPadding(pad, pad / 2, pad, pad / 2)
            b.setOnClickListener {
                handleInput.setText(h)
                lookup()
            }
            chipsRow.addView(b)
        }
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

        // keep a history for the chart
        try {
            val hkey = "snap_hist_" + handle.lowercase()
            val hist = org.json.JSONArray(p.getString(hkey, "[]"))
            hist.put(JSONObject().put("f", followers).put("t", System.currentTimeMillis()))
            while (hist.length() > 30) hist.remove(0)
            p.edit().putString(hkey, hist.toString()).apply()
        } catch (e: Exception) {
        }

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

    private fun statusMessage(code: Int, message: String): String = when (code) {
        401, 403 -> getString(R.string.stats_key_invalid)
        429 -> getString(R.string.stats_rate_limited)
        else -> getString(R.string.stats_error, code, message)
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
