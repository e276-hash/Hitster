package app.songline.core

import androidx.room.withTransaction
import app.songline.data.cards.CardLayout
import app.songline.data.cards.CardLayoutStore
import app.songline.data.db.AppDatabase
import app.songline.data.db.CardSetEntity
import app.songline.data.db.CustomCardEntity
import app.songline.data.db.TrackCacheEntity
import app.songline.data.settings.AppSettings
import app.songline.data.settings.SettingsRepository
import app.songline.theme.ThemeRepository
import app.songline.theme.ThemeSpec
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupData(
    val version: Int = 1,
    val exportedAt: Long = 0L,
    val sets: List<CardSetEntity> = emptyList(),
    val cards: List<CustomCardEntity> = emptyList(),
    val yearOverrides: List<TrackCacheEntity> = emptyList(),
    val customThemes: List<ThemeSpec> = emptyList(),
    val activeTheme: ThemeSpec? = null,
    val settings: AppSettings? = null,
    val cardLayout: CardLayout? = null,
)

class BackupManager(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val themes: ThemeRepository,
    private val layouts: CardLayoutStore,
    private val json: Json,
) {
    suspend fun export(): String {
        val data = BackupData(
            exportedAt = System.currentTimeMillis(),
            sets = db.cardSetDao().getAll(),
            cards = db.cardDao().all(),
            yearOverrides = db.trackCacheDao().overrides(),
            customThemes = themes.allCustom(),
            activeTheme = themes.active.first(),
            settings = settings.settings.first(),
            cardLayout = layouts.layout.first(),
        )
        return json.encodeToString(data)
    }

    /** Replaces all local card data with the backup. @return number of restored cards */
    suspend fun import(text: String): Int {
        val data = json.decodeFromString<BackupData>(text)
        db.withTransaction {
            db.cardSetDao().deleteAll()
            db.cardSetDao().upsertAll(data.sets)
            db.cardDao().upsertAll(data.cards)
            db.trackCacheDao().upsertAll(data.yearOverrides)
        }
        data.customThemes.forEach { themes.saveCustom(it) }
        data.activeTheme?.let { themes.apply(it) }
        data.cardLayout?.let { layouts.save(it) }
        data.settings?.let { restored ->
            // keep the locally entered Spotify client id if the backup has none
            settings.update { cur -> restored.copy(spotifyClientId = restored.spotifyClientId.ifBlank { cur.spotifyClientId }) }
        }
        return data.cards.size
    }
}
