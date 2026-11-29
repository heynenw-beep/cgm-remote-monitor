package com.novaiptv.player

import android.content.ActivityNotFoundException
import android.content.Intent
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
import com.novaiptv.player.ui.screens.ChannelsScreen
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
        setContent {
            NovaTheme {
                BackHandler { if (!vm.back()) finish() }
                CompositionLocalProvider(LocalVoiceSearch provides ::startVoiceSearch) {
                    AnimatedContent(vm.route, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "route") { route ->
                        when (route) {
                            Route.Home -> HomeScreen(vm)
                            is Route.Channels -> ChannelsScreen(vm, route)
                            Route.Movies -> MoviesScreen(vm)
                            Route.Series -> SeriesScreen(vm)
                            Route.Player -> PlayerScreen(vm)
                            Route.Settings -> SettingsScreen(vm)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        vm.playback.onBackground()
    }

    /** "Open with Nova IPTV" on an .m3u file adds it as a playlist. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { vm.addPlaylist("", it.toString()) }
        }
    }

    private fun startVoiceSearch(onResult: (String) -> Unit) {
        voiceCallback = onResult
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a channel name")
        try {
            voiceSearch.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Voice search is not available on this device", Toast.LENGTH_SHORT).show()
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
