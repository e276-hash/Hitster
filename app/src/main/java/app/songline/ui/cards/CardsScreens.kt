package app.songline.ui.cards

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import app.songline.R
import app.songline.core.AppContainer
import app.songline.data.cards.MAX_CARDS_PER_SET
import app.songline.data.cards.PdfExporter
import app.songline.data.cards.QrCodes
import app.songline.data.cards.SpotifyLinks
import app.songline.data.db.CustomCardEntity
import app.songline.data.db.SetWithCount
import app.songline.data.spotify.ApiResult
import app.songline.data.spotify.TrackInfo
import app.songline.theme.LocalSongTheme
import app.songline.ui.components.*
import app.songline.util.Share
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CardsViewModel(private val c: AppContainer) : ViewModel() {
    val sets: StateFlow<List<SetWithCount>> =
        c.cardRepo.observeSets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val dbStatus = c.gamesets.status
    private val _msg = MutableStateFlow<String?>(null)
    val msg: StateFlow<String?> = _msg
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy
    private val _search = MutableStateFlow<List<TrackInfo>?>(null)
    val search: StateFlow<List<TrackInfo>?> = _search

    init { viewModelScope.launch { c.gamesets.ensureLoaded() } }

    fun observeCards(id: String) = c.cardRepo.observeCards(id)
    fun observeSet(id: String) = c.cardRepo.observeSet(id)
    fun clearMsg() { _msg.value = null }
    fun toast(s: String) { _msg.value = s }

    fun createSet(name: String, onDone: (String) -> Unit = {}) = viewModelScope.launch { onDone(c.cardRepo.createSet(name)) }
    fun renameSet(id: String, name: String) = viewModelScope.launch { c.cardRepo.renameSet(id, name) }
    fun deleteSet(id: String) = viewModelScope.launch { c.cardRepo.deleteSet(id) }
    fun deleteCard(id: String) = viewModelScope.launch { c.cardRepo.deleteCard(id) }

    /** @param onResult true = saved, false = set is full */
    fun saveCard(card: CustomCardEntity, isNew: Boolean, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        onResult(c.cardRepo.saveCard(card, isNew))
    }

    fun newCard(setId: String, title: String, artist: String, year: Int, spotifyId: String, cover: String) =
        c.cardRepo.newCard(setId, title, artist, year, spotifyId, cover)

    fun refreshDb() = viewModelScope.launch { _busy.value = true; c.gamesets.refresh(); _busy.value = false }

    fun searchSpotify(q: String, onIssue: (ApiResult<*>) -> Unit) = viewModelScope.launch {
        _busy.value = true
        when (val r = c.spotifyApi.searchTracks(q)) {
            is ApiResult.Ok -> _search.value = r.value
            else -> { _search.value = null; onIssue(r) }
        }
        _busy.value = false
    }

    fun clearSearch() { _search.value = null }

    fun lookupTrack(link: String, onResult: (ApiResult<TrackInfo>?) -> Unit) = viewModelScope.launch {
        val id = SpotifyLinks.extractTrackId(link)
        if (id == null) { onResult(null); return@launch }
        _busy.value = true
        onResult(c.trackRepo.get(id))
        _busy.value = false
    }

    fun importCsv(setId: String, text: String, summary: (Int, Int) -> String) = viewModelScope.launch {
        val r = c.cardRepo.importCsv(setId, text)
        _msg.value = summary(r.imported, r.skipped) + if (r.limitReached) "  (max. $MAX_CARDS_PER_SET)" else ""
    }

    fun exportCsv(setId: String, onText: suspend (String) -> Unit) = viewModelScope.launch { onText(c.cardRepo.exportCsv(setId)) }

    fun exportPdf(ctx: android.content.Context, setId: String, name: String) = viewModelScope.launch {
        _busy.value = true
        runCatching {
            val file = withContext(Dispatchers.Default) { PdfExporter.export(ctx, name, c.cardRepo.cardsOfSet(setId)) }
            Share.file(ctx, file, "application/pdf")
        }.onFailure { _msg.value = it.message }
        _busy.value = false
    }
}

