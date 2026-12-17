package com.creatorpost;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Checks the latest GitHub release of this repo, downloads the APK and
 * hands it to Android's package installer.
 */
public class Updater {

    private static final String OWNER = "wegalad-netizen";
    private static final String REPO = "creatorpost";
    private static final String API =
            "https://api.github.com/repos/" + OWNER + "/" + REPO + "/releases/latest";
    public static final String PROVIDER_AUTHORITY = "com.creatorpost.updates";
    public static final String APK_NAME = "update.apk";

    private final Activity activity;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Updater(Activity activity) {
        this.activity = activity;
    }

    public static void check(Activity activity) {
        new Updater(activity).checkInBackground();
    }

    private void checkInBackground() {
        new Thread(() -> {
            try {
                String json = fetchString(API);
                JSONObject o = new JSONObject(json);
                String latest = o.optString("tag_name", "").replaceFirst("^v", "");
                if (!isNewer(latest, currentVersion())) return;

                String apkUrl = null;
                long apkSize = 0;
                JSONArray assets = o.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String u = asset.optString("browser_download_url", "");
                        if (u.endsWith(".apk")) {
                            apkUrl = u;
                            apkSize = asset.optLong("size");
                            break;
                        }
                    }
                }
                if (apkUrl == null) return;
                final String url = apkUrl;
                final String version = latest;
                final long size = apkSize;
                ui.post(() -> prompt(version, url, size));
            } catch (Exception ignored) {
                // offline or repo not reachable: stay silent
            }
        }).start();
    }

    private String currentVersion() {
        try {
            return activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    static boolean isNewer(String latest, String current) {
        String[] a = latest.split("\\.");
        String[] b = current.split("\\.");
        int n = Math.max(a.length, b.length);
        for (int i = 0; i < n; i++) {
            int x = i < a.length ? parseIntSafe(a[i]) : 0;
            int y = i < b.length ? parseIntSafe(b[i]) : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.replaceAll("[^0-9].*$", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private void prompt(String version, String url, long size) {
        String sizeLabel = size > 0
                ? String.format(java.util.Locale.US, "%.0f KB", size / 1024.0)
                : activity.getString(R.string.app_name);
        new AlertDialog.Builder(activity)
                .setTitle(activity.getString(R.string.update_title, version))
                .setMessage(activity.getString(R.string.update_message, sizeLabel))
                .setPositiveButton(R.string.update_now, (d, w) -> download(url))
                .setNegativeButton(R.string.later, null)
                .show();
    }

    private void download(String url) {
        Toast.makeText(activity, R.string.downloading, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File out = new File(activity.getCacheDir(), APK_NAME);
                HttpURLConnection c = connect(url);
                try (InputStream in = c.getInputStream();
                     FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[64 * 1024];
                    int r;
                    while ((r = in.read(buf)) > 0) fos.write(buf, 0, r);
                }
                c.disconnect();
                ui.post(this::install);
            } catch (Exception e) {
                ui.post(() -> Toast.makeText(activity, R.string.download_failed, Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void install() {
        PackageManager pm = activity.getPackageManager();
        if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
            new AlertDialog.Builder(activity)
                    .setMessage(R.string.allow_install)
                    .setPositiveButton(android.R.string.ok, (d, w) -> activity.startActivity(
                            new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + activity.getPackageName()))))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        Uri uri = new Uri.Builder()
                .scheme("content")
                .authority(PROVIDER_AUTHORITY)
                .appendPath(APK_NAME)
                .build();
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(activity, R.string.download_failed, Toast.LENGTH_LONG).show();
        }
    }

    private String fetchString(String url) throws Exception {
        HttpURLConnection c = connect(url);
        try (InputStream in = c.getInputStream()) {
            byte[] all = readAll(in);
            return new String(all, StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    private HttpURLConnection connect(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "CreatorPost-Updater");
        c.setInstanceFollowRedirects(true);
        return c;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int r;
        while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
        return bos.toByteArray();
    }
}
