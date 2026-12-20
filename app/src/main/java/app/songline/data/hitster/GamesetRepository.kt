package app.songline.data.hitster

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

const val GAMESET_DB_URL = "https://hitster.jumboplay.com/hitster-assets/gameset_database.json"

@Serializable
private data class GamesetDb(
    @SerialName("updated_on") val updatedOn: Long = 0,
    val gamesets: List<GamesetEntry> = emptyList(),
)

@Serializable
private data class GamesetEntry(
    val sku: String = "",
    @SerialName("gameset_data") val data: GamesetData = GamesetData(),
)

@Serializable
private data class GamesetData(
    @SerialName("gameset_language") val language: String = "",
    @SerialName("gameset_name") val name: String = "",
    val cards: List<GamesetCard> = emptyList(),
)

@Serializable
private data class GamesetCard(
    @SerialName("CardNumber") val cardNumber: String = "",
    @SerialName("Spotify") val spotify: String? = null,
    @SerialName("ArtistType") val artistType: String? = null,
)

/** One printed edition (a box / gameset). The public database only maps card number -> Spotify track id. */
class Edition(
    val sku: String,
    val name: String,
    val language: String,
    val tracks: Map<Int, String>,
) {
    val cardCount: Int get() = tracks.size
    val label: String get() = if (language.isBlank()) name else "$name ($language)"
}

data class OriginalHit(val edition: Edition, val number: Int, val spotifyId: String)

data class DbStatus(
    val loaded: Boolean = false,
    val editions: Int = 0,
    val cards: Int = 0,
    val downloadedAt: Long = 0L,
    val error: String? = null,
)

class GamesetRepository(
    private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
) {
    private val file = File(context.filesDir, "gameset_database.json")
    private val mutex = Mutex()

    @Volatile
    private var editionList: List<Edition> = emptyList()
    private val _status = MutableStateFlow(DbStatus())
    val status: StateFlow<DbStatus> = _status

    val editions: List<Edition> get() = editionList

    /** Loads the cached database (downloading it if missing/stale). Never throws. */
    suspend fun ensureLoaded(maxAgeDays: Int = 14) {
        mutex.withLock {
            if (editionList.isNotEmpty()) return
            withContext(Dispatchers.IO) {
                val ageMs = System.currentTimeMillis() - file.lastModified()
                val stale = !file.exists() || ageMs > maxAgeDays * 86_400_000L
                var err: String? = null
                if (stale) err = download()
                if (file.exists()) parse(err) else _status.value = DbStatus(error = err ?: "missing")
            }
        }
    }

    /** Forces a fresh download. Returns true on success. */
    suspend fun refresh(): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            val err = download()
            if (err == null) {
                parse(null)
                true
            } else {
                if (editionList.isEmpty() && file.exists()) parse(err) else _status.value = _status.value.copy(error = err)
                false
            }
        }
    }

    private fun download(): String? = try {
        val req = Request.Builder().url(GAMESET_DB_URL).header("Accept", "application/json").build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                "HTTP ${resp.code}"
            } else {
                val text = resp.body?.string().orEmpty()
                if (!text.trimStart().startsWith("{")) {
                    "invalid"
                } else {
                    val tmp = File(file.parentFile, "gameset_database.tmp")
                    tmp.writeText(text)
                    if (file.exists()) file.delete()
                    tmp.renameTo(file)
                    null
                }
            }
        }
    } catch (e: Exception) {
        e.message ?: "network"
    }

    private fun parse(downloadError: String?) {
        try {
            val db = json.decodeFromString<GamesetDb>(file.readText())
            val list = db.gamesets.map { g ->
                val map = HashMap<Int, String>(g.data.cards.size * 2)
                for (c in g.data.cards) {
                    val n = c.cardNumber.trim().toIntOrNull() ?: continue
                    val sp = c.spotify?.trim().orEmpty()
                    if (sp.isNotEmpty()) map[n] = sp
                }
                Edition(g.sku, g.data.name, g.data.language, map)
            }.filter { it.tracks.isNotEmpty() }
            editionList = list
            _status.value = DbStatus(
                loaded = true,
                editions = list.size,
                cards = list.sumOf { it.cardCount },
                downloadedAt = file.lastModified(),
                error = downloadError,
            )
        } catch (e: Exception) {
            _status.value = DbStatus(error = e.message ?: "parse")
        }
    }

    private val languageWords = mapOf(
        "de" to listOf("german", "deutsch"),
        "en" to listOf("united kingdom", "uk", "usa", "united states", "english", "ireland", "australia", "canada"),
        "fr" to listOf("france", "french", "belgium"),
        "nl" to listOf("netherlands", "dutch", "belgium"),
        "es" to listOf("spain", "spanish", "mexico", "latin"),
        "it" to listOf("italy", "italian"),
        "pl" to listOf("poland", "polish"),
        "pt" to listOf("portugal", "brazil"),
        "sv" to listOf("sweden", "swedish"),
        "da" to listOf("denmark", "danish"),
        "no" to listOf("norway", "norwegian"),
        "nb" to listOf("norway", "norwegian"),
        "fi" to listOf("finland", "finnish"),
        "cs" to listOf("czech"),
        "hu" to listOf("hungary", "hungarian"),
    )

    fun matchesLanguage(e: Edition, lang: String?): Boolean {
        val l = lang?.lowercase()?.take(2) ?: return false
        val words = languageWords[l] ?: return false
        val hay = (e.language + " " + e.name).lowercase()
        return words.any { hay.contains(it) }
    }

    /** All editions that contain this card number (the same number exists in many editions with different songs). */
    fun candidates(number: Int): List<Edition> = editionList.filter { it.tracks.containsKey(number) }

    /**
     * Picks the edition for a scanned card. The card number alone is NOT unique across editions:
     * explicit SKU in the QR > the edition the user chose > language filter. If several editions of the
     * language still disagree about the song, the result is [Lookup.Ambiguous] and the user must choose once.
     */
    fun lookup(number: Int, skuHint: String?, langHint: String?, preferredSku: String?): Lookup {
        val all = editionList
        if (skuHint != null) {
            val e = all.firstOrNull { it.sku.equals(skuHint, true) }
            val id = e?.tracks?.get(number)
            if (e != null && id != null) return Lookup.Hit(OriginalHit(e, number, id))
        }
        if (!preferredSku.isNullOrBlank()) {
            val e = all.firstOrNull { it.sku.equals(preferredSku, true) }
            val id = e?.tracks?.get(number)
            if (e != null && id != null) return Lookup.Hit(OriginalHit(e, number, id))
        }
        val candidates = candidates(number)
        if (candidates.isEmpty()) return Lookup.NotFound
        val pool = candidates.filter { matchesLanguage(it, langHint) }.ifEmpty { candidates }
        val ids = pool.map { it.tracks.getValue(number) }.distinct()
        if (ids.size == 1) return Lookup.Hit(OriginalHit(pool.first(), number, ids.first()))
        return Lookup.Ambiguous(pool)
    }
}

sealed interface Lookup {
    data class Hit(val hit: OriginalHit) : Lookup
    data class Ambiguous(val candidates: List<Edition>) : Lookup
    object NotFound : Lookup
}
