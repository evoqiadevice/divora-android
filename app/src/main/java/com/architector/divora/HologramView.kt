package com.architector.divora

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView

/**
 * Translucent looping Divora video laid over the whole screen.
 * It never takes touches, so the chat underneath stays fully usable.
 */
class HologramView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var tex: SurfaceTexture? = null
    private var videoW = 0
    private var videoH = 0

    init {
        isOpaque = false
        isClickable = false
        isFocusable = false
        surfaceTextureListener = this
    }

    /** Applies on/off and opacity from settings. Call on resume. */
    fun applyPrefs() {
        alpha = Prefs.getHoloAlpha(context) / 100f
        if (Prefs.getHoloOn(context)) {
            visibility = VISIBLE
            startPlayer()
        } else {
            visibility = GONE
            releasePlayer()
        }
    }

    /** Stops decoding while the screen is not visible. */
    fun pauseVideo() = releasePlayer()

    private fun sourceUri(): Uri {
        val custom = Prefs.getVideo(context)
        return if (custom.isNotBlank()) Uri.parse(custom)
        else Uri.parse("android.resource://${context.packageName}/${R.raw.divora_avatar}")
    }

    private fun startPlayer() {
        val t = tex ?: return          // starts from onSurfaceTextureAvailable
        if (player != null) return
        val mp = MediaPlayer()
        try {
            mp.setDataSource(context, sourceUri())
            val s = Surface(t)
            surface = s
            mp.setSurface(s)
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoW = w; videoH = h; fitCenterCrop()
            }
            mp.setOnPreparedListener { it.start() }
            mp.prepareAsync()
            player = mp
        } catch (e: Exception) {
            mp.release()
        }
    }

    private fun releasePlayer() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        surface?.release()
        surface = null
    }

    /** Fill the screen and crop the overflow, so the face is not stretched. */
    private fun fitCenterCrop() {
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (videoW == 0 || videoH == 0 || vw == 0f || vh == 0f) return
        val scale = maxOf(vw / videoW, vh / videoH)
        val dw = videoW * scale
        val dh = videoH * scale
        val m = Matrix()
        m.setScale(dw / vw, dh / vh)
        m.postTranslate((vw - dw) / 2f, (vh - dh) / 2f)
        setTransform(m)
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        tex = s
        if (Prefs.getHoloOn(context)) startPlayer()
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {
        fitCenterCrop()
    }

    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
        releasePlayer()
        tex = null
        return true
    }

    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
}