@Composable
fun CardSetsScreen(vm: CardsViewModel, onOpenSet: (String) -> Unit) {
    val t = LocalSongTheme.current
    val sets by vm.sets.collectAsStateWithLifecycle()
    val db by vm.dbStatus.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var showNew by remember { mutableStateOf(false) }

    ScreenColumn {
        SongTopBar(stringResource(R.string.card_management))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { SectionLabel(stringResource(R.string.own_sets)) }
            if (sets.isEmpty()) item {
                SongSurface(Modifier.fillMaxWidth()) { Text(stringResource(R.string.no_sets), Modifier.padding(20.dp), color = t.textSecondaryC) }
            }
            items(sets, key = { it.id }) { s ->
                SongSurface(Modifier.fillMaxWidth(), onClick = { onOpenSet(s.id) }) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.QueueMusic, null, tint = t.neonC, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(stringResource(R.string.cards_count, s.cardCount, MAX_CARDS_PER_SET), color = t.textSecondaryC)
                        }
                        Icon(Icons.Filled.ChevronRight, null, tint = t.textSecondaryC)
                    }
                }
            }
            item { Spacer(Modifier.height(4.dp)); NeonButton(stringResource(R.string.new_set), { showNew = true }, Modifier.fillMaxWidth(), height = 56.dp, icon = Icons.Filled.Add) }

            item { SectionLabel(stringResource(R.string.original_cards)) }
            item {
                SongSurface(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text(
                            if (db.loaded) stringResource(R.string.db_status, db.editions, db.cards) else stringResource(R.string.db_not_loaded),
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.original_cards_info), color = t.textSecondaryC, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item { NeonButton(stringResource(R.string.refresh_db), { vm.refreshDb() }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 52.dp, enabled = !busy, icon = Icons.Filled.Refresh, fontSize = 15) }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
    if (showNew) NameDialog(stringResource(R.string.new_set), "", { showNew = false }) { vm.createSet(it) { id -> onOpenSet(id) } }
}

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    SongDialog(
        onDismiss, title, stringResource(R.string.save),
        { if (name.isNotBlank()) { onOk(name); onDismiss() } }, stringResource(R.string.cancel),
    ) { SongField(name, { name = it }, stringResource(R.string.set_name)) }
}

