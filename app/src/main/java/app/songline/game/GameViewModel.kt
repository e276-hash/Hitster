package app.songline.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.songline.core.AppContainer
import app.songline.data.settings.AppSettings
import app.songline.data.settings.PlaybackMode
import app.songline.data.spotify.ApiResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val BUY_COST = 3

class GameViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(GameUiState())
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    private var settings = AppSettings()
    private var playJob: Job? = null

    init {
        viewModelScope.launch { c.settingsRepo.settings.collect { settings = it } }
    }

    // ---------------------------------------------------------------- game lifecycle

    fun startGame(cfg: GameConfig) {
        stopPlayback()
        val players = cfg.playerNames.mapIndexed { i, n ->
            Player(i, n, emptyList(), if (cfg.tokensEnabled) cfg.startTokens else 0)
        }
        _state.value = GameUiState(active = true, config = cfg, players = players, startPhase = true, phase = Phase.SCAN)
    }

    fun endGame() {
        stopPlayback()
        _state.value = GameUiState()
    }

    // ---------------------------------------------------------------- card acquisition

    fun onCode(raw: String) = launchResolve { c.resolver.resolve(raw) }

    fun onManual(number: Int, sku: String?) = launchResolve { c.resolver.resolveOriginal(number, sku, null) }

    fun drawRandom() = launchResolve {
        val s = _state.value
        val pool = c.resolver.run {
            c.cardRepo.cardsOfSets(s.config?.setIds.orEmpty()).map { fromEntity(it) }
        }.filter { it.key !in s.usedKeys && (it.spotifyId.isBlank() || it.spotifyId !in s.usedSongs) }
            .distinctBy { it.spotifyId.ifBlank { it.key } }
        if (pool.isEmpty()) Resolution.Fail(FailReason.NO_CARDS_LEFT) else Resolution.Ok(pool.random())
    }

    private fun launchResolve(block: suspend () -> Resolution) {
        val s = _state.value
        if (s.loading || s.phase != Phase.SCAN) return
        _state.update { it.copy(loading = true, error = null, errorDetail = null) }
        viewModelScope.launch {
            val res = try {
                block()
            } catch (e: Exception) {
                Resolution.Fail(FailReason.NETWORK, e.message)
            }
            applyResolution(res)
        }
    }

    private fun applyResolution(res: Resolution) {
        when (res) {
            is Resolution.Fail -> _state.update {
                it.copy(loading = false, error = res.reason, errorDetail = res.detail, buying = false)
            }
            is Resolution.Ok -> {
                val card = res.card
                val s = _state.value
                val player = s.player ?: return
                if (card.key in s.usedKeys) {
                    _state.update { it.copy(loading = false, error = FailReason.DUPLICATE, buying = false) }
                    return
                }
                c.sound.scan()
                c.vibrate()
                when {
                    s.buying -> {
                        updatePlayer(player.id) { it.copy(tokens = (it.tokens - BUY_COST).coerceAtLeast(0)) }
                        _state.update {
                            it.copy(
                                loading = false, current = card, usedKeys = it.usedKeys + card.key, usedSongs = it.usedSongs + card.spotifyId,
                                phase = Phase.REVEAL, forcedCorrect = true, slot = null, yearGuess = "",
                                bonusAwarded = false, buying = false,
                            )
                        }
                        startPlayback(card)
                    }
                    s.startPhase -> _state.update {
                        it.copy(
                            loading = false, current = card, usedKeys = it.usedKeys + card.key, usedSongs = it.usedSongs + card.spotifyId,
                            phase = Phase.REVEAL, forcedCorrect = true, slot = null, yearGuess = "",
                            bonusAwarded = false,
                        )
                    }
                    else -> {
                        _state.update {
                            it.copy(
                                loading = false, current = card, usedKeys = it.usedKeys + card.key, usedSongs = it.usedSongs + card.spotifyId,
                                phase = Phase.PLACE, forcedCorrect = false, slot = null, yearGuess = "",
                                bonusAwarded = false,
                            )
                        }
                        startPlayback(card)
                    }
                }
            }
        }
    }

    /** After the user picked another edition: look the current original card up again. */
    fun reresolveCurrent() {
        val card = _state.value.current ?: return
        if (card.source != CardSource.ORIGINAL) return
        val number = card.key.substringAfterLast(':').toIntOrNull() ?: return
        _state.update { it.copy(loading = true) }
        viewModelScope.launch {
            when (val r = c.resolver.resolveOriginal(number)) {
                is Resolution.Ok -> {
                    _state.update { it.copy(loading = false, current = r.card, usedKeys = it.usedKeys - card.key + r.card.key, usedSongs = it.usedSongs - card.spotifyId + r.card.spotifyId) }
                    if (_state.value.phase == Phase.PLACE) startPlayback(r.card)
                }
                is Resolution.Fail -> _state.update { it.copy(loading = false, error = r.reason, errorDetail = r.detail) }
            }
        }
    }

    fun dismissError() = _state.update { it.copy(error = null, errorDetail = null) }

    // ---------------------------------------------------------------- turn actions

    fun selectSlot(i: Int) = _state.update { it.copy(slot = i) }

    fun setYearGuess(v: String) = _state.update { it.copy(yearGuess = v.filter { ch -> ch.isDigit() }.take(4)) }

    fun confirmPlacement() {
        val s = _state.value
        if (s.phase != Phase.PLACE || s.slot == null) return
        _state.update { it.copy(phase = Phase.REVEAL) }
        if (_state.value.placementCorrect) c.sound.correct() else c.sound.wrong()
    }

    fun awardBonus() {
        val s = _state.value
        val p = s.player ?: return
        if (s.bonusAwarded || s.config?.tokensEnabled != true || s.startPhase) return
        updatePlayer(p.id) { it.copy(tokens = it.tokens + 1) }
        _state.update { it.copy(bonusAwarded = true) }
    }

    fun changeYear(newYear: Int) {
        val card = _state.value.current ?: return
        _state.update { it.copy(current = card.copy(year = newYear)) }
        viewModelScope.launch {
            if (card.customId != null) c.cardRepo.setYear(card.customId, newYear)
            else c.trackRepo.setYearOverride(card.spotifyId, newYear)
        }
    }

    fun skipSong() {
        val s = _state.value
        val p = s.player ?: return
        val card = s.current ?: return
        if (p.tokens < 1 || s.phase != Phase.PLACE) return
        stopPlayback()
        updatePlayer(p.id) { it.copy(tokens = it.tokens - 1) }
        _state.update {
            it.copy(
                phase = Phase.SCAN, current = null, slot = null, yearGuess = "",
                usedKeys = it.usedKeys - card.key, usedSongs = it.usedSongs - card.spotifyId, playbackIssue = null, playing = false,
            )
        }
    }

    fun startBuy() {
        val s = _state.value
        val p = s.player ?: return
        if (s.phase == Phase.SCAN && !s.startPhase && p.tokens >= BUY_COST) _state.update { it.copy(buying = true) }
    }

    fun cancelBuy() = _state.update { it.copy(buying = false) }

    fun next() {
        val s = _state.value
        val card = s.current ?: return
        val player = s.player ?: return
        if (s.phase != Phase.REVEAL) return
        stopPlayback()
        val correct = s.placementCorrect
        var timeline = player.timeline
        if (correct) {
            val slot = s.slot
            val idx = if (s.forcedCorrect || slot == null) GameRules.sortedInsertIndex(timeline, card.year)
            else slot.coerceIn(0, timeline.size)
            timeline = timeline.toMutableList().apply { add(idx, card) }
        }
        var tokens = player.tokens
        if (correct && !s.startPhase && !s.forcedCorrect && s.isExpert && s.exactYear && s.config?.tokensEnabled == true) tokens += 1
        val updated = player.copy(timeline = timeline, tokens = tokens)
        val players = s.players.map { if (it.id == updated.id) updated else it }

        if (!s.startPhase && updated.timeline.size >= s.target) {
            _state.update {
                it.copy(
                    players = players, phase = Phase.FINISHED, winnerId = updated.id, current = null,
                    slot = null, playing = false, playbackIssue = null,
                )
            }
            c.sound.win()
            return
        }
        var nextIdx = (s.currentIndex + 1) % players.size
        var startPhase = s.startPhase
        if (s.startPhase && s.currentIndex + 1 >= players.size) {
            startPhase = false
            nextIdx = 0
        }
        _state.update {
            it.copy(
                players = players, currentIndex = nextIdx, startPhase = startPhase, phase = Phase.SCAN,
                current = null, slot = null, yearGuess = "", forcedCorrect = false, bonusAwarded = false,
                buying = false, playing = false, playbackIssue = null,
            )
        }
    }

    // ---------------------------------------------------------------- playback

    private fun updatePlayer(id: Int, f: (Player) -> Player) {
        _state.update { st -> st.copy(players = st.players.map { if (it.id == id) f(it) else it }) }
    }

    private fun startPlayback(card: SongCard) {
        playJob?.cancel()
        _state.update { it.copy(playbackIssue = null, playing = false) }
        if (card.spotifyId.isBlank()) {
            _state.update { it.copy(playbackIssue = PlaybackIssue.NO_TRACK) }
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

    private fun setIssue(i: PlaybackIssue) = _state.update { it.copy(playbackIssue = i, playing = false) }

    fun replay() {
        _state.value.current?.let { startPlayback(it) }
    }

    fun togglePlay() {
        val s = _state.value
        val card = s.current ?: return
        viewModelScope.launch {
            if (s.playing) {
                c.playback.pause()
                _state.update { it.copy(playing = false) }
            } else {
                when (c.playback.resume()) {
                    is ApiResult.Ok -> _state.update { it.copy(playing = true) }
                    else -> startPlayback(card)
                }
            }
        }
    }

    fun openInSpotify() {
        _state.value.current?.let { if (it.spotifyId.isNotBlank()) c.playback.openTrackInSpotify(it.spotifyId) }
    }

    fun wakeSpotifyAndRetry() {
        val card = _state.value.current ?: return
        c.playback.launchSpotifyApp()
        viewModelScope.launch {
            delay(3000)
            startPlayback(card)
        }
    }

    private fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        _state.update { it.copy(playing = false) }
        c.scope.launch { c.playback.pause() }
    }

    override fun onCleared() {
        playJob?.cancel()
        super.onCleared()
    }
}
