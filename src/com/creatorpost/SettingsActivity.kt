package com.creatorpost

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {

    companion object {
        private const val PREFS = "creatorpost"
        private const val KEY_EULER = "euler_api_key"
    }

    private lateinit var geminiStatus: TextView
    private lateinit var eulerStatus: TextView
    private lateinit var tiktokStatus: TextView

    private fun prefs() = getSharedPreferences(PREFS, MODE_PRIVATE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        geminiStatus = findViewById(R.id.gemini_status)
        eulerStatus = findViewById(R.id.euler_status)
        tiktokStatus = findViewById(R.id.tiktok_status)

        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        findViewById<View>(R.id.btn_set_gemini).setOnClickListener {
            editKey(GeminiCaptions.KEY_GEMINI, "AIza…")
        }
        findViewById<View>(R.id.btn_clear_gemini).setOnClickListener {
            prefs().edit().remove(GeminiCaptions.KEY_GEMINI).apply()
            refresh()
        }
        findViewById<View>(R.id.btn_set_euler).setOnClickListener {
            editKey(KEY_EULER, "euler_…")
        }
        findViewById<View>(R.id.btn_clear_euler).setOnClickListener {
            prefs().edit().remove(KEY_EULER).apply()
            refresh()
        }
        findViewById<View>(R.id.btn_set_tiktok).setOnClickListener { setTikTokHandle() }
        findViewById<View>(R.id.btn_clear_tiktok).setOnClickListener {
            prefs().edit().remove("my_tiktok_handle").apply()
            refresh()
        }
        findViewById<View>(R.id.btn_check_update).setOnClickListener {
            Updater.check(this)
            Toast.makeText(this, R.string.checking_updates, Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.btn_github).setOnClickListener {
            startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/wegalad-netizen/creatorpost")
                )
            )
        }

        findViewById<TextView>(R.id.version_text).text =
            getString(R.string.version_label, appVersion())

        refresh()
    }

    private fun appVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    private fun refresh() {
        geminiStatus.setText(
            if (prefs().getString(GeminiCaptions.KEY_GEMINI, null) != null)
                R.string.key_saved else R.string.key_not_set
        )
        eulerStatus.setText(
            if (prefs().getString(KEY_EULER, null) != null)
                R.string.key_saved else R.string.key_not_set
        )
        val handle = prefs().getString("my_tiktok_handle", null)
        tiktokStatus.text = if (handle.isNullOrEmpty()) getString(R.string.key_not_set) else "@$handle"
    }

    private fun setTikTokHandle() {
        val input = EditText(this)
        input.hint = "@handle"
        input.setText(prefs().getString("my_tiktok_handle", ""))
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad / 2, pad, 0)

        AlertDialog.Builder(this)
            .setTitle(R.string.my_tiktok)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val h = input.text.toString().trim().trimStart('@')
                if (h.isNotEmpty()) {
                    prefs().edit().putString("my_tiktok_handle", h).apply()
                    refresh()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun editKey(key: String, hintText: String) {
        val input = EditText(this)
        input.hint = hintText
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad / 2, pad, 0)

        AlertDialog.Builder(this)
            .setTitle(R.string.key_dialog_title)
            .setMessage(R.string.key_dialog_note)
            .setView(input)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val k = input.text.toString().trim()
                if (k.isNotEmpty()) {
                    prefs().edit().putString(key, k).apply()
                    refresh()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
