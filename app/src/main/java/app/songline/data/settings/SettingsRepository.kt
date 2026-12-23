package app.songline.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

private val Context.songlineDataStore: DataStore<Preferences> by preferencesDataStore(name = "songline_settings")

@Serializable
enum class PlaybackMode { FULL, PREVIEW }

@Serializable
enum class GameMode { CLASSIC, SPRINT, EXPERT }

@Serializable
data class AppSettings(
    val playbackMode: PlaybackMode = PlaybackMode.FULL,
    val previewSeconds: Int = 20,
    val flipPhone: Boolean = false,
    /** "de", "en" or "" (system) */
    val language: String = "de",
    val animations: Boolean = true,
    val soundFx: Boolean = true,
    val vibrateOnScan: Boolean = true,
    val torchDefault: Boolean = false,
    val targetCards: Int = 10,
    val tokensEnabled: Boolean = true,
    val startTokens: Int = 2,
    val gameMode: GameMode = GameMode.CLASSIC,
    /** Spotify Developer "Client ID" of the user's own app (PKCE, no secret needed). */
    val spotifyClientId: String = "",
    /** Preferred edition (SKU) for original cards; empty = automatic. */
    val originalEditionSku: String = "",
    /** Skip songs that already exist in any card set when importing / adding cards. */
    val skipDuplicates: Boolean = true,
)

class SettingsRepository(private val context: Context) {
    private object K {
        val PLAYBACK = stringPreferencesKey("playback_mode")
        val PREVIEW_SEC = intPreferencesKey("preview_seconds")
        val FLIP = booleanPreferencesKey("flip_phone")
        val LANG = stringPreferencesKey("language")
        val ANIM = booleanPreferencesKey("animations")
        val SFX = booleanPreferencesKey("sound_fx")
        val VIBRATE = booleanPreferencesKey("vibrate_on_scan")
        val TORCH = booleanPreferencesKey("torch_default")
        val TARGET = intPreferencesKey("target_cards")
        val TOKENS = booleanPreferencesKey("tokens_enabled")
        val START_TOKENS = intPreferencesKey("start_tokens")
        val MODE = stringPreferencesKey("game_mode")
        val CLIENT_ID = stringPreferencesKey("spotify_client_id")
        val EDITION = stringPreferencesKey("original_edition_sku")
        val SKIP_DUP = booleanPreferencesKey("skip_duplicates")
        val ACTIVE_THEME = stringPreferencesKey("active_theme_json")
        val CARD_LAYOUT = stringPreferencesKey("card_layout_json")
    }

    private val d = AppSettings()

    private fun read(p: Preferences) = AppSettings(
        playbackMode = p[K.PLAYBACK]?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() } ?: d.playbackMode,
        previewSeconds = p[K.PREVIEW_SEC] ?: d.previewSeconds,
        flipPhone = p[K.FLIP] ?: d.flipPhone,
        language = p[K.LANG] ?: d.language,
        animations = p[K.ANIM] ?: d.animations,
        soundFx = p[K.SFX] ?: d.soundFx,
        vibrateOnScan = p[K.VIBRATE] ?: d.vibrateOnScan,
        torchDefault = p[K.TORCH] ?: d.torchDefault,
        targetCards = p[K.TARGET] ?: d.targetCards,
        tokensEnabled = p[K.TOKENS] ?: d.tokensEnabled,
        startTokens = p[K.START_TOKENS] ?: d.startTokens,
        gameMode = p[K.MODE]?.let { runCatching { GameMode.valueOf(it) }.getOrNull() } ?: d.gameMode,
        spotifyClientId = p[K.CLIENT_ID] ?: d.spotifyClientId,
        originalEditionSku = p[K.EDITION] ?: d.originalEditionSku,
        skipDuplicates = p[K.SKIP_DUP] ?: d.skipDuplicates,
    )

    private fun write(p: MutablePreferences, s: AppSettings) {
        p[K.PLAYBACK] = s.playbackMode.name
        p[K.PREVIEW_SEC] = s.previewSeconds
        p[K.FLIP] = s.flipPhone
        p[K.LANG] = s.language
        p[K.ANIM] = s.animations
        p[K.SFX] = s.soundFx
        p[K.VIBRATE] = s.vibrateOnScan
        p[K.TORCH] = s.torchDefault
        p[K.TARGET] = s.targetCards
        p[K.TOKENS] = s.tokensEnabled
        p[K.START_TOKENS] = s.startTokens
        p[K.MODE] = s.gameMode.name
        p[K.CLIENT_ID] = s.spotifyClientId
        p[K.EDITION] = s.originalEditionSku
        p[K.SKIP_DUP] = s.skipDuplicates
    }

    val settings: Flow<AppSettings> = context.songlineDataStore.data.map { read(it) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.songlineDataStore.edit { p -> write(p, transform(read(p))) }
    }

    val activeThemeJson: Flow<String?> = context.songlineDataStore.data.map { it[K.ACTIVE_THEME] }

    val cardLayoutJson: Flow<String?> = context.songlineDataStore.data.map { it[K.CARD_LAYOUT] }

    suspend fun setCardLayoutJson(json: String) {
        context.songlineDataStore.edit { it[K.CARD_LAYOUT] = json }
    }

    suspend fun setActiveThemeJson(json: String) {
        context.songlineDataStore.edit { it[K.ACTIVE_THEME] = json }
    }
}
