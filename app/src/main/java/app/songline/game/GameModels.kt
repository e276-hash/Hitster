package app.songline.game

import app.songline.data.settings.GameMode

enum class CardSource { ORIGINAL, CUSTOM }

data class SongCard(
    /** Unique per physical card, used to avoid scanning the same card twice. */
    val key: String,
    val source: CardSource,
    val title: String,
    val artist: String,
    val year: Int,
    val coverUrl: String,
    val spotifyId: String,
    val durationMs: Long = 0L,
    /** Edition label (original cards) or set name (custom cards). */
    val origin: String = "",
    /** Custom card id (for year corrections), null for original cards. */
    val customId: String? = null,
)

data class Player(
    val id: Int,
    val name: String,
    val timeline: List<SongCard>,
    val tokens: Int,
)

data class GameConfig(
    val playerNames: List<String>,
    val mode: GameMode,
    val targetCards: Int,
    val tokensEnabled: Boolean,
    val startTokens: Int,
    /** Custom sets used for "draw a random card" (digital draw). Empty = disabled. */
    val setIds: Set<String>,
)

enum class Phase { SCAN, PLACE, REVEAL, FINISHED }

enum class FailReason { UNKNOWN_QR, CARD_NOT_FOUND, NEEDS_SPOTIFY_LOGIN, NEEDS_CLIENT_ID, NETWORK, RATE_LIMITED, DB_UNAVAILABLE, DUPLICATE, NO_CARDS_LEFT, EDITION_REQUIRED }

enum class PlaybackIssue { PREMIUM_REQUIRED, NO_DEVICE, NOT_LOGGED_IN, NO_TRACK, OTHER }

data class GameUiState(
    val active: Boolean = false,
    val config: GameConfig? = null,
    val players: List<Player> = emptyList(),
    val currentIndex: Int = 0,
    /** True while every player gets his start card. */
    val startPhase: Boolean = true,
    val phase: Phase = Phase.SCAN,
    val current: SongCard? = null,
    val slot: Int? = null,
    val yearGuess: String = "",
    val forcedCorrect: Boolean = false,
    val bonusAwarded: Boolean = false,
    val buying: Boolean = false,
    val loading: Boolean = false,
    val error: FailReason? = null,
    val errorDetail: String? = null,
    val usedKeys: Set<String> = emptySet(),
    /** Spotify ids of songs already played (the same song may exist on cards of different sets). */
    val usedSongs: Set<String> = emptySet(),
    val playing: Boolean = false,
    val playbackIssue: PlaybackIssue? = null,
    val winnerId: Int? = null,
) {
    val player: Player? get() = players.getOrNull(currentIndex)
    val target: Int get() = config?.targetCards ?: 10
    val isExpert: Boolean get() = config?.mode == GameMode.EXPERT

    /** Result of the current turn (placement-based; start / bought cards are always correct). */
    val placementCorrect: Boolean
        get() {
            val c = current ?: return false
            if (forcedCorrect) return true
            val s = slot ?: return false
            return GameRules.isPlacementCorrect(player?.timeline.orEmpty(), s, c.year)
        }

    val exactYear: Boolean
        get() {
            val c = current ?: return false
            return yearGuess.trim().toIntOrNull() == c.year
        }
}

object GameRules {
    /** A card may be placed between two cards if prev.year <= year <= next.year (equal years go either side). */
    fun isPlacementCorrect(timeline: List<SongCard>, slot: Int, year: Int): Boolean {
        val prev = timeline.getOrNull(slot - 1)?.year
        val next = timeline.getOrNull(slot)?.year
        return (prev == null || prev <= year) && (next == null || year <= next)
    }

    fun sortedInsertIndex(timeline: List<SongCard>, year: Int): Int {
        val i = timeline.indexOfFirst { it.year > year }
        return if (i == -1) timeline.size else i
    }
}
