package com.creatorpost

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Checks the latest GitHub release of this repo, downloads the APK and
 * hands it to Android's package installer.
 */
class Updater private constructor(private val activity: Activity) {

    companion object {
        private const val OWNER = "wegalad-netizen"
        private const val REPO = "creatorpost"
        private const val API = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"
        const val PROVIDER_AUTHORITY = "com.creatorpost.updates"
        const val APK_NAME = "update.apk"

        fun check(activity: Activity) = Updater(activity).checkInBackground()
    }

    private val ui = Handler(Looper.getMainLooper())

    private fun checkInBackground() {
        Thread {
            try {
                val o = JSONObject(fetchString(API))
                val latest = o.optString("tag_name", "").replaceFirst("^v".toRegex(), "")
                if (!isNewer(latest, currentVersion())) return@Thread

                var apkUrl: String? = null
                var apkSize = 0L
                val assets = o.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val u = asset.optString("browser_download_url", "")
                        if (u.endsWith(".apk")) {
                            apkUrl = u
                            apkSize = asset.optLong("size")
                            break
                        }
                    }
                }
                val url = apkUrl ?: return@Thread
                ui.post { prompt(latest, url, apkSize) }
            } catch (_: Exception) {
                // offline or repo not reachable: stay silent
            }
        }.start()
    }

    private fun currentVersion(): String = try {
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "0"
    } catch (e: Exception) {
        "0"
    }

    private fun isNewer(latest: String, current: String): Boolean {
        val a = latest.split(".")
        val b = current.split(".")
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = if (i < a.size) parseIntSafe(a[i]) else 0
            val y = if (i < b.size) parseIntSafe(b[i]) else 0
            if (x != y) return x > y
        }
        return false
    }

    private fun parseIntSafe(s: String): Int =
        s.replace(Regex("[^0-9].*$"), "").toIntOrNull() ?: 0

    private fun prompt(version: String, url: String, size: Long) {
        val sizeLabel = if (size > 0)
            String.format(Locale.US, "%.0f KB", size / 1024.0)
        else
            activity.getString(R.string.app_name)
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.update_title, version))
            .setMessage(activity.getString(R.string.update_message, sizeLabel))
            .setPositiveButton(R.string.update_now) { _, _ -> download(url) }
            .setNegativeButton(R.string.later, null)
            .show()
    }

    private fun download(url: String) {
        Toast.makeText(activity, R.string.downloading, Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val out = File(activity.cacheDir, APK_NAME)
                val c = connect(url)
                c.inputStream.use { input ->
                    FileOutputStream(out).use { fos ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            fos.write(buf, 0, r)
                        }
                    }
                }
                c.disconnect()
                ui.post { install() }
            } catch (e: Exception) {
                ui.post {
                    Toast.makeText(activity, R.string.download_failed, Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun install() {
        val pm = activity.packageManager
        if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity)
                .setMessage(R.string.allow_install)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    activity.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + activity.packageName)
                        )
                    )
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            return
        }
        val uri = Uri.Builder()
            .scheme("content")
            .authority(PROVIDER_AUTHORITY)
            .appendPath(APK_NAME)
            .build()
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            activity.startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(activity, R.string.download_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun fetchString(url: String): String {
        val c = connect(url)
        return try {
            c.inputStream.use { String(it.readBytes(), StandardCharsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    private fun connect(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 30000
            setRequestProperty("User-Agent", "CreatorPost-Updater")
            instanceFollowRedirects = true
        }
}
