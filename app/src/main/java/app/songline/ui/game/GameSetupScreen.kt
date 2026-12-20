package app.songline.ui.game

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.songline.R
import app.songline.data.settings.GameMode
import app.songline.game.GameConfig
import app.songline.theme.LocalSongTheme
import app.songline.ui.cards.CardsViewModel
import app.songline.ui.components.*
import app.songline.ui.settings.SettingsViewModel

@Composable
fun GameSetupScreen(
    cardsVm: CardsViewModel,
    settingsVm: SettingsViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onStart: (GameConfig) -> Unit,
    onStartJukebox: () -> Unit,
) {
    val t = LocalSongTheme.current
    val s by settingsVm.settings.collectAsStateWithLifecycle()
    val sets by cardsVm.sets.collectAsStateWithLifecycle()
    val loggedIn by settingsVm.loggedIn.collectAsStateWithLifecycle()
    var jukebox by remember { mutableStateOf(false) }
    var count by remember { mutableIntStateOf(2) }
    val names = remember { mutableStateListOf("", "", "", "", "", "", "", "", "", "") }
    var mode by remember(s.gameMode) { mutableStateOf(s.gameMode) }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    val defaultName = stringResource(R.string.player_n)

    ScreenColumn {
        SongTopBar(stringResource(R.string.new_game), onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (!loggedIn) {
                SongSurface(Modifier.fillMaxWidth(), borderColor = t.accentC, onClick = onOpenSettings) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, tint = t.accentC)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.setup_spotify_warning), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            SectionLabel(stringResource(R.string.game_type))
            RadioCard(stringResource(R.string.type_timeline), stringResource(R.string.type_timeline_sub), !jukebox, { jukebox = false })
            Spacer(Modifier.height(8.dp))
            RadioCard(stringResource(R.string.type_jukebox), stringResource(R.string.type_jukebox_sub), jukebox, { jukebox = true })

            if (!jukebox) {
                SectionLabel(stringResource(R.string.player_count))
                StepperRow(stringResource(R.string.players), count, 2..10, { count = it })
                SectionLabel(stringResource(R.string.player_names))
                for (i in 0 until count) {
                    SongField(names[i], { names[i] = it.take(16) }, defaultName.format(i + 1))
                    Spacer(Modifier.height(8.dp))
                }
                SectionLabel(stringResource(R.string.select_mode))
                RadioCard(stringResource(R.string.mode_classic), stringResource(R.string.mode_classic_sub), mode == GameMode.CLASSIC, { mode = GameMode.CLASSIC })
                Spacer(Modifier.height(8.dp))
                RadioCard(stringResource(R.string.mode_sprint), stringResource(R.string.mode_sprint_sub), mode == GameMode.SPRINT, { mode = GameMode.SPRINT })
                Spacer(Modifier.height(8.dp))
                RadioCard(stringResource(R.string.mode_expert), stringResource(R.string.mode_expert_sub), mode == GameMode.EXPERT, { mode = GameMode.EXPERT })
                if (sets.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.digital_draw))
                    Text(stringResource(R.string.digital_draw_sub), color = t.textSecondaryC, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                    FlowRowSimple {
                        sets.filter { it.cardCount > 0 }.forEach { st ->
                            ChipChoice("${st.name} (${st.cardCount})", st.id in chosen, { chosen = if (st.id in chosen) chosen - st.id else chosen + st.id })
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Box(Modifier.padding(16.dp)) {
            if (jukebox) {
                NeonButton(stringResource(R.string.start_jukebox), onStartJukebox, Modifier.fillMaxWidth(), height = 64.dp, icon = Icons.Filled.PlayArrow)
            } else {
                NeonButton(stringResource(R.string.start_game), {
                    val finalNames = (0 until count).map { i -> names[i].trim().ifEmpty { defaultName.format(i + 1) } }
                    val target = if (mode == GameMode.SPRINT) 5 else s.targetCards
                    onStart(GameConfig(finalNames, mode, target, s.tokensEnabled, s.startTokens, chosen))
                }, Modifier.fillMaxWidth(), height = 64.dp, icon = Icons.Filled.PlayArrow)
            }
        }
    }
}
