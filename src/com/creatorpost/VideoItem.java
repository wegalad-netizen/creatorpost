package com.creatorpost;

import android.net.Uri;

import java.util.Locale;

public class VideoItem {
    public final Uri uri;
    public final String name;
    public final long durationMs;
    public final long sizeBytes;
    public final long dateModified;

    public VideoItem(Uri uri, String name, long durationMs, long sizeBytes, long dateModified) {
        this.uri = uri;
        this.name = name;
        this.durationMs = durationMs;
        this.sizeBytes = sizeBytes;
        this.dateModified = dateModified;
    }

    public String durationLabel() {
        long totalSec = durationMs / 1000;
        long m = totalSec / 60;
        long s = totalSec % 60;
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    public String sizeLabel() {
        if (sizeBytes <= 0) return "";
        double mb = sizeBytes / (1024.0 * 1024.0);
        return String.format(Locale.US, "%.1f MB", mb);
    }
}
