package app.songline.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.songline.R
import app.songline.core.AppContainer
import app.songline.data.hitster.Edition
import app.songline.data.spotify.ApiResult
import app.songline.data.spotify.TrackInfo
import app.songline.theme.LocalSongTheme
import app.songline.ui.components.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private class EditionCandidate(val edition: Edition, val info: TrackInfo?)

/**
 * The same card number exists in many editions (boxes) with different songs. This dialog lists every edition that
 * contains the number together with its song, so the player can tap the one that matches the physical card.
 * The choice is saved and used for all following scans.
 */
@Composable
fun EditionPickerDialog(
    container: AppContainer,
    initialNumber: Int?,
    onDismiss: () -> Unit,
    onPicked: (Int?) -> Unit,
) {
    val t = LocalSongTheme.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var number by remember { mutableStateOf(initialNumber?.toString().orEmpty()) }
    var allLanguages by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<EditionCandidate>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun search(all: Boolean) {
        val n = number.toIntOrNull() ?: return
        scope.launch {
            loading = true
            error = null
            results = null
            container.gamesets.ensureLoaded()
            val lang = container.settingsRepo.settings.first().language.ifBlank { "de" }
            val every = container.gamesets.candidates(n)
            val shown = (if (all) every else every.filter { container.gamesets.matchesLanguage(it, lang) }.ifEmpty { every }).take(40)
            val out = ArrayList<EditionCandidate>()
            for (e in shown) {
                val id = e.tracks[n] ?: continue
                when (val r = container.trackRepo.get(id)) {
                    is ApiResult.Ok -> out.add(EditionCandidate(e, r.value))
                    ApiResult.NotLoggedIn, ApiResult.NoClientId -> {
                        error = ctx.getString(R.string.err_spotify_login)
                        break
                    }
                    ApiResult.RateLimited -> {
                        error = ctx.getString(R.string.err_rate_limited)
                        break
                    }
                    else -> out.add(EditionCandidate(e, null))
                }
            }
            results = out
            loading = false
        }
    }

    if (initialNumber != null) LaunchedEffect(Unit) { search(false) }

    SongDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.pick_edition_title),
        confirmText = stringResource(R.string.search),
        onConfirm = { if (!loading) search(allLanguages) },
        dismissText = stringResource(R.string.close),
    ) {
        Text(stringResource(R.string.pick_edition_hint), fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        SongField(number, { number = it.filter { c -> c.isDigit() }.take(6); results = null }, stringResource(R.string.card_number), keyboardType = KeyboardType.Number)
        Spacer(Modifier.height(8.dp))
        ChipChoice(stringResource(R.string.all_languages), allLanguages, { allLanguages = !allLanguages; results = null })
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = t.neonC)
        error?.let { Text(it, color = t.accentC, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp)) }
        results?.let { list ->
            if (list.isEmpty() && error == null) Text(stringResource(R.string.no_candidates), color = t.textSecondaryC, modifier = Modifier.padding(top = 8.dp))
            list.forEach { c ->
                Spacer(Modifier.height(6.dp))
                SongSurface(
                    Modifier.fillMaxWidth(),
                    onClick = {
                        scope.launch {
                            container.settingsRepo.update { it.copy(originalEditionSku = c.edition.sku) }
                            onPicked(number.toIntOrNull())
                        }
                    },
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(c.edition.label, color = t.neonC, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(
                            c.info?.let { "${it.title} – ${it.artist} (${it.year})" } ?: "?",
                            fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                        )
                    }
                }
            }
        }
    }
}
