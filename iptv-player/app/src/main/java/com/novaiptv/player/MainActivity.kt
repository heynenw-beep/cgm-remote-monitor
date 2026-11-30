package com.novaiptv.player

import com.novaiptv.player.i18n.tr

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.novaiptv.player.ui.AppViewModel
import com.novaiptv.player.ui.Route
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.novaiptv.player.ui.components.LoadingPanel
import com.novaiptv.player.ui.screens.CastCompatDialog
import com.novaiptv.player.ui.screens.ChannelsScreen
import com.novaiptv.player.ui.screens.RecordDialog
import com.novaiptv.player.ui.screens.RecordingsScreen
import com.novaiptv.player.ui.screens.ReplayScreen
import com.novaiptv.player.ui.screens.LocalVoiceSearch
import com.novaiptv.player.ui.screens.MoviesScreen
import com.novaiptv.player.ui.screens.SeriesScreen
import com.novaiptv.player.ui.screens.HomeScreen
import com.novaiptv.player.ui.screens.PlayerScreen
import com.novaiptv.player.ui.screens.SettingsScreen
import com.novaiptv.player.ui.theme.NovaTheme

/** AppCompatActivity (a FragmentActivity) is required for the Cast device chooser dialog. */
class MainActivity : AppCompatActivity() {

    private val vm: AppViewModel by viewModels()
    private var voiceCallback: ((String) -> Unit)? = null

    private val voiceSearch = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) voiceCallback?.invoke(text)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        handleIntent(intent)
        if (Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            vm.pipLauncher = ::enterPip
        }
        setContent {
            NovaTheme {
                BackHandler { if (!vm.back()) finish() }
                CompositionLocalProvider(
                    LocalVoiceSearch provides ::startVoiceSearch,
                    // Arabic: mirrored, right-to-left layout.
                    androidx.compose.ui.platform.LocalLayoutDirection provides
                        if (com.novaiptv.player.i18n.I18n.isRtl) androidx.compose.ui.unit.LayoutDirection.Rtl
                        else androidx.compose.ui.unit.LayoutDirection.Ltr,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        AnimatedContent(vm.route, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "route") { route ->
                            when (route) {
                                Route.Home -> HomeScreen(vm)
                                is Route.Channels -> ChannelsScreen(vm, route)
                                Route.Movies -> MoviesScreen(vm)
                                Route.Series -> SeriesScreen(vm)
                                Route.Player -> PlayerScreen(vm)
                                Route.Settings -> SettingsScreen(vm)
                                Route.Recordings -> RecordingsScreen(vm)
                                is Route.Replay -> ReplayScreen(vm, route)
                                Route.Multiview -> com.novaiptv.player.ui.screens.MultiviewScreen(vm)
                                Route.Profiles -> com.novaiptv.player.ui.screens.ProfilesScreen(vm)
                                Route.Loading -> androidx.compose.foundation.layout.Box(
                                    Modifier.fillMaxSize().background(com.novaiptv.player.ui.theme.Nova.Background),
                                    contentAlignment = Alignment.Center,
                                ) { com.novaiptv.player.ui.components.BrandLogo(height = 96.dp) }
                                Route.ManageProfiles -> com.novaiptv.player.ui.screens.ManageProfilesScreen(vm)
                            }
                        }
                        // Loading / caching gauges, on every screen except the full-screen player.
                        val tasks by vm.tasks.collectAsState()
                        vm.disabledFeatures.collectAsState().value
                        if (vm.route != Route.Player && vm.route != Route.Profiles && vm.route != Route.ManageProfiles && vm.on(com.novaiptv.player.data.Feature.LOADING_PANEL)) {
                            LoadingPanel(tasks, Modifier.align(Alignment.BottomEnd).padding(24.dp))
                        }
                        CastCompatDialog(vm)
                        RecordDialog(vm)
                        com.novaiptv.player.ui.screens.ProgrammeDialog(vm)
                        com.novaiptv.player.ui.screens.TimeUpDialog(vm)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Picture-in-picture (bonus feature): leaving the app while a video plays keeps it in a small window. */
    private fun canPip(): Boolean =
        Build.VERSION.SDK_INT >= 26 && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            vm.route == Route.Player && vm.on(com.novaiptv.player.data.Feature.PIP) && !vm.playback.casting.value &&
            vm.playback.nowPlaying.value?.type != com.novaiptv.player.data.ContentType.RADIO

    private fun enterPip() {
        if (!canPip() || Build.VERSION.SDK_INT < 26) return
        runCatching {
            enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(android.util.Rational(16, 9)).build())
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (vm.playback.player.value.isPlaying) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        vm.inPip.value = isInPictureInPictureMode
    }

    override fun onDestroy() {
        vm.pipLauncher = null
        super.onDestroy()
    }

    override fun onStop() {
        super.onStop()
        vm.playback.onBackground()
    }

    /** "Open with IPTV Unlocked" on an .m3u file adds it as a playlist. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == com.novaiptv.player.remind.SeriesAlerts.ACTION_OPEN) {
            intent.getStringExtra(com.novaiptv.player.remind.SeriesAlerts.EXTRA_SHOW)?.let { vm.openShowByName(it) }
            return
        }
        if (intent?.action == com.novaiptv.player.remind.Reminders.ACTION_OPEN) {
            intent.getStringExtra(com.novaiptv.player.remind.Reminders.EXTRA_CHANNEL)?.let { vm.playByKey(it) }
            return
        }
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { vm.addPlaylist("", it.toString()) }
        }
    }

    private fun startVoiceSearch(onResult: (String) -> Unit) {
        voiceCallback = onResult
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, tr("Say a channel name"))
        try {
            voiceSearch.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, tr("Voice search is not available on this device"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
