package com.novaiptv.player.playback

import android.media.audiofx.DynamicsProcessing
import android.os.Build

/**
 * Night mode: compresses the sound (quiet dialogue louder, explosions quieter) with Android's DynamicsProcessing
 * (Android 9+) on the player's audio session. Not available while casting (the TV plays the sound).
 */
class NightMode {
    private var effect: Any? = null
    private var session = 0
    var enabled = false
        private set

    val supported: Boolean get() = Build.VERSION.SDK_INT >= 28

    fun set(on: Boolean, audioSessionId: Int) {
        enabled = on
        apply(audioSessionId)
    }

    /** (Re)attaches to the current audio session; called when the session changes. */
    fun apply(audioSessionId: Int) {
        release()
        if (!enabled || !supported || audioSessionId <= 0 || Build.VERSION.SDK_INT < 28) return
        runCatching {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2,
                false, 0, true, 1, false, 0, true,
            ).build()
            val dp = DynamicsProcessing(0, audioSessionId, config)
            val band = DynamicsProcessing.MbcBand(true, 20_000f, 5f, 200f, 4f, -32f, 8f, -90f, 1f, 0f, 9f)
            for (ch in 0 until 2) {
                dp.setMbcBandAllChannelsTo(0, band)
                dp.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -3f, 0f))
            }
            dp.enabled = true
            effect = dp
            session = audioSessionId
        }
    }

    fun release() {
        if (Build.VERSION.SDK_INT >= 28) (effect as? DynamicsProcessing)?.let { runCatching { it.release() } }
        effect = null
    }
}
