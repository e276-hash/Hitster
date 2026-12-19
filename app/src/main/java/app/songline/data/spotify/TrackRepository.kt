package app.songline.data.spotify

import app.songline.data.db.TrackCacheDao
import app.songline.data.db.TrackCacheEntity

class TrackRepository(
    private val dao: TrackCacheDao,
    private val api: SpotifyApi,
) {
    private fun TrackCacheEntity.toInfo() = TrackInfo(
        id = spotifyId, title = title, artist = artist,
        year = yearOverride ?: albumYear, coverUrl = coverUrl, durationMs = durationMs,
    )

    suspend fun get(spotifyId: String): ApiResult<TrackInfo> {
        dao.get(spotifyId)?.let { return ApiResult.Ok(it.toInfo()) }
        return when (val r = api.getTrack(spotifyId)) {
            is ApiResult.Ok -> {
                val t = r.value
                dao.upsert(
                    TrackCacheEntity(
                        spotifyId = spotifyId, title = t.title, artist = t.artist, albumYear = t.year,
                        coverUrl = t.coverUrl, durationMs = t.durationMs, yearOverride = null,
                        fetchedAt = System.currentTimeMillis(),
                    ),
                )
                r
            }
            else -> r
        }
    }

    suspend fun setYearOverride(spotifyId: String, year: Int) = dao.setOverride(spotifyId, year)
}
