package app.songline.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import app.songline.R
import app.songline.core.AppContainer
import app.songline.data.settings.AppSettings
import app.songline.game.*
import app.songline.theme.LocalSongTheme
import app.songline.ui.components.*
import app.songline.ui.settings.EditionPickerDialog
import kotlinx.coroutines.flow.collect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun GameScreen(vm: GameViewModel, container: AppContainer, onExit: () -> Unit, onOpenSettings: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val settings by container.settingsRepo.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    var scanner by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    var pickerNumber by remember { mutableStateOf<Int?>(null) }

    // game state was cleared (e.g. process restart) -> nothing to show
    LaunchedEffect(st.active) { if (!st.active && !scanner) onExit() }

    BackHandler(enabled = !scanner) { confirmExit = true }
    BackHandler(enabled = scanner) { scanner = false; vm.cancelBuy() }

    // errors from scan -> close scanner and show dialog
    LaunchedEffect(st.error) { if (st.error != null) scanner = false }

    Box(Modifier.fillMaxSize()) {
        if (scanner) {
            ScannerScreen(
                torchDefault = settings.torchDefault,
                onCode = { raw -> scanner = false; vm.onCode(raw) },
                onManual = { n, sku -> scanner = false; vm.onManual(n, sku) },
                onClose = { scanner = false; vm.cancelBuy() },
            )
        } else if (st.phase == Phase.FINISHED) {
            WinnerPhase(st, onExit)
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                GameHeader(st, onClose = { confirmExit = true })
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (st.phase) {
                        Phase.SCAN -> ScanPhase(st, vm, onScan = { scanner = true })
                        Phase.PLACE -> PlacePhase(st, vm, settings, onWrongSong = { pickerNumber = it })
                        Phase.REVEAL -> RevealPhase(st, vm, onWrongSong = { pickerNumber = it })
                        Phase.FINISHED -> Unit
                    }
                    if (st.loading) LoadingOverlay()
                }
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
            Text(
                stringResource(
                    when (reason) {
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
                    },
                ),
            )
            if (!st.errorDetail.isNullOrBlank()) Text(st.errorDetail.orEmpty(), color = LocalSongTheme.current.textSecondaryC, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
    pickerNumber?.let { n ->
        EditionPickerDialog(container, n, onDismiss = { pickerNumber = null }, onPicked = { picked ->
            pickerNumber = null
            if (st.current != null) vm.reresolveCurrent() else if (picked != null) vm.onManual(picked, null)
        })
    }
    if (confirmExit) SongDialog(
        { confirmExit = false }, stringResource(R.string.quit_game), stringResource(R.string.quit), { confirmExit = false; onExit() }, stringResource(R.string.cancel),
    ) { Text(stringResource(R.string.quit_game_confirm)) }
}

@Composable
private fun LoadingOverlay() {
    val t = LocalSongTheme.current
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(color = t.neonC)
    }
}

@Composable
private fun GameHeader(st: GameUiState, onClose: () -> Unit) {
    val t = LocalSongTheme.current
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (st.startPhase) stringResource(R.string.start_card_for) else stringResource(R.string.turn_of),
                    color = t.textSecondaryC, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                )
                Text(st.player?.name.orEmpty().uppercase(), color = t.neonC, fontSize = 30.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
            st.player?.let { p ->
                if (st.config?.tokensEnabled == true) TokenBadge(p.tokens)
            }
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Icons.Filled.Close, onClick = onClose)
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(st.players, key = { it.id }) { p ->
                val cur = p.id == st.player?.id
                Row(
                    Modifier.clip(RoundedCornerShape(t.buttonCorner.dp)).background(if (cur) t.neonC.copy(alpha = 0.22f) else t.cardC.copy(alpha = 0.7f))
                        .border(if (cur) 2.dp else 1.dp, if (cur) t.neonC else t.borderC, RoundedCornerShape(t.buttonCorner.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(p.name, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("${p.timeline.size}/${st.target}", color = t.neonC, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun TokenBadge(tokens: Int) {
    val t = LocalSongTheme.current
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(t.accentC.copy(alpha = 0.2f)).border(1.5.dp, t.accentC, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Stars, null, tint = t.accentC, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(tokens.toString(), fontWeight = FontWeight.Black, color = t.accentC)
    }
}

// ============================================================================ SCAN

@Composable
private fun ScanPhase(st: GameUiState, vm: GameViewModel, onScan: () -> Unit) {
    val t = LocalSongTheme.current
    val player = st.player ?: return
    val canDraw = st.config?.setIds?.isNotEmpty() == true
    val tokens = st.config?.tokensEnabled == true
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        if (!st.startPhase && player.timeline.isNotEmpty()) {
            Text(stringResource(R.string.your_timeline), color = t.textSecondaryC, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Start).padding(start = 4.dp))
            TimelineRow(player.timeline, Modifier.fillMaxWidth())
        } else Spacer(Modifier.height(20.dp))
        FlipCard(false, Modifier.size(width = 190.dp, height = 250.dp)) {}
        Spacer(Modifier.height(20.dp))
        Text(
            if (st.startPhase) stringResource(R.string.scan_start_hint) else stringResource(R.string.scan_card_hint),
            textAlign = TextAlign.Center, color = t.textSecondaryC, modifier = Modifier.padding(horizontal = 12.dp),
        )
        Spacer(Modifier.height(16.dp))
        NeonButton(stringResource(R.string.scan_card), onScan, Modifier.fillMaxWidth(), height = 66.dp, icon = Icons.Filled.QrCodeScanner, fontSize = 20)
        if (canDraw) {
            Spacer(Modifier.height(10.dp))
            NeonButton(stringResource(R.string.draw_random), { vm.drawRandom() }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 54.dp, icon = Icons.Filled.Casino, fontSize = 16)
        }
        if (tokens && !st.startPhase) {
            Spacer(Modifier.height(10.dp))
            NeonButton(
                stringResource(R.string.buy_card, BUY_COST), { vm.startBuy(); onScan() }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 54.dp,
                enabled = player.tokens >= BUY_COST, icon = Icons.Filled.ShoppingCart, fontSize = 15,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
    // opening scanner for purchase: startBuy sets the flag then onScan is called (above)
}

// ============================================================================ PLACE

@Composable
private fun PlacePhase(st: GameUiState, vm: GameViewModel, settings: AppSettings, onWrongSong: (Int) -> Unit) {
    val t = LocalSongTheme.current
    val ctx = LocalContext.current
    val player = st.player ?: return
    val card = st.current ?: return

    // "flip phone" mode: hide everything until the phone was placed face down once, then picked up again
    var stage by remember(card.key) { mutableIntStateOf(if (settings.flipPhone) 0 else 2) }
    var hasSensor by remember { mutableStateOf(true) }
    if (settings.flipPhone && stage < 2) {
        LaunchedEffect(card.key) {
            var any = false
            faceDownFlow(ctx).collect { down ->
                any = true
                if (down && stage == 0) stage = 1
                else if (!down && stage == 1) stage = 2
            }
            if (!any) { hasSensor = false; stage = 2 }
        }
        FlipOverlay(stage, st.playing)
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        PlayerBar(st, vm)
        Text(stringResource(R.string.place_hint), color = t.textSecondaryC, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        TimelineRow(player.timeline, Modifier.fillMaxWidth(), selectedSlot = st.slot, interactive = true, onSelectSlot = { vm.selectSlot(it); ctxTap(vm) })
        if (st.isExpert) {
            SongField(st.yearGuess, vm::setYearGuess, stringResource(R.string.your_year_guess), keyboardType = KeyboardType.Number, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(8.dp))
        }
        NeonButton(stringResource(R.string.check_answer), { vm.confirmPlacement() }, Modifier.fillMaxWidth().padding(horizontal = 4.dp), height = 62.dp, enabled = st.slot != null, icon = Icons.Filled.Check)
        if (st.config?.tokensEnabled == true) {
            Spacer(Modifier.height(10.dp))
            NeonButton(stringResource(R.string.skip_song), { vm.skipSong() }, Modifier.fillMaxWidth().padding(horizontal = 4.dp), ButtonStyle.OUTLINE, 50.dp, enabled = player.tokens >= 1, icon = Icons.Filled.SkipNext, fontSize = 14)
        }
        if (card.source == CardSource.ORIGINAL) {
            Spacer(Modifier.height(10.dp))
            NeonButton(stringResource(R.string.wrong_song), { card.key.substringAfterLast(':').toIntOrNull()?.let(onWrongSong) }, Modifier.fillMaxWidth().padding(horizontal = 4.dp), ButtonStyle.OUTLINE, 46.dp, icon = Icons.Filled.SwapHoriz, fontSize = 13)
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun ctxTap(vm: GameViewModel) = Unit

@Composable
private fun FlipOverlay(stage: Int, playing: Boolean) {
    val t = LocalSongTheme.current
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Filled.ScreenRotation, null, tint = t.neonC, modifier = Modifier.size(84.dp))
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(if (stage == 0) R.string.flip_put_down else R.string.flip_pick_up),
            fontSize = 24.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, color = t.textC,
        )
        Spacer(Modifier.height(12.dp))
        Equalizer(playing, Modifier.fillMaxWidth().height(70.dp))
    }
}

@Composable
private fun PlayerBar(st: GameUiState, vm: GameViewModel) {
    val t = LocalSongTheme.current
    SongSurface(Modifier.fillMaxWidth().padding(vertical = 8.dp), glowColor = if (st.playing) t.neonC else null) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, size = 56.dp, tint = t.neonC) { vm.togglePlay() }
                Spacer(Modifier.width(10.dp))
                RoundIconButton(Icons.Filled.Replay, size = 44.dp) { vm.replay() }
                Spacer(Modifier.width(14.dp))
                Equalizer(st.playing, Modifier.weight(1f).height(56.dp))
            }
            st.playbackIssue?.let { issue ->
                Spacer(Modifier.height(10.dp))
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
                    color = t.accentC, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (issue != PlaybackIssue.NO_TRACK) NeonButton(stringResource(R.string.open_in_spotify), { vm.openInSpotify() }, Modifier.weight(1f), ButtonStyle.OUTLINE, 46.dp, fontSize = 12)
                    if (issue == PlaybackIssue.NO_DEVICE || issue == PlaybackIssue.OTHER) NeonButton(stringResource(R.string.start_spotify), { vm.wakeSpotifyAndRetry() }, Modifier.weight(1f), ButtonStyle.OUTLINE, 46.dp, fontSize = 12)
                }
            }
        }
    }
}

@Composable
internal fun Equalizer(active: Boolean, modifier: Modifier = Modifier) {
    val t = LocalSongTheme.current
    val tr = rememberInfiniteTransition(label = "eq")
    val ph by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "eqPh")
    Canvas(modifier) {
        val bars = 28
        val gap = 4.dp.toPx()
        val w = (size.width - gap * (bars - 1)) / bars
        for (i in 0 until bars) {
            val k = if (active && t.animations) abs(sin((2.0 * PI * ph * 2 + i * 0.7).toFloat())) * (0.55f + 0.45f * abs(sin(i * 1.9f))) else 0.12f + 0.1f * abs(sin(i * 0.9f))
            val h = size.height * (0.12f + 0.88f * k)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(t.neonC, t.accentC), startY = size.height - h, endY = size.height),
                topLeft = Offset(i * (w + gap), (size.height - h) / 2f), size = Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2f),
            )
        }
    }
}

