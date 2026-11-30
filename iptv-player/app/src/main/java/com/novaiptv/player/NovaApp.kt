package com.novaiptv.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.novaiptv.player.data.EpgRepository
import com.novaiptv.player.data.Http
import com.novaiptv.player.data.LogoDirectory
import com.novaiptv.player.data.Net
import com.novaiptv.player.data.PlaylistRepository
import com.novaiptv.player.playback.PlaybackManager

class NovaApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.novaiptv.player.data.CrashLog.install(this)
        com.novaiptv.player.i18n.I18n.load(this)
    }

    val repository by lazy { PlaylistRepository(this) }
    val playback by lazy { PlaybackManager(this) }
    val logos by lazy { LogoDirectory(this) }
    val epg by lazy { EpgRepository(this) }
    val recordings by lazy { com.novaiptv.player.record.RecordingManager(this) }
    val reminders by lazy { com.novaiptv.player.remind.Reminders(this) }

    /**
     * Channel logos and posters are kept in a 512 MB disk cache and cache headers are ignored,
     * so once downloaded they show instantly and keep working offline.
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        // Same network stack (and DNS choice) as the rest of the app.
        .callFactory {
            okhttp3.Call.Factory { request ->
                Net.client.newCall(request.newBuilder().header("User-Agent", Http.USER_AGENT).build())
            }
        }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.2).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(512L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .components { add(SvgDecoder.Factory()) }
        .crossfade(true)
        .build()
}
