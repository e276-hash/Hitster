package app.songline.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import app.songline.R
import app.songline.core.AppContainer
import app.songline.data.settings.AppSettings
import app.songline.data.settings.PlaybackMode
import app.songline.data.spotify.ApiResult
import app.songline.game.CardSource
import app.songline.game.FailReason
import app.songline.game.PlaybackIssue
import app.songline.game.Resolution
import app.songline.game.SongCard
import app.songline.theme.LocalSongTheme
import app.songline.ui.components.*
import app.songline.ui.settings.EditionPickerDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class JukeState(
    val card: SongCard? = null,
    val loading: Boolean = false,
    val error: FailReason? = null,
    val errorDetail: String? = null,
    val playing: Boolean = false,
    val issue: PlaybackIssue? = null,
    val revealed: Boolean = false,
)

/** "Just play" mode: scan a card, the song plays, nothing is shown unless asked – no points, no timeline. */
class JukeboxViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(JukeState())
    val state: StateFlow<JukeState> = _state.asStateFlow()
    private var settings = AppSettings()
    private var playJob: Job? = null

    init {
        viewModelScope.launch { c.settingsRepo.settings.collect { settings = it } }
    }

    fun onCode(raw: String) = resolve { c.resolver.resolve(raw) }

    fun onManual(number: Int) = resolve { c.resolver.resolveOriginal(number) }

    private fun resolve(block: suspend () -> Resolution) {
        if (_state.value.loading) return
        _state.update { it.copy(loading = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            val res = try {
                block()
            } catch (e: Exception) {
                Resolution.Fail(FailReason.NETWORK, e.message)
            }
            when (res) {
                is Resolution.Fail -> _state.update { it.copy(loading = false, error = res.reason, errorDetail = res.detail) }
                is Resolution.Ok -> {
                    c.sound.scan()
                    c.vibrate()
                    _state.update { it.copy(loading = false, card = res.card, revealed = false, issue = null) }
                    play(res.card)
                }
            }
        }
    }

    /** After the user picked another edition: look the current original card up again. */
    fun reresolve() {
        val card = _state.value.card ?: return
        if (card.source != CardSource.ORIGINAL) return
        val number = card.key.substringAfterLast(':').toIntOrNull() ?: return
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            when (val r = c.resolver.resolveOriginal(number)) {
                is Resolution.Ok -> {
                    _state.update { it.copy(loading = false, card = r.card, revealed = false, issue = null) }
                    play(r.card)
                }
                is Resolution.Fail -> _state.update { it.copy(loading = false, error = r.reason, errorDetail = r.detail) }
            }
        }
    }

    private fun play(card: SongCard) {
        playJob?.cancel()
        _state.update { it.copy(issue = null, playing = false) }
        if (card.spotifyId.isBlank()) {
            _state.update { it.copy(issue = PlaybackIssue.NO_TRACK) }
            return
        }
        playJob = viewModelScope.launch {
            val preview = settings.playbackMode == PlaybackMode.PREVIEW
            val position = when {
                !preview -> 0L
                card.durationMs > 0 -> maxOf(0L, minOf((card.durationMs * 0.35).toLong(), card.durationMs - 30_000L))
                else -> 30_000L
            }
            when (c.playback.playTrack(card.spotifyId, position)) {
                is ApiResult.Ok -> {
                    _state.update { it.copy(playing = true) }
                    if (preview) {
                        delay(settings.previewSeconds * 1000L)
                        c.playback.pause()
                        _state.update { it.copy(playing = false) }
                    }
                }
                ApiResult.NotLoggedIn, ApiResult.NoClientId -> setIssue(PlaybackIssue.NOT_LOGGED_IN)
                ApiResult.PremiumRequired -> setIssue(PlaybackIssue.PREMIUM_REQUIRED)
                ApiResult.NoDevice -> setIssue(PlaybackIssue.NO_DEVICE)
                else -> setIssue(PlaybackIssue.OTHER)
            }
        }
    }

    private fun setIssue(i: PlaybackIssue) = _state.update { it.copy(issue = i, playing = false) }

    fun replay() {
        _state.value.card?.let { play(it) }
    }

    fun togglePlay() {
        val s = _state.value
        val card = s.card ?: return
        viewModelScope.launch {
            if (s.playing) {
                c.playback.pause()
                _state.update { it.copy(playing = false) }
            } else {
                when (c.playback.resume()) {
                    is ApiResult.Ok -> _state.update { it.copy(playing = true) }
                    else -> play(card)
                }
            }
        }
    }

    fun toggleReveal() = _state.update { it.copy(revealed = !it.revealed) }
    fun dismissError() = _state.update { it.copy(error = null, errorDetail = null) }

    fun openInSpotify() {
        _state.value.card?.let { if (it.spotifyId.isNotBlank()) c.playback.openTrackInSpotify(it.spotifyId) }
    }

    fun wakeSpotifyAndRetry() {
        val card = _state.value.card ?: return
        c.playback.launchSpotifyApp()
        viewModelScope.launch {
            delay(3000)
            play(card)
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        _state.update { it.copy(playing = false) }
        c.scope.launch { c.playback.pause() }
    }

    fun reset() {
        stop()
        _state.value = JukeState()
    }

    override fun onCleared() {
        playJob?.cancel()
        super.onCleared()
    }
}

