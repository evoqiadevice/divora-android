package com.architector.divora

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import com.architector.divora.databinding.ActivityMainBinding
import kotlinx.coroutines.launch
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var holo: HologramView
    private val history = mutableListOf<ChatMessage>()
    private val pendingParts = mutableListOf<JSONObject>()
    private val pendingNames = mutableListOf<String>()
    private var busy = false
    private var uploading = false

    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) attachFiles(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        // Translucent Divora hologram above the chat. It passes touches through.
        holo = HologramView(this)
        findViewById<ViewGroup>(android.R.id.content).addView(
            holo, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        b.btnSend.setOnClickListener { send() }
        b.btnAttach.setOnClickListener { pickFiles.launch(arrayOf("*/*")) }
        b.btnSettings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        b.btnLive.setOnClickListener { startActivity(Intent(this, LiveActivity::class.java)) }

        if (Prefs.activeKey(this).isBlank()) {
            addBubble("bot", "Привет! Я Дивора. Нажми ⚙ и вставь свой ключ выбранной модели, чтобы начать общаться. 📎 — прикрепить любой файл. Внизу 🎥 — живой режим с голосом и видео.")
        }
    }

    private var conversationBackend: String? = null
    override fun onResume() {
        super.onResume()
        val backend = Prefs.getModel(this) + ":" + Prefs.host(this)
        if (conversationBackend != null && conversationBackend != backend) { recreate(); return }
        conversationBackend = backend
        holo.applyPrefs()
    }

    override fun onPause() {
        super.onPause()
        holo.pauseVideo()
    }

    private fun attachFiles(uris: List<Uri>) {
        val key = Prefs.activeKey(this)
        if (key.isBlank()) {
            toast("Сначала вставь ключ выбранной модели в ⚙")
            return
        }
        uploading = true
        b.input.hint = "загружаю файлы…"
        lifecycleScope.launch {
            for (u in uris) {
                try {
                    val part = FileUploader.prepare(this@MainActivity, key, u)
                    pendingParts.add(part)
                    pendingNames.add(FileUploader.nameOf(contentResolver, u))
                } catch (e: Exception) {
                    toast("Файл не загружен: " + (e.message ?: "ошибка"))
                }
            }
            uploading = false
            updateAttachHint()
        }
    }

    private fun updateAttachHint() {
        b.input.hint = if (pendingNames.isEmpty()) getString(R.string.hint_input)
        else "📎 ${pendingNames.size} шт. — напиши сообщение и отправь"
    }

    private fun send() {
        val typed = b.input.text.toString().trim()
        if ((typed.isEmpty() && pendingParts.isEmpty()) || busy) return
        if (uploading) { toast("Подожди, файлы ещё загружаются"); return }
        if (Prefs.activeKey(this).isBlank()) {
            startActivity(Intent(this, SettingsActivity::class.java)); return
        }

        val label = if (pendingNames.isNotEmpty())
            "📎 " + pendingNames.joinToString(", ") + (if (typed.isNotEmpty()) "\n" else "") else ""
        val shown = label + typed
        val attached = pendingParts.toList()
        pendingParts.clear()
        pendingNames.clear()
        updateAttachHint()

        b.input.setText("")
        addBubble("user", shown)
        history.add(ChatMessage("user", shown, attached))
        busy = true
        val bubble = addBubble("bot", "…")
        lifecycleScope.launch {
            try {
                val reply = Cloud.generate(this@MainActivity,
                    Prefs.activeKey(this@MainActivity),
                    Prefs.getModel(this@MainActivity),
                    Prefs.getPersona(this@MainActivity),
                    history
                )
                val out = reply.ifBlank { "(пустой ответ)" }
                bubble.text = out
                history.add(ChatMessage("model", out))
            } catch (e: Exception) {
                bubble.text = "⚠️ " + (e.message ?: "ошибка")
            } finally {
                busy = false
                scrollDown()
            }
        }
    }

    private fun addBubble(role: String, text: String): TextView {
        val tv = TextView(this)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.topMargin = dp(5); lp.bottomMargin = dp(5)
        lp.gravity = if (role == "user") Gravity.END else Gravity.START
        tv.layoutParams = lp
        tv.setBackgroundResource(if (role == "user") R.drawable.bg_bubble_user else R.drawable.bg_bubble_bot)
        tv.setPadding(dp(13), dp(10), dp(13), dp(10))
        tv.setTextColor(Color.parseColor("#ECE6F6"))
        tv.textSize = 15.5f
        tv.text = text
        tv.maxWidth = (resources.displayMetrics.widthPixels * 0.84).toInt()
        b.messages.addView(tv)
        scrollDown()
        return tv
    }

    private fun scrollDown() {
        b.scroll.post { b.scroll.fullScroll(NestedScrollView.FOCUS_DOWN) }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
