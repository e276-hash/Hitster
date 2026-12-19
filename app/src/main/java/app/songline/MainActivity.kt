package app.songline

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.songline.data.settings.AppSettings
import app.songline.data.spotify.AuthOutcome
import app.songline.theme.SongBackground
import app.songline.theme.SonglineTheme
import app.songline.theme.ThemePresets
import app.songline.ui.nav.AppNav
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private val container get() = (application as SonglineApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val spec by container.themeRepo.active.collectAsStateWithLifecycle(initialValue = ThemePresets.ORIGINAL)
            val settings by container.settingsRepo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            SonglineTheme(spec, settings.animations) {
                SongBackground {
                    AppNav(globalAnimations = settings.animations)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** Spotify OAuth redirect: songline://callback?code=…&state=… */
    private fun handleIntent(i: Intent?) {
        val data = i?.data ?: return
        if (data.scheme != "songline" || data.host != "callback") return
        lifecycleScope.launch {
            when (val r = container.spotifyAuth.handleRedirect(data)) {
                AuthOutcome.Success -> Toast.makeText(this@MainActivity, R.string.spotify_connected, Toast.LENGTH_LONG).show()
                is AuthOutcome.Failed -> Toast.makeText(this@MainActivity, getString(R.string.spotify_connect_failed, r.message), Toast.LENGTH_LONG).show()
            }
        }
    }
}