// ============================================================================ REVEAL

@Composable
private fun RevealPhase(st: GameUiState, vm: GameViewModel, onWrongSong: (Int) -> Unit) {
    val t = LocalSongTheme.current
    val player = st.player ?: return
    val card = st.current ?: return
    var flipped by remember(card.key) { mutableStateOf(false) }
    var yearDialog by remember { mutableStateOf(false) }
    LaunchedEffect(card.key) { kotlinx.coroutines.delay(250); flipped = true }
    val correct = st.placementCorrect
    val good = Color(0xFF2EE66B)
    val bad = Color(0xFFFF3B4E)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(6.dp))
        FlipCard(flipped, Modifier.size(width = 250.dp, height = 300.dp)) { RevealFront(card) }
        Spacer(Modifier.height(10.dp))
        if (flipped) {
            val label = when {
                st.startPhase -> stringResource(R.string.result_start)
                st.forcedCorrect -> stringResource(R.string.result_bought)
                correct -> stringResource(R.string.result_correct)
                else -> stringResource(R.string.result_wrong)
            }
            Text(label, fontSize = 26.sp, fontWeight = FontWeight.Black, color = if (correct) good else bad, textAlign = TextAlign.Center)
            if (card.origin.isNotBlank() && card.source == CardSource.ORIGINAL) Text(card.origin, color = t.textSecondaryC, fontSize = 12.sp)
            if (st.isExpert && !st.startPhase && !st.forcedCorrect && st.yearGuess.isNotBlank()) {
                Text(
                    stringResource(if (st.exactYear) R.string.year_guess_exact else R.string.year_guess_off, st.yearGuess),
                    color = if (st.exactYear) good else t.textSecondaryC, fontWeight = FontWeight.Bold,
                )
            }
            if (!st.startPhase && !st.forcedCorrect) {
                TimelineRow(player.timeline, Modifier.fillMaxWidth(), revealCard = card, revealSlot = st.slot, revealOk = correct)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (st.config?.tokensEnabled == true && !st.startPhase) {
                    NeonButton(
                        stringResource(if (st.bonusAwarded) R.string.bonus_given else R.string.bonus_title_artist), { vm.awardBonus() },
                        Modifier.weight(1f), ButtonStyle.OUTLINE, 52.dp, enabled = !st.bonusAwarded, icon = Icons.Filled.Stars, fontSize = 11,
                    )
                }
                NeonButton(stringResource(R.string.fix_year), { yearDialog = true }, Modifier.weight(1f), ButtonStyle.OUTLINE, 52.dp, icon = Icons.Filled.Edit, fontSize = 11)
            }
            if (card.source == CardSource.ORIGINAL) {
                Spacer(Modifier.height(8.dp))
                NeonButton(stringResource(R.string.wrong_song), { card.key.substringAfterLast(':').toIntOrNull()?.let(onWrongSong) }, Modifier.fillMaxWidth().padding(horizontal = 4.dp), ButtonStyle.OUTLINE, 46.dp, icon = Icons.Filled.SwapHoriz, fontSize = 13)
            }
            Spacer(Modifier.height(10.dp))
            NeonButton(stringResource(R.string.next), { vm.next() }, Modifier.fillMaxWidth().padding(horizontal = 4.dp), height = 62.dp, icon = Icons.Filled.ArrowForward)
        }
        Spacer(Modifier.height(20.dp))
    }

    if (yearDialog) {
        var y by remember { mutableStateOf(card.year.toString()) }
        SongDialog(
            { yearDialog = false }, stringResource(R.string.fix_year), stringResource(R.string.save),
            { y.toIntOrNull()?.takeIf { it in 1000..2100 }?.let { vm.changeYear(it); yearDialog = false } }, stringResource(R.string.cancel),
        ) {
            Text(stringResource(R.string.fix_year_hint), fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            SongField(y, { y = it.filter { c -> c.isDigit() }.take(4) }, stringResource(R.string.release_year), keyboardType = KeyboardType.Number)
        }
    }
}

