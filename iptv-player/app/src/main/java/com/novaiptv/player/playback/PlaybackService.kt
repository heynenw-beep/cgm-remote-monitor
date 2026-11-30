package com.novaiptv.player.playback

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.novaiptv.player.NovaApp

/**
 * Exposes the player to the system (Media3): remote / headset media keys, Google Assistant,
 * the Android TV "now playing" card and a notification, and keeps **radio** playing when the app
 * is in the background. Video is paused by the activity when it goes to the background.
 */
class PlaybackService : MediaSessionService() {

    private val playback get() = (application as NovaApp).playback

    override fun onCreate() {
        super.onCreate()
        addSession(playback.session)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = playback.session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // App swiped away: stop unless audio is still playing.
        if (!playback.session.player.isPlaying) stopSelf()
    }
}
