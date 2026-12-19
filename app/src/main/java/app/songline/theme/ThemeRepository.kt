package app.songline.theme

import app.songline.data.db.ThemeDao
import app.songline.data.db.ThemeEntity
import app.songline.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ThemeRepository(
    private val settings: SettingsRepository,
    private val dao: ThemeDao,
    private val json: Json,
) {
    val active: Flow<ThemeSpec> = settings.activeThemeJson.map { s ->
        s?.let { runCatching { json.decodeFromString<ThemeSpec>(it) }.getOrNull() } ?: ThemePresets.ORIGINAL
    }

    val custom: Flow<List<ThemeSpec>> = dao.observeAll().map { list ->
        list.mapNotNull { e -> runCatching { json.decodeFromString<ThemeSpec>(e.json) }.getOrNull() }
    }

    suspend fun apply(spec: ThemeSpec) {
        settings.setActiveThemeJson(json.encodeToString(spec))
    }

    suspend fun saveCustom(spec: ThemeSpec) {
        val s = spec.copy(builtIn = false)
        dao.upsert(ThemeEntity(s.id, s.name, json.encodeToString(s), System.currentTimeMillis()))
    }

    suspend fun deleteCustom(id: String) = dao.delete(id)

    suspend fun allCustom(): List<ThemeSpec> =
        dao.all().mapNotNull { e -> runCatching { json.decodeFromString<ThemeSpec>(e.json) }.getOrNull() }
}
