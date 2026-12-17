package com.creatorpost

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Generates a TikTok caption from the video itself using the Gemini API.
 * The video is uploaded through the Gemini File API (streamed from a cache
 * copy, so memory stays flat), then the model is asked for a caption.
 */
object GeminiCaptions {

    private const val BASE = "https://generativelanguage.googleapis.com"

    /** Tried in order; Google retires model names over time. */
    private val MODELS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.5-flash",
        "gemini-2.0-flash"
    )

    const val PREFS = "creatorpost"
    const val KEY_GEMINI = "gemini_api_key"

    private const val PROMPT =
        "You are a TikTok caption writer. Watch this video and reply with exactly three lines: " +
            "line 1 = a short title for the video (max 5 words, no hashtags, no emoji), " +
            "line 2 = ONE catchy caption (max 100 characters) with 1-2 fitting emoji, " +
            "line 3 = 3-5 relevant hashtags. No explanations."

    data class Result(val title: String, val caption: String, val tags: String)

    class ApiException(val code: Int, message: String) : Exception(message)

    fun generate(context: Context, uri: Uri, apiKey: String, done: (Result?, String?) -> Unit) {
        Thread {
            val handler = Handler(Looper.getMainLooper())
            try {
                val r = doGenerate(context, uri, apiKey)
                handler.post { done(r, null) }
            } catch (e: Exception) {
                handler.post { done(null, e.message ?: e.javaClass.simpleName) }
            }
        }.start()
    }

    private fun doGenerate(context: Context, uri: Uri, apiKey: String): Result {
        val mime = context.contentResolver.getType(uri) ?: "video/mp4"

        // copy to cache so we know the exact size and stream it in one pass
        val tmp = File(context.cacheDir, "gemini_upload.tmp")
        context.contentResolver.openInputStream(uri)?.use { input ->
            tmp.outputStream().use { out -> input.copyTo(out) }
        } ?: throw IllegalStateException("cannot open video")

        val file = upload(tmp, mime, apiKey)
        tmp.delete()
        val fileUri = file.optString("uri")
        val fileName = file.optString("name")
        waitUntilActive(fileName, file.optString("state"), apiKey)

        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().put("file_data", JSONObject().apply {
                        put("mime_type", mime)
                        put("file_uri", fileUri)
                    }))
                    put(JSONObject().put("text", PROMPT))
                })
            }))
        }
        var lastError: ApiException? = null
        for (model in MODELS) {
            try {
                val resp = post("$BASE/v1beta/models/$model:generateContent?key=$apiKey",
                    body.toString(), 180_000)
                val text = resp.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text")
                    ?: throw IllegalStateException("empty response from Gemini")
                return parse(text)
            } catch (e: ApiException) {
                if (e.code == 404) {
                    lastError = e
                } else {
                    throw e
                }
            }
        }
        throw lastError ?: IllegalStateException("no Gemini model available")
    }

    private fun upload(file: File, mime: String, apiKey: String): JSONObject {
        val size = file.length()
        val start = (URL("$BASE/upload/v1beta/files?key=$apiKey").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("X-Goog-Upload-Protocol", "resumable")
            setRequestProperty("X-Goog-Upload-Command", "start")
            setRequestProperty("X-Goog-Upload-Header-Content-Length", size.toString())
            setRequestProperty("X-Goog-Upload-Header-Content-Type", mime)
            setRequestProperty("Content-Type", "application/json")
        }
        start.outputStream.use {
            it.write("""{"file":{"display_name":"creatorpost-video"}}""".toByteArray())
        }
        start.inputStream.use { it.readBytes() }
        val uploadUrl = start.getHeaderField("X-Goog-Upload-URL")
            ?: throw IllegalStateException("upload URL missing (HTTP ${start.responseCode})")

        val up = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 300_000
            setFixedLengthStreamingMode(size)
            setRequestProperty("Content-Length", size.toString())
            setRequestProperty("X-Goog-Upload-Offset", "0")
            setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
        }
        file.inputStream().use { input ->
            up.outputStream.use { out -> input.copyTo(out) }
        }
        val text = up.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        return JSONObject(text).getJSONObject("file")
    }

    private fun waitUntilActive(name: String, state: String, apiKey: String) {
        var s = state
        var tries = 0
        while (s == "PROCESSING" && tries < 30 && name.isNotEmpty()) {
            Thread.sleep(2000)
            val conn = URL("$BASE/v1beta/$name?key=$apiKey").openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            val text = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            s = JSONObject(text).optString("state")
            tries++
        }
        if (s == "FAILED") throw IllegalStateException("Gemini could not process the video")
    }

    private fun post(url: String, body: String, readTimeout: Int): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            this.readTimeout = readTimeout
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toByteArray()) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
        val json = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IllegalStateException("HTTP $code from Gemini")
        }
        if (code !in 200..299) {
            throw ApiException(code, json.optJSONObject("error")?.optString("message")
                ?: "HTTP $code from Gemini")
        }
        return json
    }

    private fun parse(text: String): Result {
        val tagRegex = Regex("#[\\p{L}\\p{N}_]+")
        val lines = text.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
        val first = lines.firstOrNull().orEmpty()
        val title = if (lines.size >= 3 && !tagRegex.containsMatchIn(first) && first.length <= 40) first else ""
        val captionLine = if (title.isNotEmpty()) lines[1] else first
        val tags = tagRegex.findAll(text).map { it.value }.distinct().joinToString(" ")
        val caption = captionLine.replace(tagRegex, "").trim().trimEnd(',', ';', '-').trim()
        return Result(title.trim(), caption.ifEmpty { text.take(100).trim() }, tags)
    }
}