@Composable
fun CardSetDetailScreen(vm: CardsViewModel, setId: String, onBack: () -> Unit) {
    val t = LocalSongTheme.current
    val ctx = LocalContext.current
    val set by vm.observeSet(setId).collectAsStateWithLifecycle(initialValue = null)
    val cards by vm.observeCards(setId).collectAsStateWithLifecycle(initialValue = emptyList())
    val msg by vm.msg.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<CustomCardEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var qrCard by remember { mutableStateOf<CustomCardEntity?>(null) }
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmCard by remember { mutableStateOf<CustomCardEntity?>(null) }
    val snack = remember { SnackbarHostState() }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(u)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            if (text != null) vm.importCsv(setId, text) { a, b -> ctx.getString(R.string.csv_result, a, b) }
            else vm.toast(ctx.getString(R.string.csv_read_failed))
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u ->
        if (u != null) vm.exportCsv(setId) { text ->
            runCatching { ctx.contentResolver.openOutputStream(u)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } }
            vm.toast(ctx.getString(R.string.csv_exported))
        }
    }
    LaunchedEffect(msg) { msg?.let { snack.showSnackbar(it); vm.clearMsg() } }

    val filtered = remember(cards, query) {
        if (query.isBlank()) cards else cards.filter { it.title.contains(query, true) || it.artist.contains(query, true) || it.year.toString().contains(query) }
    }

    Box(Modifier.fillMaxSize()) {
        ScreenColumn {
            SongTopBar(set?.name ?: "", onBack, actions = {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null, tint = t.textC) }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menu = false; rename = true })
                        DropdownMenuItem(text = { Text(stringResource(R.string.import_csv)) }, leadingIcon = { Icon(Icons.Filled.FileDownload, null) }, onClick = { menu = false; importLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.export_csv)) }, leadingIcon = { Icon(Icons.Filled.FileUpload, null) }, onClick = { menu = false; exportLauncher.launch("songline_${set?.name ?: "set"}.csv") })
                        DropdownMenuItem(text = { Text(stringResource(R.string.print_pdf)) }, leadingIcon = { Icon(Icons.Filled.PictureAsPdf, null) }, onClick = { menu = false; vm.exportPdf(ctx, setId, set?.name ?: "set") })
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete_set)) }, leadingIcon = { Icon(Icons.Filled.Delete, null) }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            })
            Column(Modifier.padding(horizontal = 16.dp)) {
                SongField(query, { query = it }, stringResource(R.string.search_cards), trailing = { Icon(Icons.Filled.Search, null) })
                Text(stringResource(R.string.cards_count, cards.size, MAX_CARDS_PER_SET), color = t.textSecondaryC, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp))
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = t.neonC)
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cards.isEmpty()) item { Text(stringResource(R.string.no_cards), color = t.textSecondaryC, modifier = Modifier.padding(16.dp)) }
                items(filtered, key = { it.id }) { c ->
                    SongSurface(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(t.cardBackC), contentAlignment = Alignment.Center) {
                                if (c.coverUrl.isNotBlank()) AsyncImage(c.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                else Icon(Icons.Filled.MusicNote, null, tint = t.textC)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.title, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(c.artist, color = t.textSecondaryC, maxLines = 1, fontSize = 13.sp)
                                Text(c.year.toString(), color = t.neonC, fontWeight = FontWeight.Black)
                            }
                            IconButton(onClick = { qrCard = c }) { Icon(Icons.Filled.QrCode2, null, tint = t.textC) }
                            IconButton(onClick = { editing = c }) { Icon(Icons.Filled.Edit, null, tint = t.textC) }
                            IconButton(onClick = { confirmCard = c }) { Icon(Icons.Filled.Delete, null, tint = t.textSecondaryC) }
                        }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
            Box(Modifier.padding(16.dp)) {
                NeonButton(stringResource(R.string.add_card), { adding = true }, Modifier.fillMaxWidth(), height = 56.dp, icon = Icons.Filled.Add, enabled = cards.size < MAX_CARDS_PER_SET)
            }
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 90.dp))
    }

    if (adding || editing != null) {
        CardEditorDialog(vm, setId, editing, onDismiss = { adding = false; editing = null })
    }
    qrCard?.let { QrDialog(it, onDismiss = { qrCard = null }) }
    if (rename) NameDialog(stringResource(R.string.rename), set?.name.orEmpty(), { rename = false }) { vm.renameSet(setId, it) }
    if (confirmDelete) SongDialog({ confirmDelete = false }, stringResource(R.string.delete_set), stringResource(R.string.delete), { vm.deleteSet(setId); confirmDelete = false; onBack() }, stringResource(R.string.cancel)) {
        Text(stringResource(R.string.delete_set_confirm, set?.name.orEmpty()))
    }
    confirmCard?.let { c ->
        SongDialog({ confirmCard = null }, stringResource(R.string.delete_card), stringResource(R.string.delete), { vm.deleteCard(c.id); confirmCard = null }, stringResource(R.string.cancel)) {
            Text("${c.title} – ${c.artist}")
        }
    }
}

