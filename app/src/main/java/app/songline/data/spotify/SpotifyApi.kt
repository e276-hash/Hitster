package app.songline.data.spotify

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class TrackInfo(
    val id: String,
    val title: String,
    val artist: String,
    /** Effective year (manual override if present, otherwise album release year). */
    val year: Int,
    val coverUrl: String,
    val durationMs: Long,
)

data class SpotifyProfile(val displayName: String, val product: String) {
    val isPremium: Boolean get() = product.equals("premium", ignoreCase = true)
}

data class SpotifyDevice(val id: String?, val name: String, val type: String, val active: Boolean)

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    object NotLoggedIn : ApiResult<Nothing>
    object NoClientId : ApiResult<Nothing>
    object PremiumRequired : ApiResult<Nothing>
    object NoDevice : ApiResult<Nothing>
    object RateLimited : ApiResult<Nothing>
    data class Failure(val code: Int, val message: String) : ApiResult<Nothing>
}

private data class PlaylistPage(val tracks: List<TrackInfo>, val count: Int, val hasNext: Boolean)

class SpotifyApi(
    private val http: OkHttpClient,
    private val auth: SpotifyAuth,
) {
    private suspend fun <T> call(
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        body: String? = null,
        parse: (String) -> T,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        val token = when (val t = auth.accessToken()) {
            is TokenResult.Ok -> t.token
            TokenResult.NotLoggedIn -> return@withContext ApiResult.NotLoggedIn
            TokenResult.NoClientId -> return@withContext ApiResult.NoClientId
            is TokenResult.Error -> return@withContext ApiResult.Failure(0, t.message)
        }
        val urlBuilder = HttpUrl.Builder().scheme("https").host("api.spotify.com").addPathSegments("v1/$path")
        query.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val needsBody = method == "PUT" || method == "POST"
        val rb: RequestBody? = when {
            body != null -> body.toRequestBody("application/json".toMediaType())
            needsBody -> ByteArray(0).toRequestBody(null)
            else -> null
        }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .header("Authorization", "Bearer $token")
            .method(method, rb)
            .build()
        try {
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                when {
                    resp.isSuccessful -> ApiResult.Ok(parse(text))
                    resp.code == 401 -> ApiResult.NotLoggedIn
                    resp.code == 403 && text.contains("PREMIUM", ignoreCase = true) -> ApiResult.PremiumRequired
                    resp.code == 404 && path.startsWith("me/player") -> ApiResult.NoDevice
                    resp.code == 429 -> ApiResult.RateLimited
                    else -> ApiResult.Failure(resp.code, errorMessage(text, resp.code))
                }
            }
        } catch (e: IOException) {
            ApiResult.Failure(-1, e.message ?: "network")
        } catch (e: Exception) {
            ApiResult.Failure(-2, e.message ?: "error")
        }
    }

    private fun errorMessage(text: String, code: Int): String =
        runCatching { JSONObject(text).getJSONObject("error").optString("message") }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: "HTTP $code"

    private fun parseTrack(j: JSONObject): TrackInfo {
        val artists = j.optJSONArray("artists") ?: JSONArray()
        val names = (0 until artists.length()).map { artists.getJSONObject(it).optString("name") }
        val album = j.optJSONObject("album")
        val images = album?.optJSONArray("images")
        val cover = when {
            images == null || images.length() == 0 -> ""
            images.length() > 1 -> images.getJSONObject(1).optString("url")
            else -> images.getJSONObject(0).optString("url")
        }
        val date = album?.optString("release_date").orEmpty()
        val year = date.take(4).toIntOrNull() ?: 0
        return TrackInfo(
            id = j.optString("id"),
            title = j.optString("name"),
            artist = names.joinToString(", "),
            year = year,
            coverUrl = cover,
            durationMs = j.optLong("duration_ms", 0L),
        )
    }

    suspend fun getTrack(id: String): ApiResult<TrackInfo> =
        call("GET", "tracks/$id") { parseTrack(JSONObject(it)) }

    suspend fun searchTracks(q: String): ApiResult<List<TrackInfo>> =
        call("GET", "search", mapOf("q" to q, "type" to "track", "limit" to "10")) { text ->
            val items = JSONObject(text).getJSONObject("tracks").getJSONArray("items")
            (0 until items.length()).mapNotNull { i ->
                items.optJSONObject(i)?.let { parseTrack(it) }
            }
        }

    suspend fun playlistName(id: String): ApiResult<String> =
        call("GET", "playlists/$id", mapOf("fields" to "name")) { JSONObject(it).optString("name") }

    /**
     * All tracks of a playlist (Spotify's current endpoint is /playlists/{id}/items).
     * Episodes, local files and unavailable entries are skipped. Stops after [max] tracks.
     */
    suspend fun playlistTracks(id: String, max: Int = 500): ApiResult<List<TrackInfo>> {
        val out = ArrayList<TrackInfo>()
        var offset = 0
        while (offset < 3000) {
            val page = call("GET", "playlists/$id/items", mapOf("limit" to "50", "offset" to offset.toString())) { text ->
                val j = JSONObject(text)
                val arr = j.optJSONArray("items") ?: JSONArray()
                val tracks = (0 until arr.length()).mapNotNull { i ->
                    val entry = arr.optJSONObject(i) ?: return@mapNotNull null
                    val t = entry.optJSONObject("item") ?: entry.optJSONObject("track") ?: return@mapNotNull null
                    if (t.optBoolean("is_local")) return@mapNotNull null
                    if (t.optString("type", "track") != "track") return@mapNotNull null
                    if (t.optString("id").isBlank()) return@mapNotNull null
                    parseTrack(t)
                }
                PlaylistPage(tracks, arr.length(), !j.isNull("next"))
            }
            when (page) {
                is ApiResult.Ok -> {
                    out.addAll(page.value.tracks)
                    if (!page.value.hasNext || page.value.count == 0 || out.size >= max) break
                    offset += page.value.count
                }
                else -> {
                    if (out.isNotEmpty()) break
                    @Suppress("UNCHECKED_CAST")
                    return page as ApiResult<List<TrackInfo>>
                }
            }
        }
        return ApiResult.Ok(out.take(max))
    }

    suspend fun profile(): ApiResult<SpotifyProfile> =
        call("GET", "me") { text ->
            val j = JSONObject(text)
            SpotifyProfile(j.optString("display_name"), j.optString("product"))
        }

    suspend fun devices(): ApiResult<List<SpotifyDevice>> =
        call("GET", "me/player/devices") { text ->
            val arr = JSONObject(text).optJSONArray("devices") ?: JSONArray()
            (0 until arr.length()).map {
                val d = arr.getJSONObject(it)
                SpotifyDevice(
                    id = d.optString("id").takeIf { s -> s.isNotBlank() },
                    name = d.optString("name"),
                    type = d.optString("type"),
                    active = d.optBoolean("is_active"),
                )
            }
        }

    suspend fun play(trackId: String, positionMs: Long, deviceId: String? = null): ApiResult<Unit> {
        val body = JSONObject()
            .put("uris", JSONArray().put("spotify:track:$trackId"))
            .put("position_ms", positionMs)
            .toString()
        val q = if (deviceId != null) mapOf("device_id" to deviceId) else emptyMap()
        return call("PUT", "me/player/play", q, body) { }
    }

    suspend fun resume(): ApiResult<Unit> = call("PUT", "me/player/play") { }

    suspend fun pause(): ApiResult<Unit> = call("PUT", "me/player/pause") { }
}

