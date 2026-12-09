package com.zon.drive

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import kotlinx.coroutines.flow.MutableStateFlow

/** خدمة فاضية. وجودها بس يعطينا صلاحية نشوف اللي يشتغل في التطبيقات الثانية. */
class ZonNotificationListener : NotificationListenerService()

data class NowPlaying(val title: String, val artist: String, val playing: Boolean, val art: Bitmap?)

object Media {
    val now = MutableStateFlow<NowPlaying?>(null)
    val hasAccess = MutableStateFlow(false)
    private var controller: MediaController? = null
    private var listening = false

    private val cb = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() { attach(null) }
    }

    fun start(c: Context) {
        val msm = c.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val cn = ComponentName(c, ZonNotificationListener::class.java)
        try {
            val sessions = msm.getActiveSessions(cn)
            hasAccess.value = true
            attach(sessions.firstOrNull())
            if (!listening) {
                msm.addOnActiveSessionsChangedListener({ list -> attach(list?.firstOrNull()) }, cn)
                listening = true
            }
        } catch (e: SecurityException) {
            hasAccess.value = false
        }
    }

    private fun attach(c: MediaController?) {
        if (c?.sessionToken == controller?.sessionToken && c != null) { publish(); return }
        controller?.unregisterCallback(cb)
        controller = c
        c?.registerCallback(cb, Handler(Looper.getMainLooper()))
        publish()
    }

    private fun publish() {
        val c = controller ?: run { now.value = null; return }
        val m = c.metadata
        now.value = NowPlaying(
            title = m?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: m?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            playing = c.playbackState?.state == PlaybackState.STATE_PLAYING,
            art = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART),
        )
    }

    fun toggle(ctx: Context) {
        val c = controller
        if (c == null) { key(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); return }
        if (now.value?.playing == true) c.transportControls.pause() else c.transportControls.play()
    }
    fun next(ctx: Context) = controller?.transportControls?.skipToNext() ?: key(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
    fun prev(ctx: Context) = controller?.transportControls?.skipToPrevious() ?: key(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    private fun key(ctx: Context, code: Int) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}

/**
 * وقت الأذان: نطلب من النظام يخفض صوت الأغاني (ducking) لمدة دقيقتين، وبعدها يرجع الصوت.
 * ما نوقف الموسيقى، نخفضها بس.
 */
object AdhanDuck {
    private var req: AudioFocusRequest? = null
    private val legacy = AudioManager.OnAudioFocusChangeListener { }
    private val handler = Handler(Looper.getMainLooper())

    fun duck(ctx: Context, millis: Long = 120_000L) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 26) {
            val r = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .build()
            req = r
            am.requestAudioFocus(r)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(legacy, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
        handler.postDelayed({ release(ctx) }, millis)
    }

    fun release(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= 26) req?.let { am.abandonAudioFocusRequest(it) }
        else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(legacy)
        }
        req = null
    }
}
