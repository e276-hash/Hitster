package app.songline.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "card_sets")
data class CardSetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

@Serializable
@Entity(
    tableName = "custom_cards",
    indices = [Index("setId")],
    foreignKeys = [
        ForeignKey(
            entity = CardSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["setId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CustomCardEntity(
    @PrimaryKey val id: String,
    val setId: String,
    val title: String,
    val artist: String,
    val year: Int,
    val spotifyId: String,
    val coverUrl: String,
    val createdAt: Long,
)

/** Metadata cache for original cards (Spotify lookups) plus optional manual year correction. */
@Serializable
@Entity(tableName = "track_cache")
data class TrackCacheEntity(
    @PrimaryKey val spotifyId: String,
    val title: String,
    val artist: String,
    val albumYear: Int,
    val coverUrl: String,
    val durationMs: Long,
    val yearOverride: Int?,
    val fetchedAt: Long,
)

@Entity(tableName = "themes")
data class ThemeEntity(
    @PrimaryKey val id: String,
    val name: String,
    val json: String,
    val updatedAt: Long,
)

data class SetWithCount(
    val id: String,
    val name: String,
    val createdAt: Long,
    val cardCount: Int,
)

@Dao
interface CardSetDao {
    @Query(
        "SELECT s.id AS id, s.name AS name, s.createdAt AS createdAt, " +
            "(SELECT COUNT(*) FROM custom_cards c WHERE c.setId = s.id) AS cardCount " +
            "FROM card_sets s ORDER BY s.createdAt",
    )
    fun observeAll(): Flow<List<SetWithCount>>

    @Query("SELECT * FROM card_sets")
    suspend fun getAll(): List<CardSetEntity>

    @Query("SELECT * FROM card_sets WHERE id = :id")
    suspend fun get(id: String): CardSetEntity?

    @Query("SELECT * FROM card_sets WHERE id = :id")
    fun observe(id: String): Flow<CardSetEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(set: CardSetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(sets: List<CardSetEntity>)

    @Query("DELETE FROM card_sets WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM card_sets")
    suspend fun deleteAll()
}

@Dao
interface CardDao {
    @Query("SELECT * FROM custom_cards WHERE setId = :setId ORDER BY createdAt, title")
    fun observeBySet(setId: String): Flow<List<CustomCardEntity>>

    @Query("SELECT * FROM custom_cards WHERE setId = :setId ORDER BY createdAt, title")
    suspend fun listBySet(setId: String): List<CustomCardEntity>

    @Query("SELECT * FROM custom_cards WHERE setId IN (:setIds)")
    suspend fun listBySets(setIds: List<String>): List<CustomCardEntity>

    @Query("SELECT * FROM custom_cards")
    suspend fun all(): List<CustomCardEntity>

    @Query("SELECT * FROM custom_cards WHERE id = :id")
    suspend fun get(id: String): CustomCardEntity?

    @Query("SELECT COUNT(*) FROM custom_cards WHERE setId = :setId")
    suspend fun count(setId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: CustomCardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cards: List<CustomCardEntity>)

    @Query("DELETE FROM custom_cards WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface TrackCacheDao {
    @Query("SELECT * FROM track_cache WHERE spotifyId = :id")
    suspend fun get(id: String): TrackCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(e: TrackCacheEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<TrackCacheEntity>)

    @Query("SELECT * FROM track_cache WHERE yearOverride IS NOT NULL")
    suspend fun overrides(): List<TrackCacheEntity>

    @Query("UPDATE track_cache SET yearOverride = :year WHERE spotifyId = :id")
    suspend fun setOverride(id: String, year: Int)
}

@Dao
interface ThemeDao {
    @Query("SELECT * FROM themes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ThemeEntity>>

    @Query("SELECT * FROM themes")
    suspend fun all(): List<ThemeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(t: ThemeEntity)

    @Query("DELETE FROM themes WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(
    entities = [CardSetEntity::class, CustomCardEntity::class, TrackCacheEntity::class, ThemeEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cardSetDao(): CardSetDao
    abstract fun cardDao(): CardDao
    abstract fun trackCacheDao(): TrackCacheDao
    abstract fun themeDao(): ThemeDao
}
