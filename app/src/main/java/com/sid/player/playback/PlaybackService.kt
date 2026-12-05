package com.sid.player.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.sid.player.MainActivity

/**
 * Owns the audio ExoPlayer and its MediaSession. Media3 posts the notification with
 * play/pause/next/previous controls and keeps playback alive in the background.
 * The audio effects live here so they follow the real audio session.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    val effects = AudioEffectsController()

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                effects.attach(audioSessionId)
                instance = this@PlaybackService
                SessionBus.notifySessionChanged()
            }
        })
        effects.attach(player.audioSessionId)

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setSessionActivity(open).build()
        instance = this
        SessionBus.notifySessionChanged()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        effects.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile var instance: PlaybackService? = null
            private set
    }
}

/** Tiny hook so the UI can re-read effect capabilities after the audio session changes. */
object SessionBus {
    @Volatile var version: Int = 0
        private set
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    fun notifySessionChanged() { version++; listeners.forEach { it() } }
    fun listen(l: () -> Unit) { listeners.add(l) }
    fun unlisten(l: () -> Unit) { listeners.remove(l) }
}
