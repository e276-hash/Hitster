package app.songline.game

import app.songline.data.cards.CardRepository
import app.songline.data.cards.QrCodes
import app.songline.data.cards.QrPayload
import app.songline.data.db.CustomCardEntity
import app.songline.data.hitster.GamesetRepository
import app.songline.data.hitster.Lookup
import app.songline.data.settings.SettingsRepository
import app.songline.data.spotify.ApiResult
import app.songline.data.spotify.TrackRepository
import kotlinx.coroutines.flow.first

sealed interface Resolution {
    data class Ok(val card: SongCard) : Resolution
    data class Fail(val reason: FailReason, val detail: String? = null) : Resolution
}

/** Turns scanned QR codes (original HITSTER cards or own cards) into playable [SongCard]s. */
class CardResolver(
    private val gamesets: GamesetRepository,
    private val cards: CardRepository,
    private val tracks: TrackRepository,
    private val settings: SettingsRepository,
) {
    suspend fun resolve(raw: String): Resolution = when (val p = QrCodes.parse(raw)) {
        is QrPayload.Custom -> resolveCustom(p.id)
        is QrPayload.Original -> resolveOriginal(p.number, p.sku, p.lang)
        QrPayload.Unknown -> Resolution.Fail(FailReason.UNKNOWN_QR)
    }

    suspend fun resolveCustom(id: String): Resolution {
        val c = cards.getCard(id) ?: return Resolution.Fail(FailReason.CARD_NOT_FOUND)
        return Resolution.Ok(c.toSongCard())
    }

    fun CustomCardEntity.toSongCard() = SongCard(
        key = "C:$id", source = CardSource.CUSTOM, title = title, artist = artist, year = year,
        coverUrl = coverUrl, spotifyId = spotifyId, origin = "", customId = id,
    )

    /** Used for the digital draw. */
    fun fromEntity(c: CustomCardEntity): SongCard = c.toSongCard()

    suspend fun resolveOriginal(number: Int, sku: String? = null, lang: String? = null): Resolution {
        gamesets.ensureLoaded()
        if (gamesets.editions.isEmpty()) return Resolution.Fail(FailReason.DB_UNAVAILABLE, gamesets.status.value.error)
        val preferred = settings.settings.first().originalEditionSku
        val hit = when (val l = gamesets.lookup(number, sku, lang, preferred)) {
            is Lookup.Hit -> l.hit
            is Lookup.Ambiguous -> return Resolution.Fail(FailReason.EDITION_REQUIRED, number.toString())
            Lookup.NotFound -> return Resolution.Fail(FailReason.CARD_NOT_FOUND, number.toString())
        }
        return when (val r = tracks.get(hit.spotifyId)) {
            is ApiResult.Ok -> {
                val t = r.value
                Resolution.Ok(
                    SongCard(
                        key = "O:${hit.edition.sku}:$number", source = CardSource.ORIGINAL,
                        title = t.title, artist = t.artist, year = t.year, coverUrl = t.coverUrl,
                        spotifyId = hit.spotifyId, durationMs = t.durationMs, origin = hit.edition.label,
                    ),
                )
            }
            ApiResult.NotLoggedIn -> Resolution.Fail(FailReason.NEEDS_SPOTIFY_LOGIN)
            ApiResult.NoClientId -> Resolution.Fail(FailReason.NEEDS_CLIENT_ID)
            ApiResult.RateLimited -> Resolution.Fail(FailReason.RATE_LIMITED)
            is ApiResult.Failure -> Resolution.Fail(FailReason.NETWORK, r.message)
            else -> Resolution.Fail(FailReason.NETWORK)
        }
    }
}
