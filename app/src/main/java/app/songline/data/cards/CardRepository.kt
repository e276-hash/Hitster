package app.songline.data.cards

import app.songline.data.db.CardDao
import app.songline.data.db.CardSetDao
import app.songline.data.db.CardSetEntity
import app.songline.data.db.CustomCardEntity
import app.songline.data.db.SetWithCount
import kotlinx.coroutines.flow.Flow
import java.util.UUID

const val MAX_CARDS_PER_SET = 500

data class ImportResult(val imported: Int, val skipped: Int, val errors: List<String>, val limitReached: Boolean)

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

    /** @return false when the set is full (500 cards) */
    suspend fun saveCard(card: CustomCardEntity, isNew: Boolean): Boolean {
        if (isNew && cardDao.count(card.setId) >= MAX_CARDS_PER_SET) return false
        cardDao.upsert(card)
        return true
    }

    fun newCard(setId: String, title: String, artist: String, year: Int, spotifyId: String, cover: String) =
        CustomCardEntity(newId(), setId, title.trim(), artist.trim(), year, spotifyId, cover.trim(), System.currentTimeMillis())

    suspend fun deleteCard(id: String) = cardDao.delete(id)

    suspend fun setYear(cardId: String, year: Int) {
        val c = cardDao.get(cardId) ?: return
        cardDao.upsert(c.copy(year = year))
    }

    suspend fun importCsv(setId: String, text: String): ImportResult {
        val parsed = CsvCodec.parse(text)
        var free = MAX_CARDS_PER_SET - cardDao.count(setId)
        val toInsert = ArrayList<CustomCardEntity>()
        var skipped = 0
        var limit = false
        for (r in parsed.rows) {
            if (free <= 0) {
                skipped++
                limit = true
                continue
            }
            toInsert.add(newCard(setId, r.title, r.artist, r.year, r.spotifyId, r.cover))
            free--
        }
        cardDao.upsertAll(toInsert)
        return ImportResult(toInsert.size, skipped + parsed.errors.size, parsed.errors, limit)
    }

    /** Adds Spotify tracks as cards: skips duplicates (same track), tracks without year, and respects the 500 limit. */
    suspend fun addTracks(setId: String, tracks: List<app.songline.data.spotify.TrackInfo>): ImportResult {
        val existing = cardDao.listBySet(setId).map { it.spotifyId }.toHashSet()
        var free = MAX_CARDS_PER_SET - cardDao.count(setId)
        val toInsert = ArrayList<CustomCardEntity>()
        var skipped = 0
        var limit = false
        for (t in tracks) {
            if (t.id in existing || t.year <= 0) { skipped++; continue }
            if (free <= 0) { skipped++; limit = true; continue }
            existing.add(t.id)
            toInsert.add(newCard(setId, t.title, t.artist, t.year, t.id, t.coverUrl))
            free--
        }
        cardDao.upsertAll(toInsert)
        return ImportResult(toInsert.size, skipped, emptyList(), limit)
    }

    suspend fun exportCsv(setId: String): String = CsvCodec.export(cardDao.listBySet(setId))

    suspend fun cardsOfSet(setId: String): List<CustomCardEntity> = cardDao.listBySet(setId)
}
