package com.creatorpost

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Shared Gemini REST plumbing: model list, errors and POST. */
object GeminiApi {

    private const val BASE = "https://generativelanguage.googleapis.com"

    /** Tried in order; Google retires model names over time. */
    val MODELS = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.5-flash",
        "gemini-2.0-flash"
    )

    class ApiException(val code: Int, message: String) : Exception(message)

    fun post(model: String, apiKey: String, body: String, readTimeout: Int): JSONObject {
        val conn = (URL("$BASE/v1beta/models/$model:generateContent?key=$apiKey")
            .openConnection() as HttpURLConnection).apply {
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
            throw ApiException(
                code,
                json.optJSONObject("error")?.optString("message") ?: "HTTP $code from Gemini"
            )
        }
        return json
    }

    fun textOf(resp: JSONObject): String =
        resp.optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text")
            ?: ""

    fun promptBody(prompt: String): String = JSONObject().apply {
        put("contents", org.json.JSONArray().put(JSONObject().apply {
            put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))
        }))
    }.toString()
}
