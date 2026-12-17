package com.creatorpost

import android.net.Uri
import java.util.Locale

data class VideoItem(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateModified: Long
) {
    fun durationLabel(): String {
        val totalSec = durationMs / 1000
        return String.format(Locale.US, "%d:%02d", totalSec / 60, totalSec % 60)
    }

    fun sizeLabel(): String {
        if (sizeBytes <= 0) return ""
        return String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
    }
}
