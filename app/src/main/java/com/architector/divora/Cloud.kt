package com.architector.divora
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object Cloud {
    fun validHost(h: String) = Regex("[a-z0-9-]+-[0-9]+[.]proxy[.]runpod[.]net").matches(h)
    suspend fun generate(ctx: Context, key: String, model: String, system: String, history: List<ChatMessage>, image: String? = null): String {
        if (model != Prefs.DEFAULT_MODEL) return GeminiClient.generate(key, model, system, history, image)
        require(image == null) { "Эвокия работает с текстом. Отключите передачу камеры или выберите Gemini." }
        val host = Prefs.host(ctx)
        require(validHost(host))
        val messages = JSONArray()
        for (m in history.takeLast(20)) {
            require(m.parts.all { it.has("text") }) { "Облачной Эвокии доступны только текстовые вложения." }
            val content = (listOf(m.text) + m.parts.map { it.getString("text") }).joinToString("\n")
            messages.put(JSONObject().put("role", if(m.role=="user") "user" else "assistant").put("content",content))
        }
        val data = JSONObject().put("model", model).put("messages", messages).put("stream",false).toString().toByteArray(Charsets.UTF_8)
        return withContext(Dispatchers.IO) {
            val c=URL("https://"+host+"/api/chat").openConnection() as HttpsURLConnection
            try {
                c.requestMethod="POST"; c.instanceFollowRedirects=false; c.connectTimeout=20000; c.readTimeout=150000; c.doOutput=true
                c.setRequestProperty("Content-Type","application/json")
                c.setRequestProperty("Authorization","Bearer "+key.removePrefix("Bearer ").trim())
                c.outputStream.use { it.write(data) }
                when(val status=c.responseCode) {
                    200 -> JSONObject(c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }).getJSONObject("message").getString("content")
                    401,403 -> error("Проверьте токен доступа к поду.")
                    524 -> error("Под не успел ответить. Проверьте его состояние и повторите запрос.")
                    else -> error("Ollama: HTTP "+status)
                }
            } finally { c.disconnect() }
        }
    }
}
