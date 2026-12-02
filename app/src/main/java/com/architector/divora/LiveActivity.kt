package com.architector.divora

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.architector.divora.databinding.ActivityLiveBinding
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

class LiveActivity : AppCompatActivity() {

    private lateinit var b: ActivityLiveBinding
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private val history = mutableListOf<ChatMessage>()
    private val pendingParts = mutableListOf<JSONObject>()
    private val pendingNames = mutableListOf<String>()

    private var listening = false
    private var speaking = false
    private var micWanted = false
    private var camForAI = false
    private var ttsReady = false
    private var uploading = false

    private var imageCapture: ImageCapture? = null
    private var lastFrameB64: String? = null

    private val perms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { res ->
        if (res[Manifest.permission.CAMERA] == true) startCamera()
        if (res[Manifest.permission.RECORD_AUDIO] != true) setStatus("нужен доступ к микрофону")
    }

    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) attachFiles(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityLiveBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupAvatar()
        setupTts()

        b.btnEnd.setOnClickListener { finish() }
        b.btnMic.setOnClickListener { toggleMic() }
        b.btnAttach.setOnClickListener { pickFiles.launch(arrayOf("*/*")) }
        b.btnCam.setOnClickListener {
            if (Prefs.cloud(this)) { toast("Эвокия принимает голос и текст; для анализа кадров выберите Gemini."); return@setOnClickListener }
            camForAI = !camForAI
            b.btnCam.alpha = if (camForAI) 1f else 0.6f
            toast(if (camForAI) "Дивора видит камеру" else "камера для ИИ выкл")
        }
        b.btnCam.alpha = 0.6f

        requestPerms()
        setStatus(
            if (SpeechRecognizer.isRecognitionAvailable(this)) "нажми 🎙 чтобы говорить"
            else "распознавание речи недоступно"
        )
    }

    private fun requestPerms() {
        val need = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.RECORD_AUDIO)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            need.add(Manifest.permission.CAMERA)
        if (need.isEmpty()) startCamera() else perms.launch(need.toTypedArray())
    }

    // ---------- Avatar video ----------
    private fun setupAvatar() {
        // Own video from settings if chosen, otherwise the bundled Divora video.
        val custom = Prefs.getVideo(this)
        val uri = if (custom.isNotBlank()) Uri.parse(custom)
                  else Uri.parse("android.resource://$packageName/${R.raw.divora_avatar}")
        try {
            b.avatar.setVideoURI(uri)
            b.avatar.setOnPreparedListener { mp ->
                mp.isLooping = true
                mp.setVolume(0f, 0f)   // voice comes from TTS, not the video
                mp.seekTo(1)           // show the first frame while idle
            }
            b.placeholder.visibility = View.GONE
        } catch (e: Exception) {
            b.placeholder.visibility = View.VISIBLE
        }
    }

    private fun playAvatar() {
        try { b.avatar.start() } catch (_: Exception) {}
    }

    private fun pauseAvatar() {
        try { if (b.avatar.isPlaying) b.avatar.pause() } catch (_: Exception) {}
    }

    // ---------- Text-to-speech ----------
    private fun setupTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.language = localeFor(Prefs.getLang(this))
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) = runOnUiThread { speaking = true; setStatus("говорит…"); playAvatar() }
                    override fun onDone(id: String?) = runOnUiThread { speaking = false; pauseAvatar(); afterSpeak() }
                    @Deprecated("deprecated") override fun onError(id: String?) = runOnUiThread { speaking = false; pauseAvatar(); afterSpeak() }
                })
            }
        }
    }

    private fun localeFor(lang: String) = if (lang.startsWith("uk")) Locale("uk", "UA") else Locale("ru", "RU")

    private fun afterSpeak() {
        if (micWanted) startListening() else setStatus("нажми 🎙")
    }

    private fun speak(text: String) {
        if (!ttsReady) { setStatus("нажми 🎙"); return }
        tts?.language = localeFor(Prefs.getLang(this))
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "divora")
    }

    // ---------- Files ----------
    private fun attachFiles(uris: List<Uri>) {
        val key = Prefs.activeKey(this)
        if (key.isBlank()) { toast("Сначала вставь ключ выбранной модели в ⚙"); return }
        uploading = true
        setStatus("загружаю файлы…")
        lifecycleScope.launch {
            for (u in uris) {
                try {
                    val part = FileUploader.prepare(this@LiveActivity, key, u)
                    pendingParts.add(part)
                    pendingNames.add(FileUploader.nameOf(contentResolver, u))
                } catch (e: Exception) {
                    toast("Файл не загружен: " + (e.message ?: "ошибка"))
                }
            }
            uploading = false
            if (pendingNames.isNotEmpty()) {
                b.caption.text = "📎 " + pendingNames.joinToString(", ") + "\nскажи, что с ними сделать"
            }
            setStatus("нажми 🎙")
        }
    }

    // ---------- Microphone / recognition ----------
    private fun toggleMic() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { toast("Распознавание речи недоступно на устройстве"); return }
        if (listening) { micWanted = false; stopListening(); setStatus("пауза") }
        else { micWanted = true; if (speaking) tts?.stop(); startListening() }
    }

    private fun startListening() {
        if (listening) return
        if (camForAI) captureFrame()
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(listener) }
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Prefs.getLang(this@LiveActivity))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            recognizer?.startListening(intent)
            listening = true; micOn(true); setStatus("слушаю…")
        } catch (_: Exception) {}
    }

    private fun stopListening() {
        try { recognizer?.stopListening() } catch (_: Exception) {}
        try { recognizer?.cancel() } catch (_: Exception) {}
        listening = false; micOn(false)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(p0: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(p0: Float) {}
        override fun onBufferReceived(p0: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onError(error: Int) {
            listening = false; micOn(false)
            when {
                error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> { toast("Разреши микрофон"); micWanted = false; setStatus("нужен микрофон") }
                micWanted && !speaking -> b.btnMic.postDelayed({ if (micWanted && !speaking && !listening) startListening() }, 400)
                else -> setStatus("нажми 🎙")
            }
        }
        override fun onResults(results: Bundle?) {
            listening = false; micOn(false)
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) handleUtterance(text)
            else if (micWanted && !speaking) startListening()
        }
        override fun onPartialResults(partial: Bundle?) {
            val text = partial?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
            if (text.isNotEmpty()) b.caption.text = "Ты: $text"
        }
        override fun onEvent(p0: Int, p1: Bundle?) {}
    }

    private fun micOn(on: Boolean) {
        b.btnMic.setBackgroundResource(if (on) R.drawable.bg_circle_accent else R.drawable.bg_circle_panel)
    }

    // ---------- Conversation ----------
    private fun handleUtterance(text: String) {
        setStatus("думает…")
        val attached = pendingParts.toList()
        val label = if (pendingNames.isNotEmpty())
            "📎 " + pendingNames.joinToString(", ") + "\n" else ""
        pendingParts.clear()
        pendingNames.clear()

        b.caption.text = "Ты: $text"
        history.add(ChatMessage("user", label + text, attached))
        val img = lastFrameB64.takeIf { camForAI }
        lifecycleScope.launch {
            try {
                val reply = Cloud.generate(this@LiveActivity,
                    Prefs.activeKey(this@LiveActivity),
                    Prefs.getModel(this@LiveActivity),
                    Prefs.getPersona(this@LiveActivity),
                    history, img
                ).ifBlank { "…" }
                history.add(ChatMessage("model", reply))
                b.caption.text = reply
                speak(reply)
            } catch (e: Exception) {
                b.caption.text = "Ошибка: " + (e.message ?: "")
                setStatus("нажми 🎙")
                if (history.isNotEmpty()) history.removeAt(history.lastIndex)
            }
        }
    }

    // ---------- Camera ----------
    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(b.selfcam.surfaceProvider) }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, imageCapture)
            } catch (_: Exception) {
                // no camera available — live mode still works by voice only
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureFrame() {
        val ic = imageCapture ?: return
        try {
            ic.takePicture(ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    try {
                        val buf = image.planes[0].buffer
                        val bytes = ByteArray(buf.remaining()); buf.get(bytes)
                        lastFrameB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    } catch (_: Exception) {} finally { image.close() }
                }
                override fun onError(exc: ImageCaptureException) {}
            })
        } catch (_: Exception) {}
    }

    // ---------- helpers ----------
    private fun setStatus(s: String) { b.status.text = s }
    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        super.onDestroy()
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) {}
        try { recognizer?.destroy() } catch (_: Exception) {}
        try { b.avatar.stopPlayback() } catch (_: Exception) {}
    }
}
