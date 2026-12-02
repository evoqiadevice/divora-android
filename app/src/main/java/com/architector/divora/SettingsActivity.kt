package com.architector.divora

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.SeekBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.architector.divora.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var b: ActivitySettingsBinding
    private val models = listOf(Prefs.DEFAULT_MODEL, "gemini-3.5-flash", "gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite")
    private val langs = listOf("ru-RU" to "Русский", "uk-UA" to "Українська")
    private var pickedVideo: String = ""

    private val pickVideo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            pickedVideo = uri.toString()
            b.videoInfo.text = "✓ выбрано своё видео"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.model.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, models)
        b.model.setSelection(models.indexOf(Prefs.getModel(this)).coerceAtLeast(0))

        b.lang.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, langs.map { it.second })
        b.lang.setSelection(langs.indexOfFirst { it.first == Prefs.getLang(this) }.coerceAtLeast(0))

        b.cloudHost.setText(Prefs.host(this))
        b.cloudToken.setText(Prefs.token(this))
        b.key.setText(Prefs.getKey(this))
        b.persona.setText(Prefs.getPersona(this))
        pickedVideo = Prefs.getVideo(this)
        b.videoInfo.text = if (pickedVideo.isNotBlank()) "✓ выбрано своё видео" else "✓ используется встроенное видео Диворы"

        b.holoOn.isChecked = Prefs.getHoloOn(this)
        b.holoAlpha.max = 60
        b.holoAlpha.progress = Prefs.getHoloAlpha(this)
        b.holoAlphaLabel.text = "Прозрачность: ${b.holoAlpha.progress}%"
        b.holoAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                b.holoAlphaLabel.text = "Прозрачность: $progress%"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        b.btnPickVideo.setOnClickListener { pickVideo.launch(arrayOf("video/*")) }

        b.btnSave.setOnClickListener {
            val h = b.cloudHost.text.toString().trim().lowercase()
            if ((models[b.model.selectedItemPosition] == Prefs.DEFAULT_MODEL || h.isNotEmpty()) && !Cloud.validHost(h)) { b.cloudHost.error = "Нужен адрес HTTPS-прокси RunPod без пути"; return@setOnClickListener }
            Prefs.cloudSettings(this,h,b.cloudToken.text.toString().trim())
            Prefs.setKey(this, b.key.text.toString().trim())
            Prefs.setModel(this, models[b.model.selectedItemPosition])
            Prefs.setLang(this, langs[b.lang.selectedItemPosition].first)
            Prefs.setPersona(this, b.persona.text.toString().trim().ifBlank { getString(R.string.default_persona) })
            Prefs.setVideo(this, pickedVideo)
            Prefs.setHoloOn(this, b.holoOn.isChecked)
            Prefs.setHoloAlpha(this, b.holoAlpha.progress)
            setResult(Activity.RESULT_OK)
            finish()
        }
    }
}