@Composable
fun CardEditorDialog(vm: CardsViewModel, setId: String, existing: CustomCardEntity?, onDismiss: () -> Unit) {
    val t = LocalSongTheme.current
    val ctx = LocalContext.current
    val busy by vm.busy.collectAsStateWithLifecycle()
    val results by vm.search.collectAsStateWithLifecycle()
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var artist by remember { mutableStateOf(existing?.artist.orEmpty()) }
    var year by remember { mutableStateOf(existing?.year?.toString().orEmpty()) }
    var link by remember { mutableStateOf(existing?.spotifyId?.let { if (it.isBlank()) "" else "https://open.spotify.com/track/$it" }.orEmpty()) }
    var cover by remember { mutableStateOf(existing?.coverUrl.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }

    fun issueText(r: ApiResult<*>?): String = when (r) {
        null -> ctx.getString(R.string.err_bad_link)
        ApiResult.NotLoggedIn, ApiResult.NoClientId -> ctx.getString(R.string.err_spotify_login)
        ApiResult.RateLimited -> ctx.getString(R.string.err_rate_limited)
        is ApiResult.Failure -> ctx.getString(R.string.err_network, r.message)
        else -> ctx.getString(R.string.err_generic)
    }

    DisposableEffect(Unit) { onDispose { vm.clearSearch() } }

    SongDialog(
        onDismiss = onDismiss,
        title = stringResource(if (existing == null) R.string.add_card else R.string.edit_card),
        confirmText = stringResource(R.string.save),
        onConfirm = {
            val y = year.trim().toIntOrNull()
            val id = if (link.isBlank()) "" else SpotifyLinks.extractTrackId(link)
            when {
                title.isBlank() -> error = ctx.getString(R.string.err_title)
                y == null || y !in 1000..2100 -> error = ctx.getString(R.string.err_year)
                id == null -> error = ctx.getString(R.string.err_bad_link)
                else -> {
                    val card = existing?.copy(title = title.trim(), artist = artist.trim(), year = y, spotifyId = id, coverUrl = cover.trim())
                        ?: vm.newCard(setId, title, artist, y, id, cover)
                    vm.saveCard(card, existing == null) { ok -> if (ok) onDismiss() else error = ctx.getString(R.string.err_set_full) }
                }
            }
        },
        dismissText = stringResource(R.string.cancel),
    ) {
        // --- Spotify search
        SongField(query, { query = it }, stringResource(R.string.spotify_search), trailing = {
            IconButton(onClick = { if (query.isNotBlank()) vm.searchSpotify(query) { r -> error = issueText(r) } }) { Icon(Icons.Filled.Search, null, tint = t.neonC) }
        })
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), color = t.neonC)
        results?.let { list ->
            Column(Modifier.padding(top = 6.dp)) {
                list.forEach { r ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            title = r.title; artist = r.artist; year = r.year.toString(); cover = r.coverUrl
                            link = "https://open.spotify.com/track/${r.id}"; vm.clearSearch()
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(r.coverUrl, null, Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
                        Spacer(Modifier.width(10.dp))
                        Column { Text(r.title, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 14.sp); Text("${r.artist} · ${r.year}", color = t.textSecondaryC, maxLines = 1, fontSize = 12.sp) }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        SongField(title, { title = it }, stringResource(R.string.song_title))
        Spacer(Modifier.height(8.dp))
        SongField(artist, { artist = it }, stringResource(R.string.artist))
        Spacer(Modifier.height(8.dp))
        SongField(year, { year = it.filter { c -> c.isDigit() }.take(4) }, stringResource(R.string.release_year), keyboardType = KeyboardType.Number)
        Text(stringResource(R.string.year_hint), color = t.textSecondaryC, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
        Spacer(Modifier.height(8.dp))
        SongField(link, { link = it }, stringResource(R.string.spotify_link), trailing = {
            IconButton(onClick = { vm.lookupTrack(link) { r ->
                when (r) {
                    is ApiResult.Ok -> { title = r.value.title; artist = r.value.artist; year = r.value.year.toString(); cover = r.value.coverUrl; error = null }
                    else -> error = issueText(r)
                }
            } }) { Icon(Icons.Filled.CloudDownload, null, tint = t.neonC) }
        })
        Spacer(Modifier.height(8.dp))
        SongField(cover, { cover = it }, stringResource(R.string.cover_url))
        error?.let { Text(it, color = t.accentC, modifier = Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun QrDialog(card: CustomCardEntity, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val bmp = remember(card.id) { QrCodes.bitmap(QrCodes.customContent(card.id), 800) }
    SongDialog(onDismiss, "${card.title}", stringResource(R.string.share), { Share.bitmap(ctx, bmp, "songline_${card.id}") }, stringResource(R.string.close)) {
        Image(bmp.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.qr_hint, card.id), fontSize = 12.sp)
    }
}
