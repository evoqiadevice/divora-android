package com.architector.divora

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object GeminiClient {

    /**
     * Calls Gemini generateContent (REST). Returns the model's text reply.
     * Throws RuntimeException with a readable message on API errors.
     */
    suspend fun generate(
        apiKey: String,
        model: String,
        system: String,
        history: List<ChatMessage>,
        imageB64: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw RuntimeException("Нет ключа Gemini (открой настройки ⚙)")

        val endpoint =
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val root = JSONObject()
        val contents = JSONArray()
        history.forEachIndexed { i, m ->
            val c = JSONObject()
            c.put("role", if (m.role == "user") "user" else "model")
            val parts = JSONArray()
            parts.put(JSONObject().put("text", m.text))
            if (imageB64 != null && i == history.lastIndex && m.role == "user") {
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject()
                            .put("mime_type", "image/jpeg")
                            .put("data", imageB64)
                    )
                )
            }
            c.put("parts", parts)
            contents.put(c)
        }
        root.put("contents", contents)
        if (system.isNotBlank()) {
            root.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
            )
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 30000
            readTimeout = 60000
        }
        conn.outputStream.use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()

        if (code !in 200..299) {
            val msg = try {
                JSONObject(body).getJSONObject("error").getString("message")
            } catch (e: Exception) {
                "Ошибка сети: HTTP $code"
            }
            throw RuntimeException(msg)
        }

        val cands = JSONObject(body).optJSONArray("candidates")
        if (cands == null || cands.length() == 0) return@withContext ""
        val parts = cands.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
            ?: return@withContext ""
        val sb = StringBuilder()
        for (k in 0 until parts.length()) sb.append(parts.getJSONObject(k).optString("text", ""))
        sb.toString().trim()
    }
}
