package com.architector.divora

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val API = "https://generativelanguage.googleapis.com"

object GeminiClient {

    /** Calls Gemini generateContent. Returns the model's text reply. */
    suspend fun generate(
        apiKey: String,
        model: String,
        system: String,
        history: List<ChatMessage>,
        imageB64: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw RuntimeException("Нет ключа Gemini (открой настройки ⚙)")

        val endpoint = "$API/v1beta/models/$model:generateContent?key=$apiKey"

        val root = JSONObject()
        val contents = JSONArray()
        history.forEachIndexed { i, m ->
            val c = JSONObject()
            c.put("role", if (m.role == "user") "user" else "model")
            val parts = JSONArray()
            if (m.text.isNotBlank()) parts.put(JSONObject().put("text", m.text))
            m.parts.forEach { parts.put(it) }
            if (imageB64 != null && i == history.lastIndex && m.role == "user") {
                parts.put(
                    JSONObject().put(
                        "inline_data",
                        JSONObject().put("mime_type", "image/jpeg").put("data", imageB64)
                    )
                )
            }
            if (parts.length() == 0) parts.put(JSONObject().put("text", " "))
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
            readTimeout = 120000
        }
        conn.outputStream.use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }

        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        conn.disconnect()

        if (code !in 200..299) throw RuntimeException(errorMessage(body, code))

        val cands = JSONObject(body).optJSONArray("candidates")
        if (cands == null || cands.length() == 0) return@withContext ""
        val parts = cands.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
            ?: return@withContext ""
        val sb = StringBuilder()
        for (k in 0 until parts.length()) sb.append(parts.getJSONObject(k).optString("text", ""))
        sb.toString().trim()
    }

    internal fun errorMessage(body: String, code: Int): String = try {
        JSONObject(body).getJSONObject("error").getString("message")
    } catch (e: Exception) {
        "Ошибка сети: HTTP $code"
    }
}

/**
 * Turns a picked file into a Gemini content part.
 * Text-like files are read and sent as text; everything else goes through the Gemini Files API.
 */
object FileUploader {
    private const val MAX_TEXT = 150_000

    private val TEXT_EXT = setOf(
        "txt", "md", "csv", "tsv", "json", "xml", "html", "htm", "py", "kt", "java", "js", "ts",
        "css", "log", "yaml", "yml", "ini", "cfg", "sql", "sh", "bat", "ps1", "c", "cpp", "h",
        "cs", "go", "rs", "php", "rb", "swift", "srt", "vtt", "gradle", "properties"
    )

    fun nameOf(cr: ContentResolver, uri: Uri): String {
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0) c.getString(i)?.let { return it }
            }
        }
        return uri.lastPathSegment ?: "file"
    }

    suspend fun prepare(ctx: Context, apiKey: String, uri: Uri): JSONObject = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        val name = nameOf(cr, uri)
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = cr.getType(uri)?.takeIf { it.isNotBlank() }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"

        if (mime.startsWith("text/") || ext in TEXT_EXT) {
            val bytes = cr.openInputStream(uri)?.use { it.readBytes() }
                ?: throw RuntimeException("Не открылся файл $name")
            var txt = String(bytes, Charsets.UTF_8)
            if (txt.length > MAX_TEXT) txt = txt.take(MAX_TEXT) + "\n…(обрезано)"
            return@withContext JSONObject().put("text", "Файл «$name»:\n```\n$txt\n```")
        }

        if (Prefs.cloud(ctx)) throw IllegalArgumentException("Эвокия принимает текстовые вложения. Для изображений выберите Gemini.")
        // Binary (image, video, audio, pdf...): copy to cache and upload via Files API.
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val tmp = File(ctx.cacheDir, "up_${System.currentTimeMillis()}_$safe")
        cr.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
            ?: throw RuntimeException("Не открылся файл $name")
        try {
            val (fileName, fileUri) = upload(apiKey, tmp, name, mime)
            awaitActive(apiKey, fileName)
            JSONObject().put("file_data", JSONObject().put("mime_type", mime).put("file_uri", fileUri))
        } finally {
            tmp.delete()
        }
    }

    /** Resumable upload. Returns (resource name like "files/abc", file uri). */
    private fun upload(apiKey: String, file: File, name: String, mime: String): Pair<String, String> {
        val start = (URL("$API/upload/v1beta/files?key=$apiKey").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("X-Goog-Upload-Protocol", "resumable")
            setRequestProperty("X-Goog-Upload-Command", "start")
            setRequestProperty("X-Goog-Upload-Header-Content-Length", file.length().toString())
            setRequestProperty("X-Goog-Upload-Header-Content-Type", mime)
            setRequestProperty("Content-Type", "application/json")
        }
        start.outputStream.use {
            it.write(JSONObject().put("file", JSONObject().put("display_name", name)).toString().toByteArray())
        }
        val sc = start.responseCode
        if (sc !in 200..299) {
            val body = start.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
            throw RuntimeException(GeminiClient.errorMessage(body, sc))
        }
        val uploadUrl = start.getHeaderField("X-Goog-Upload-URL")
            ?: throw RuntimeException("Нет адреса загрузки от Google")
        start.disconnect()

        val up = (URL(uploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setFixedLengthStreamingMode(file.length())
            setRequestProperty("X-Goog-Upload-Offset", "0")
            setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
        }
        file.inputStream().use { input -> up.outputStream.use { input.copyTo(it, 1 shl 16) } }
        val uc = up.responseCode
        val body = (if (uc in 200..299) up.inputStream else up.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        up.disconnect()
        if (uc !in 200..299) throw RuntimeException(GeminiClient.errorMessage(body, uc))

        val f = JSONObject(body).getJSONObject("file")
        return Pair(f.getString("name"), f.getString("uri"))
    }

    /** Video and some documents need processing before they can be used. */
    private suspend fun awaitActive(apiKey: String, fileName: String) {
        repeat(90) {
            val c = URL("$API/v1beta/$fileName?key=$apiKey").openConnection() as HttpURLConnection
            val body = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            when (JSONObject(body).optString("state", "ACTIVE")) {
                "ACTIVE" -> return
                "FAILED" -> throw RuntimeException("Gemini не смог обработать файл")
            }
            delay(2000)
        }
        throw RuntimeException("Файл обрабатывается слишком долго")
    }
}
