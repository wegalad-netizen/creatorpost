package com.creatorpost

import android.os.Handler
import android.os.Looper

/** Text-only Gemini calls (no video), e.g. for content ideas. */
object GeminiText {

    fun generate(apiKey: String, prompt: String, done: (String?, String?) -> Unit) {
        Thread {
            val handler = Handler(Looper.getMainLooper())
            try {
                val body = GeminiApi.promptBody(prompt)
                var last: GeminiApi.ApiException? = null
                for (model in GeminiApi.MODELS) {
                    try {
                        val text = GeminiApi.textOf(GeminiApi.post(model, apiKey, body, 60_000))
                        if (text.isNotEmpty()) {
                            handler.post { done(text, null) }
                            return@Thread
                        }
                    } catch (e: GeminiApi.ApiException) {
                        if (e.code == 404) last = e else throw e
                    }
                }
                throw last ?: IllegalStateException("no Gemini model available")
            } catch (e: Exception) {
                handler.post { done(null, e.message ?: e.javaClass.simpleName) }
            }
        }.start()
    }
}
