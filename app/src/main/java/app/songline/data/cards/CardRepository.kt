package app.songline.data.cards

import app.songline.data.db.CardDao
import app.songline.data.db.CardSetDao
import app.songline.data.db.CardSetEntity
import app.songline.data.db.CustomCardEntity
import app.songline.data.db.SetWithCount
import kotlinx.coroutines.flow.Flow
import java.util.UUID

const val MAX_CARDS_PER_SET = 500

/** [skipped] includes the [duplicates]; [duplicateSets] names the sets in which duplicates were found. */
data class ImportResult(
    val imported: Int,
    val skipped: Int,
    val errors: List<String>,
    val limitReached: Boolean,
    val duplicates: Int = 0,
    val duplicateSets: List<String> = emptyList(),
)

sealed interface SaveResult {
    object Saved : SaveResult
    object Full : SaveResult
    data class Duplicate(val setName: String) : SaveResult
}

/** Finds songs that already exist, by Spotify track id or by normalized "title|artist". */
class DupIndex(private val setNames: Map<String, String>) {
    private val byId = HashMap<String, String>()
    private val byName = HashMap<String, String>()

    fun add(card: CustomCardEntity) = add(card.spotifyId, card.title, card.artist, setNames[card.setId] ?: "?")

    fun add(spotifyId: String, title: String, artist: String, setName: String) {
        if (spotifyId.isNotBlank()) byId.putIfAbsent(spotifyId, setName)
        byName.putIfAbsent(norm(title, artist), setName)
    }

    /** @return name of the set containing the same song, or null */
    fun find(spotifyId: String, title: String, artist: String): String? =
        (if (spotifyId.isNotBlank()) byId[spotifyId] else null) ?: byName[norm(title, artist)]

    private fun norm(title: String, artist: String): String =
        "${title.trim()}|${artist.trim()}".lowercase().replace(Regex("\\s+"), " ")
}

class CardRepository(
    private val setDao: CardSetDao,
    private val cardDao: CardDao,
) {
    fun observeSets(): Flow<List<SetWithCount>> = setDao.observeAll()
    fun observeSet(id: String): Flow<CardSetEntity?> = setDao.observe(id)
    fun observeCards(setId: String): Flow<List<CustomCardEntity>> = cardDao.observeBySet(setId)

    private fun newId() = UUID.randomUUID().toString().replace("-", "").take(10)

    suspend fun createSet(name: String): String {
        val id = newId()
        setDao.upsert(CardSetEntity(id, name.trim().ifEmpty { "Set" }, System.currentTimeMillis()))
        return id
    }

    suspend fun renameSet(id: String, name: String) {
        val s = setDao.get(id) ?: return
        setDao.upsert(s.copy(name = name.trim().ifEmpty { s.name }))
    }

    suspend fun deleteSet(id: String) = setDao.delete(id)

    suspend fun getCard(id: String): CustomCardEntity? = cardDao.get(id)

    suspend fun cardsOfSets(ids: Collection<String>): List<CustomCardEntity> =
        if (ids.isEmpty()) emptyList() else cardDao.listBySets(ids.toList())

    /** Index of all existing songs: across all sets ([crossSets]) or only the given set. */
    private suspend fun buildIndex(setId: String, crossSets: Boolean): DupIndex {
        val names = setDao.getAll().associate { it.id to it.name }
        val idx = DupIndex(names)
        (if (crossSets) cardDao.all() else cardDao.listBySet(setId)).forEach { idx.add(it) }
        return idx
    }

    /** Saves a card. For new cards: refuses when full and warns about duplicates unless [force]. */
    suspend fun saveCard(card: CustomCardEntity, isNew: Boolean, crossSets: Boolean = true, force: Boolean = false): SaveResult {
        if (isNew) {
            if (cardDao.count(card.setId) >= MAX_CARDS_PER_SET) return SaveResult.Full
            if (!force) {
                val dup = buildIndex(card.setId, crossSets).find(card.spotifyId, card.title, card.artist)
                if (dup != null) return SaveResult.Duplicate(dup)
            }
        }
        cardDao.upsert(card)
        return SaveResult.Saved
    }

    fun newCard(setId: String, title: String, artist: String, year: Int, spotifyId: String, cover: String) =
        CustomCardEntity(newId(), setId, title.trim(), artist.trim(), year, spotifyId, cover.trim(), System.currentTimeMillis())

    suspend fun deleteCard(id: String) = cardDao.delete(id)

    suspend fun setYear(cardId: String, year: Int) {
        val c = cardDao.get(cardId) ?: return
        cardDao.upsert(c.copy(year = year))
    }

    suspend fun importCsv(setId: String, text: String, crossSets: Boolean = true): ImportResult {
        val parsed = CsvCodec.parse(text)
        val idx = buildIndex(setId, crossSets)
        var free = MAX_CARDS_PER_SET - cardDao.count(setId)
        val toInsert = ArrayList<CustomCardEntity>()
        val dupSets = LinkedHashSet<String>()
        var skipped = 0
        var dups = 0
        var limit = false
        for (r in parsed.rows) {
            val dup = idx.find(r.spotifyId, r.title, r.artist)
            if (dup != null) {
                skipped++; dups++; dupSets.add(dup)
                continue
            }
            if (free <= 0) {
                skipped++
                limit = true
                continue
            }
            toInsert.add(newCard(setId, r.title, r.artist, r.year, r.spotifyId, r.cover))
            idx.add(r.spotifyId, r.title, r.artist, "")
            free--
        }
        cardDao.upsertAll(toInsert)
        return ImportResult(toInsert.size, skipped + parsed.errors.size, parsed.errors, limit, dups, dupSets.toList())
    }

    /** Adds Spotify tracks as cards; skips duplicates (see [DupIndex]), tracks without a year, and respects the 500 limit. */
    suspend fun addTracks(setId: String, tracks: List<app.songline.data.spotify.TrackInfo>, crossSets: Boolean = true): ImportResult {
        val idx = buildIndex(setId, crossSets)
        var free = MAX_CARDS_PER_SET - cardDao.count(setId)
        val toInsert = ArrayList<CustomCardEntity>()
        val dupSets = LinkedHashSet<String>()
        var skipped = 0
        var dups = 0
        var limit = false
        for (t in tracks) {
            if (t.year <= 0) { skipped++; continue }
            val dup = idx.find(t.id, t.title, t.artist)
            if (dup != null) { skipped++; dups++; dupSets.add(dup); continue }
            if (free <= 0) { skipped++; limit = true; continue }
            toInsert.add(newCard(setId, t.title, t.artist, t.year, t.id, t.coverUrl))
            idx.add(t.id, t.title, t.artist, "")
            free--
        }
        cardDao.upsertAll(toInsert)
        return ImportResult(toInsert.size, skipped, emptyList(), limit, dups, dupSets.toList())
    }

    suspend fun exportCsv(setId: String): String = CsvCodec.export(cardDao.listBySet(setId))

    suspend fun cardsOfSet(setId: String): List<CustomCardEntity> = cardDao.listBySet(setId)
}
