package com.architector.divora

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import com.architector.divora.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private val history = mutableListOf<ChatMessage>()
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.btnSend.setOnClickListener { send() }
        b.btnSettings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        b.btnLive.setOnClickListener { startActivity(Intent(this, LiveActivity::class.java)) }

        if (Prefs.getKey(this).isBlank()) {
            addBubble("bot", "Привет! Я Дивора. Нажми ⚙ и вставь свой ключ Gemini, чтобы начать общаться. Внизу 🎥 — живой режим с голосом и видео.")
        }
    }

    private fun send() {
        val text = b.input.text.toString().trim()
        if (text.isEmpty() || busy) return
        if (Prefs.getKey(this).isBlank()) {
            startActivity(Intent(this, SettingsActivity::class.java)); return
        }
        b.input.setText("")
        addBubble("user", text)
        history.add(ChatMessage("user", text))
        busy = true
        val bubble = addBubble("bot", "…")
        lifecycleScope.launch {
            try {
                val reply = GeminiClient.generate(
                    Prefs.getKey(this@MainActivity),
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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