@Composable
private fun RevealFront(card: SongCard) {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.cardCorner.dp)
    Column(
        Modifier.fillMaxSize().clip(shape).background(t.cardC).border(t.borderWidth.dp + 1.dp, t.neonC, shape).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(130.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(t.cardBackC, t.cardBackEndC))), contentAlignment = Alignment.Center) {
            if (card.coverUrl.isNotBlank()) AsyncImage(card.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(Icons.Filled.MusicNote, null, tint = Color.White, modifier = Modifier.size(56.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(card.year.toString(), fontSize = 46.sp, fontWeight = FontWeight.Black, color = t.neonC)
        Text(card.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
        Text(card.artist, color = t.textSecondaryC, textAlign = TextAlign.Center, maxLines = 2, fontSize = 14.sp)
    }
}

// ============================================================================ WINNER

@Composable
private fun WinnerPhase(st: GameUiState, onExit: () -> Unit) {
    val t = LocalSongTheme.current
    val ranking = st.players.sortedByDescending { it.timeline.size }
    val winner = st.players.firstOrNull { it.id == st.winnerId } ?: ranking.first()
    Box(Modifier.fillMaxSize()) {
        if (t.animations) Confetti(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(30.dp))
            Icon(Icons.Filled.EmojiEvents, null, tint = t.accentC, modifier = Modifier.size(96.dp))
            Text(stringResource(R.string.winner), color = t.textSecondaryC, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(winner.name.uppercase(), color = t.neonC, fontSize = 40.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ranking.forEachIndexed { i, p ->
                    SongSurface(Modifier.fillMaxWidth(), glowColor = if (p.id == winner.id) t.neonC else null) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}.", fontWeight = FontWeight.Black, fontSize = 22.sp, color = t.neonC, modifier = Modifier.width(40.dp))
                            Text(p.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1)
                            Text(stringResource(R.string.cards_n, p.timeline.size), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            NeonButton(stringResource(R.string.back_to_menu), onExit, Modifier.fillMaxWidth(), height = 62.dp, icon = Icons.Filled.Home)
        }
    }
}

@Composable
private fun Confetti(modifier: Modifier) {
    val t = LocalSongTheme.current
    val parts = remember { List(70) { i -> val r = Random(i * 31 + 7); floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    val tr = rememberInfiniteTransition(label = "confetti")
    val tm by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "ct")
    val colors = listOf(t.neonC, t.accentC, t.primaryC, t.secondaryC, Color.White)
    Canvas(modifier) {
        parts.forEachIndexed { i, p ->
            val prog = (tm * (1 + (p[3] * 2).toInt()) + p[1]) % 1f
            val x = p[0] * size.width + sin(prog * 12f + p[2] * 6f) * 24.dp.toPx()
            val y = prog * (size.height + 40.dp.toPx()) - 20.dp.toPx()
            drawRect(colors[i % colors.size].copy(alpha = 0.85f), Offset(x, y), Size((6 + 6 * p[2]).dp.toPx(), (10 + 8 * p[3]).dp.toPx()))
        }
    }
}
