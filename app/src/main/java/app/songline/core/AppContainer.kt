package app.songline.core

import android.app.Application
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.room.Room
import app.songline.data.cards.CardLayoutStore
import app.songline.data.cards.CardRepository
import app.songline.data.db.AppDatabase
import app.songline.data.hitster.GamesetRepository
import app.songline.data.settings.SettingsRepository
import app.songline.data.spotify.SpotifyApi
import app.songline.data.spotify.SpotifyAuth
import app.songline.data.spotify.SpotifyPlayback
import app.songline.data.spotify.TokenStore
import app.songline.data.spotify.TrackRepository
import app.songline.game.CardResolver
import app.songline.theme.ThemeRepository
import app.songline.util.SoundFx
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Hand-wired dependency container (no DI framework to keep the build simple and fast). */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    val db: AppDatabase = Room.databaseBuilder(app, AppDatabase::class.java, "songline.db").build()

    val settingsRepo = SettingsRepository(app)
    val themeRepo = ThemeRepository(settingsRepo, db.themeDao(), json)

    val tokenStore = TokenStore(app)
    val spotifyAuth = SpotifyAuth(http, settingsRepo, tokenStore)
    val spotifyApi = SpotifyApi(http, spotifyAuth)
    val playback = SpotifyPlayback(app, spotifyApi)
    val trackRepo = TrackRepository(db.trackCacheDao(), spotifyApi)

    val gamesets = GamesetRepository(app, http, json)
    val cardRepo = CardRepository(db.cardSetDao(), db.cardDao())
    val cardLayouts = CardLayoutStore(settingsRepo, json)
    val resolver = CardResolver(gamesets, cardRepo, trackRepo, settingsRepo)
    val backup = BackupManager(db, settingsRepo, themeRepo, cardLayouts, json)

    val sound = SoundFx()

    @Volatile
    var vibrateEnabled: Boolean = true

    init {
        scope.launch {
            settingsRepo.settings.collect {
                sound.enabled = it.soundFx
                vibrateEnabled = it.vibrateOnScan
            }
        }
    }

    fun vibrate(ms: Long = 40L) {
        if (!vibrateEnabled) return
        try {
            val v = app.getSystemService(Vibrator::class.java) ?: return
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            else @Suppress("DEPRECATION") v.vibrate(ms)
        } catch (_: Exception) {
        }
    }
}