internal fun failReasonRes(r: FailReason): Int = when (r) {
    FailReason.UNKNOWN_QR -> R.string.err_unknown_qr
    FailReason.CARD_NOT_FOUND -> R.string.err_card_not_found
    FailReason.NEEDS_SPOTIFY_LOGIN -> R.string.err_needs_login
    FailReason.NEEDS_CLIENT_ID -> R.string.err_needs_client_id
    FailReason.NETWORK -> R.string.err_network_short
    FailReason.RATE_LIMITED -> R.string.err_rate_limited
    FailReason.DB_UNAVAILABLE -> R.string.err_db_unavailable
    FailReason.DUPLICATE -> R.string.err_duplicate
    FailReason.NO_CARDS_LEFT -> R.string.err_no_cards_left
    FailReason.EDITION_REQUIRED -> R.string.err_edition_required
}

@Composable
fun JukeboxScreen(vm: JukeboxViewModel, container: AppContainer, onExit: () -> Unit, onOpenSettings: () -> Unit) {
    val t = LocalSongTheme.current
    val st by vm.state.collectAsStateWithLifecycle()
    val settings by container.settingsRepo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    var scanner by remember { mutableStateOf(true) }
    var pickerNumber by remember { mutableStateOf<Int?>(null) }

    BackHandler(enabled = scanner) { scanner = false }
    BackHandler(enabled = !scanner) { onExit() }
    LaunchedEffect(st.error) { if (st.error != null) scanner = false }

    Box(Modifier.fillMaxSize()) {
        if (scanner) {
            ScannerScreen(
                torchDefault = settings.torchDefault,
                onCode = { raw -> scanner = false; vm.onCode(raw) },
                onManual = { n, _ -> scanner = false; vm.onManual(n) },
                onClose = { scanner = false },
            )
        } else {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.jukebox_title).uppercase(), Modifier.weight(1f), color = t.neonC, fontSize = 26.sp, fontWeight = FontWeight.Black)
                    RoundIconButton(Icons.Filled.Close, onClick = onExit)
                }
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(16.dp))
                    FlipCard(st.revealed && st.card != null, Modifier.size(width = 230.dp, height = 290.dp)) {
                        st.card?.let { JukeInfo(it) }
                    }
                    Spacer(Modifier.height(18.dp))
                    val card = st.card
                    if (card == null) {
                        Text(stringResource(R.string.jukebox_ready), textAlign = TextAlign.Center, color = t.textSecondaryC, modifier = Modifier.padding(horizontal = 16.dp))
                    } else {
                        Equalizer(st.playing, Modifier.fillMaxWidth().height(56.dp))
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RoundIconButton(if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, size = 68.dp, tint = t.neonC) { vm.togglePlay() }
                            Spacer(Modifier.width(16.dp))
                            RoundIconButton(Icons.Filled.Replay, size = 52.dp) { vm.replay() }
                        }
                        st.issue?.let { issue ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(
                                    when (issue) {
                                        PlaybackIssue.PREMIUM_REQUIRED -> R.string.pb_premium
                                        PlaybackIssue.NO_DEVICE -> R.string.pb_no_device
                                        PlaybackIssue.NOT_LOGGED_IN -> R.string.pb_not_logged_in
                                        PlaybackIssue.NO_TRACK -> R.string.pb_no_track
                                        PlaybackIssue.OTHER -> R.string.pb_other
                                    },
                                ),
                                color = t.accentC, fontWeight = FontWeight.Bold, fontSize = 14.sp, textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (issue != PlaybackIssue.NO_TRACK) NeonButton(stringResource(R.string.open_in_spotify), { vm.openInSpotify() }, Modifier.weight(1f), ButtonStyle.OUTLINE, 46.dp, fontSize = 12)
                                if (issue == PlaybackIssue.NO_DEVICE || issue == PlaybackIssue.OTHER) NeonButton(stringResource(R.string.start_spotify), { vm.wakeSpotifyAndRetry() }, Modifier.weight(1f), ButtonStyle.OUTLINE, 46.dp, fontSize = 12)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        NeonButton(
                            stringResource(if (st.revealed) R.string.hide_song else R.string.reveal_song), { vm.toggleReveal() },
                            Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 50.dp, icon = if (st.revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, fontSize = 14,
                        )
                        if (card.source == CardSource.ORIGINAL) {
                            Spacer(Modifier.height(8.dp))
                            NeonButton(stringResource(R.string.wrong_song), { card.key.substringAfterLast(':').toIntOrNull()?.let { pickerNumber = it } }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 46.dp, icon = Icons.Filled.SwapHoriz, fontSize = 13)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                NeonButton(
                    stringResource(if (st.card == null) R.string.scan_card else R.string.next_scan), { scanner = true },
                    Modifier.fillMaxWidth().padding(vertical = 12.dp), height = 64.dp, icon = Icons.Filled.QrCodeScanner,
                )
            }
            if (st.loading) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = t.neonC) }
            }
        }
    }

    st.error?.let { reason ->
        val needsSettings = reason == FailReason.NEEDS_SPOTIFY_LOGIN || reason == FailReason.NEEDS_CLIENT_ID
        val needsEdition = reason == FailReason.EDITION_REQUIRED
        SongDialog(
            onDismiss = { vm.dismissError() }, title = stringResource(R.string.scan_failed),
            confirmText = if (needsEdition) stringResource(R.string.choose_edition) else if (needsSettings) stringResource(R.string.open_settings) else stringResource(R.string.try_again),
            onConfirm = {
                val n = st.errorDetail?.toIntOrNull()
                vm.dismissError()
                if (needsEdition) pickerNumber = n else if (needsSettings) onOpenSettings() else scanner = true
            },
            dismissText = stringResource(R.string.close),
        ) {
            Text(stringResource(failReasonRes(reason)))
            if (!st.errorDetail.isNullOrBlank()) Text(st.errorDetail.orEmpty(), color = t.textSecondaryC, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    pickerNumber?.let { n ->
        EditionPickerDialog(container, n, onDismiss = { pickerNumber = null }, onPicked = { picked ->
            pickerNumber = null
            if (st.card != null) vm.reresolve() else if (picked != null) vm.onManual(picked)
        })
    }
}

@Composable
private fun JukeInfo(card: SongCard) {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.cardCorner.dp)
    Column(
        Modifier.fillMaxSize().clip(shape).background(t.cardC).border(t.borderWidth.dp + 1.dp, t.neonC, shape).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(120.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(t.cardBackC, t.cardBackEndC))), contentAlignment = Alignment.Center) {
            if (card.coverUrl.isNotBlank()) AsyncImage(card.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(52.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(card.year.toString(), fontSize = 44.sp, fontWeight = FontWeight.Black, color = t.neonC)
        Text(card.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
        Text(card.artist, color = t.textSecondaryC, textAlign = TextAlign.Center, maxLines = 2, fontSize = 14.sp)
    }
}
