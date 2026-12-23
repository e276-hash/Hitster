package app.songline.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.songline.R
import app.songline.SonglineApp
import app.songline.core.AppContainer
import app.songline.data.settings.AppSettings
import app.songline.data.settings.GameMode
import app.songline.data.settings.PlaybackMode
import app.songline.data.spotify.ApiResult
import app.songline.data.spotify.AuthOutcome
import app.songline.data.spotify.SPOTIFY_REDIRECT_URI
import app.songline.data.spotify.SpotifyProfile
import app.songline.theme.LocalSongTheme
import app.songline.ui.components.*
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    val settings: StateFlow<AppSettings> = c.settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val loggedIn = c.spotifyAuth.loggedIn
    val dbStatus = c.gamesets.status
    private val _profile = MutableStateFlow<SpotifyProfile?>(null)
    val profile: StateFlow<SpotifyProfile?> = _profile
    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    init {
        viewModelScope.launch { c.gamesets.ensureLoaded() }
        viewModelScope.launch { c.spotifyAuth.loggedIn.collect { refreshProfile() } }
    }

    fun update(f: (AppSettings) -> AppSettings) = viewModelScope.launch { c.settingsRepo.update(f) }

    fun setLanguage(tag: String) {
        update { it.copy(language = tag) }
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }

    fun refreshProfile() = viewModelScope.launch {
        if (!c.spotifyAuth.loggedIn.value) { _profile.value = null; return@launch }
        when (val r = c.spotifyApi.profile()) {
            is ApiResult.Ok -> _profile.value = r.value
            else -> _profile.value = null
        }
    }

    fun connectUri(): Uri? {
        val id = settings.value.spotifyClientId.trim()
        return if (id.isEmpty()) null else c.spotifyAuth.buildAuthorizeUri(id)
    }

    fun logout() { c.spotifyAuth.logout(); _profile.value = null }

    fun refreshDb() = viewModelScope.launch {
        _busy.value = true
        val ok = c.gamesets.refresh()
        _message.value = if (ok) R.string.db_updated else R.string.db_update_failed
        _busy.value = false
    }

    fun editions() = c.gamesets.editions

    fun exportBackup(uri: Uri, ctx: Context) = viewModelScope.launch {
        _busy.value = true
        val ok = runCatching {
            val text = c.backup.export()
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: error("stream")
        }.isSuccess
        _message.value = if (ok) R.string.backup_exported else R.string.backup_failed
        _busy.value = false
    }

    fun importBackup(uri: Uri, ctx: Context) = viewModelScope.launch {
        _busy.value = true
        val ok = runCatching {
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("stream")
            c.backup.import(text)
        }.isSuccess
        _message.value = if (ok) R.string.backup_imported else R.string.backup_failed
        _busy.value = false
    }

    fun clearMessage() { _message.value = null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: SettingsViewModel, onOpenDesign: () -> Unit, onOpenCardDesigner: () -> Unit) {
    val t = LocalSongTheme.current
    val ctx = LocalContext.current
    val s by vm.settings.collectAsStateWithLifecycle()
    val loggedIn by vm.loggedIn.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val db by vm.dbStatus.collectAsStateWithLifecycle()
    val msg by vm.message.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var showServiceInfo by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var editionMenu by remember { mutableStateOf(false) }
    var langMenu by remember { mutableStateOf(false) }
    var clientId by remember(s.spotifyClientId) { mutableStateOf(s.spotifyClientId) }
    val snack = remember { SnackbarHostState() }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u -> if (u != null) vm.exportBackup(u, ctx) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) vm.importBackup(u, ctx) }

    val msgText = msg?.let { stringResource(it) }
    LaunchedEffect(msgText) { if (msgText != null) { snack.showSnackbar(msgText); vm.clearMessage() } }

    Box(Modifier.fillMaxSize()) {
        ScreenColumn {
            SongTopBar(stringResource(R.string.settings))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                // ---------- streaming service
                SectionLabel(stringResource(R.string.streaming_service))
                SongSurface(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.GraphicEq, null, tint = t.neonC, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Spotify", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            val state = when {
                                !loggedIn -> stringResource(R.string.not_connected)
                                profile?.isPremium == true -> "Premium"
                                profile != null -> stringResource(R.string.spotify_free)
                                else -> stringResource(R.string.connected)
                            }
                            Text(state, color = if (loggedIn) t.neonC else t.textSecondaryC, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                SongField(clientId, { clientId = it; vm.update { st -> st.copy(spotifyClientId = it.trim()) } }, stringResource(R.string.spotify_client_id))
                Spacer(Modifier.height(10.dp))
                if (!loggedIn) {
                    NeonButton(
                        stringResource(R.string.connect_spotify),
                        onClick = {
                            val uri = vm.connectUri()
                            if (uri != null) runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        },
                        modifier = Modifier.fillMaxWidth(), height = 56.dp, enabled = clientId.isNotBlank(),
                    )
                } else {
                    NeonButton(stringResource(R.string.disconnect_spotify), { vm.logout() }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 56.dp)
                }
                Spacer(Modifier.height(10.dp))
                NeonButton(stringResource(R.string.switch_service), { showServiceInfo = true }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 56.dp, fontSize = 16)
                Spacer(Modifier.height(10.dp))
                SongSurface(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.spotify_setup_title), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.spotify_setup_body, SPOTIFY_REDIRECT_URI), color = t.textSecondaryC, style = MaterialTheme.typography.bodySmall)
                    }
                }

                // ---------- play mode
                SectionLabel(stringResource(R.string.game_mode_playback))
                RadioCard(stringResource(R.string.full_tracks), stringResource(R.string.full_tracks_sub), s.playbackMode == PlaybackMode.FULL, { vm.update { it.copy(playbackMode = PlaybackMode.FULL) } }) {
                    Spacer(Modifier.height(14.dp)); Waveform(dimAfter = 0.82f)
                }
                Spacer(Modifier.height(10.dp))
                RadioCard(stringResource(R.string.preview), stringResource(R.string.preview_sub), s.playbackMode == PlaybackMode.PREVIEW, { vm.update { it.copy(playbackMode = PlaybackMode.PREVIEW) } }) {
                    Spacer(Modifier.height(14.dp)); Waveform(highlight = 0.35f..0.65f)
                }
                if (s.playbackMode == PlaybackMode.PREVIEW) {
                    Spacer(Modifier.height(10.dp))
                    StepperRow(stringResource(R.string.preview_seconds), s.previewSeconds, 5..60, { v -> vm.update { it.copy(previewSeconds = v) } })
                }

                // ---------- flip phone
                SectionLabel(stringResource(R.string.flip_phone))
                SettingRow(stringResource(R.string.use_flip), stringResource(R.string.use_flip_sub), { SongSwitch(s.flipPhone) { v -> vm.update { it.copy(flipPhone = v) } } })

                // ---------- app
                SectionLabel(stringResource(R.string.app_settings))
                Box {
                    SettingRow(stringResource(R.string.language), if (s.language == "en") "English" else if (s.language == "de") "Deutsch" else stringResource(R.string.system_default),
                        { Icon(Icons.Filled.ArrowDropDown, null) }, onClick = { langMenu = true })
                    DropdownMenu(langMenu, { langMenu = false }) {
                        DropdownMenuItem(text = { Text("Deutsch") }, onClick = { vm.setLanguage("de"); langMenu = false })
                        DropdownMenuItem(text = { Text("English") }, onClick = { vm.setLanguage("en"); langMenu = false })
                        DropdownMenuItem(text = { Text(stringResource(R.string.system_default)) }, onClick = { vm.setLanguage(""); langMenu = false })
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box {
                    val cur = vm.editions().firstOrNull { it.sku == s.originalEditionSku }
                    SettingRow(stringResource(R.string.original_edition), cur?.label ?: stringResource(R.string.edition_auto), { Icon(Icons.Filled.ArrowDropDown, null) }, onClick = { editionMenu = true })
                    DropdownMenu(editionMenu, { editionMenu = false }, modifier = Modifier.heightIn(max = 420.dp)) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.edition_auto)) }, onClick = { vm.update { it.copy(originalEditionSku = "") }; editionMenu = false })
                        vm.editions().forEach { e ->
                            DropdownMenuItem(text = { Text("${e.label} · ${e.cardCount}") }, onClick = { vm.update { it.copy(originalEditionSku = e.sku) }; editionMenu = false })
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                NeonButton(stringResource(R.string.find_edition), { showPicker = true }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 52.dp, icon = Icons.Filled.Search, fontSize = 14)
                Spacer(Modifier.height(10.dp))
                SettingRow(stringResource(R.string.design), stringResource(R.string.design_sub), { Icon(Icons.Filled.Palette, null, tint = t.neonC) }, onClick = onOpenDesign)
                Spacer(Modifier.height(10.dp))
                SettingRow(stringResource(R.string.animations), stringResource(R.string.animations_sub), { SongSwitch(s.animations) { v -> vm.update { it.copy(animations = v) } } })
                Spacer(Modifier.height(10.dp))
                SettingRow(stringResource(R.string.sound_effects), null, { SongSwitch(s.soundFx) { v -> vm.update { it.copy(soundFx = v) } } })

                // ---------- scanner
                SectionLabel(stringResource(R.string.qr_scanner))
                SettingRow(stringResource(R.string.vibrate_on_scan), null, { SongSwitch(s.vibrateOnScan) { v -> vm.update { it.copy(vibrateOnScan = v) } } })
                Spacer(Modifier.height(10.dp))
                SettingRow(stringResource(R.string.torch_default), null, { SongSwitch(s.torchDefault) { v -> vm.update { it.copy(torchDefault = v) } } })

                // ---------- rules
                SectionLabel(stringResource(R.string.game_rules))
                FlowRowSimple {
                    ChipChoice(stringResource(R.string.mode_classic), s.gameMode == GameMode.CLASSIC, { vm.update { it.copy(gameMode = GameMode.CLASSIC) } })
                    ChipChoice(stringResource(R.string.mode_sprint), s.gameMode == GameMode.SPRINT, { vm.update { it.copy(gameMode = GameMode.SPRINT) } })
                    ChipChoice(stringResource(R.string.mode_expert), s.gameMode == GameMode.EXPERT, { vm.update { it.copy(gameMode = GameMode.EXPERT) } })
                }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(when (s.gameMode) { GameMode.CLASSIC -> R.string.mode_classic_sub; GameMode.SPRINT -> R.string.mode_sprint_sub; GameMode.EXPERT -> R.string.mode_expert_sub }), color = t.textSecondaryC, modifier = Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(10.dp))
                StepperRow(stringResource(R.string.target_cards), s.targetCards, 3..20, { v -> vm.update { it.copy(targetCards = v) } }, stringResource(R.string.target_cards_sub))
                Spacer(Modifier.height(10.dp))
                SettingRow(stringResource(R.string.use_tokens), stringResource(R.string.use_tokens_sub), { SongSwitch(s.tokensEnabled) { v -> vm.update { it.copy(tokensEnabled = v) } } })
                if (s.tokensEnabled) {
                    Spacer(Modifier.height(10.dp))
                    StepperRow(stringResource(R.string.start_tokens), s.startTokens, 0..5, { v -> vm.update { it.copy(startTokens = v) } })
                }
                Spacer(Modifier.height(10.dp))
                SongSurface(Modifier.fillMaxWidth()) { Text(stringResource(R.string.rules_text), Modifier.padding(16.dp), color = t.textSecondaryC, style = MaterialTheme.typography.bodyMedium) }

                // ---------- original database
                SectionLabel(stringResource(R.string.original_db))
                SongSurface(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            if (db.loaded) stringResource(R.string.db_status, db.editions, db.cards) else stringResource(R.string.db_not_loaded),
                            fontWeight = FontWeight.Bold,
                        )
                        if (db.error != null) Text(stringResource(R.string.db_error, db.error ?: ""), color = t.accentC, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.db_note), color = t.textSecondaryC, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                NeonButton(stringResource(R.string.refresh_db), { vm.refreshDb() }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 52.dp, enabled = !busy, icon = Icons.Filled.Refresh, fontSize = 15)

                // ---------- printed cards
                SectionLabel(stringResource(R.string.card_designer))
                SettingRow(stringResource(R.string.card_designer), stringResource(R.string.card_designer_sub), { Icon(Icons.Filled.Brush, null, tint = t.neonC) }, onClick = onOpenCardDesigner)
                Spacer(Modifier.height(10.dp))
                SettingRow(stringResource(R.string.skip_dups), stringResource(R.string.skip_dups_sub), { SongSwitch(s.skipDuplicates) { v -> vm.update { it.copy(skipDuplicates = v) } } })

                // ---------- backup
                SectionLabel(stringResource(R.string.backup))
                NeonButton(stringResource(R.string.export_backup), { exportLauncher.launch("songline_backup.json") }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 52.dp, enabled = !busy, icon = Icons.Filled.FileUpload, fontSize = 15)
                Spacer(Modifier.height(10.dp))
                NeonButton(stringResource(R.string.import_backup), { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 52.dp, enabled = !busy, icon = Icons.Filled.FileDownload, fontSize = 15)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.backup_note), color = t.textSecondaryC, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))

                // ---------- about
                SectionLabel(stringResource(R.string.about))
                SongSurface(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.about_text), Modifier.padding(16.dp), color = t.textSecondaryC, style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp))
    }

    if (showPicker) {
        EditionPickerDialog((ctx.applicationContext as SonglineApp).container, null, onDismiss = { showPicker = false }, onPicked = { showPicker = false })
    }
    if (showServiceInfo) {
        SongDialog(
            onDismiss = { showServiceInfo = false }, title = stringResource(R.string.switch_service),
            confirmText = stringResource(R.string.ok), onConfirm = { showServiceInfo = false },
        ) { Text(stringResource(R.string.service_info)) }
    }
}