/** Playback orchestration on top of the Web API plus "open in Spotify app" fallbacks. */
class SpotifyPlayback(
    private val context: Context,
    private val api: SpotifyApi,
) {
    suspend fun playTrack(trackId: String, positionMs: Long): ApiResult<Unit> {
        val first = api.play(trackId, positionMs)
        if (first is ApiResult.NoDevice) {
            val devices = api.devices()
            if (devices is ApiResult.Ok && devices.value.isNotEmpty()) {
                val d = devices.value.firstOrNull { it.type.equals("Smartphone", true) && it.id != null }
                    ?: devices.value.firstOrNull { it.id != null }
                if (d != null) return api.play(trackId, positionMs, d.id)
            }
        }
        return first
    }

    suspend fun pause(): ApiResult<Unit> = api.pause()

    suspend fun resume(): ApiResult<Unit> = api.resume()

    fun isSpotifyInstalled(): Boolean = try {
        context.packageManager.getPackageInfo("com.spotify.music", 0)
        true
    } catch (e: Exception) {
        false
    }

    /** Opens the track in the Spotify app (works without Premium / Web API). */
    fun openTrackInSpotify(trackId: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:track:$trackId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/track/$trackId"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(web) }
        }
    }

    /** Wakes the Spotify app so it registers as a Connect device. */
    fun launchSpotifyApp() {
        val intent = context.packageManager.getLaunchIntentForPackage("com.spotify.music")
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("spotify:"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
