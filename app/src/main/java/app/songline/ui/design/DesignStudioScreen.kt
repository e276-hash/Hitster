package app.songline.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.songline.R
import app.songline.core.AppContainer
import app.songline.theme.*
import app.songline.ui.components.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

class DesignViewModel(private val c: AppContainer) : ViewModel() {
    private val _draft = MutableStateFlow(ThemePresets.ORIGINAL)
    val draft: StateFlow<ThemeSpec> = _draft
    val custom: StateFlow<List<ThemeSpec>> =
        c.themeRepo.custom.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val active: StateFlow<ThemeSpec> =
        c.themeRepo.active.stateIn(viewModelScope, SharingStarted.Eagerly, ThemePresets.ORIGINAL)

    init {
        viewModelScope.launch { _draft.value = c.themeRepo.active.first() }
    }

    fun edit(f: (ThemeSpec) -> ThemeSpec) = _draft.update(f)
    fun load(spec: ThemeSpec) { _draft.value = spec }
    fun reset() { _draft.value = active.value }
    fun apply() = viewModelScope.launch { c.themeRepo.apply(_draft.value) }
    fun saveAs(name: String) = viewModelScope.launch {
        val spec = _draft.value.copy(id = "custom_" + UUID.randomUUID().toString().take(8), name = name.trim().ifEmpty { "Custom" }, builtIn = false)
        c.themeRepo.saveCustom(spec)
        _draft.value = spec
        c.themeRepo.apply(spec)
    }
    fun overwrite() = viewModelScope.launch {
        val d = _draft.value
        if (!d.builtIn) { c.themeRepo.saveCustom(d); c.themeRepo.apply(d) }
    }
    fun delete(id: String) = viewModelScope.launch { c.themeRepo.deleteCustom(id) }
}

private class ColorField(val label: Int, val get: (ThemeSpec) -> Long, val set: (ThemeSpec, Long) -> ThemeSpec)

private val FIELDS = listOf(
    ColorField(R.string.c_background, { it.background }, { s, v -> s.copy(background = v) }),
    ColorField(R.string.c_background_end, { it.backgroundEnd }, { s, v -> s.copy(backgroundEnd = v) }),
    ColorField(R.string.c_primary, { it.primary }, { s, v -> s.copy(primary = v) }),
    ColorField(R.string.c_secondary, { it.secondary }, { s, v -> s.copy(secondary = v) }),
    ColorField(R.string.c_button, { it.button }, { s, v -> s.copy(button = v) }),
    ColorField(R.string.c_button_text, { it.buttonText }, { s, v -> s.copy(buttonText = v) }),
    ColorField(R.string.c_accent, { it.accent }, { s, v -> s.copy(accent = v) }),
    ColorField(R.string.c_neon, { it.neon }, { s, v -> s.copy(neon = v) }),
    ColorField(R.string.c_text, { it.text }, { s, v -> s.copy(text = v) }),
    ColorField(R.string.c_card, { it.cardBackground }, { s, v -> s.copy(cardBackground = v) }),
    ColorField(R.string.c_card_back, { it.cardBack }, { s, v -> s.copy(cardBack = v) }),
    ColorField(R.string.c_card_back_end, { it.cardBackEnd }, { s, v -> s.copy(cardBackEnd = v) }),
    ColorField(R.string.c_border, { it.border }, { s, v -> s.copy(border = v) }),
    ColorField(R.string.c_nav, { it.navBackground }, { s, v -> s.copy(navBackground = v) }),
    ColorField(R.string.c_nav_selected, { it.navSelected }, { s, v -> s.copy(navSelected = v) }),
    ColorField(R.string.c_dialog, { it.dialogBackground }, { s, v -> s.copy(dialogBackground = v) }),
)

@Composable
fun DesignStudioScreen(vm: DesignViewModel, globalAnimations: Boolean) {
    val draft by vm.draft.collectAsStateWithLifecycle()
    val custom by vm.custom.collectAsStateWithLifecycle()
    val active by vm.active.collectAsStateWithLifecycle()
    var pickField by remember { mutableStateOf<ColorField?>(null) }
    var showSave by remember { mutableStateOf(false) }
    var applied by remember { mutableStateOf(false) }
    val t = LocalSongTheme.current

    ScreenColumn {
        SongTopBar(stringResource(R.string.design_studio))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // ---- live preview (uses the draft, not the active theme)
            Text(stringResource(R.string.live_preview), color = t.textSecondaryC, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
            SonglineTheme(draft, globalAnimations) { ThemePreview() }

            SectionLabel(stringResource(R.string.presets))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ThemePresets.ALL, key = { it.id }) { p ->
                    PresetChip(p, selected = draft.id == p.id, onClick = { vm.load(p) })
                }
            }
            SectionLabel(stringResource(R.string.my_themes))
            if (custom.isEmpty()) {
                Text(stringResource(R.string.no_custom_themes), color = t.textSecondaryC)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(custom, key = { it.id }) { p ->
                        PresetChip(p, selected = draft.id == p.id, onClick = { vm.load(p) }, onDelete = { vm.delete(p.id) })
                    }
                }
            }

            SectionLabel(stringResource(R.string.colors))
            FIELDS.forEach { f ->
                val col = Color(f.get(draft))
                SongSurface(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { pickField = f }) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(f.label), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Box(Modifier.size(34.dp).clip(CircleShape).background(col).border(2.dp, t.textC.copy(alpha = 0.7f), CircleShape))
                    }
                }
            }

            SectionLabel(stringResource(R.string.background_gradient))
            SettingRow(stringResource(R.string.use_gradient), null, { SongSwitch(draft.gradientEnabled) { v -> vm.edit { it.copy(gradientEnabled = v) } } })
            Spacer(Modifier.height(8.dp))
            FlowRowSimple {
                ChipChoice(stringResource(R.string.grad_vertical), draft.gradientStyle == GradientStyle.VERTICAL, { vm.edit { it.copy(gradientStyle = GradientStyle.VERTICAL) } })
                ChipChoice(stringResource(R.string.grad_diagonal), draft.gradientStyle == GradientStyle.DIAGONAL, { vm.edit { it.copy(gradientStyle = GradientStyle.DIAGONAL) } })
                ChipChoice(stringResource(R.string.grad_radial), draft.gradientStyle == GradientStyle.RADIAL, { vm.edit { it.copy(gradientStyle = GradientStyle.RADIAL) } })
            }
            Spacer(Modifier.height(8.dp))
            SettingRow(stringResource(R.string.button_gradient), null, { SongSwitch(draft.buttonGradient) { v -> vm.edit { it.copy(buttonGradient = v) } } })

            SectionLabel(stringResource(R.string.bg_effects))
            FlowRowSimple {
                ChipChoice(stringResource(R.string.fx_none), draft.bgEffect == BgEffect.NONE, { vm.edit { it.copy(bgEffect = BgEffect.NONE) } })
                ChipChoice(stringResource(R.string.fx_notes), draft.bgEffect == BgEffect.NOTES, { vm.edit { it.copy(bgEffect = BgEffect.NOTES) } })
                ChipChoice(stringResource(R.string.fx_stars), draft.bgEffect == BgEffect.STARS, { vm.edit { it.copy(bgEffect = BgEffect.STARS) } })
                ChipChoice(stringResource(R.string.fx_equalizer), draft.bgEffect == BgEffect.EQUALIZER, { vm.edit { it.copy(bgEffect = BgEffect.EQUALIZER) } })
                ChipChoice(stringResource(R.string.fx_sparks), draft.bgEffect == BgEffect.SPARKS, { vm.edit { it.copy(bgEffect = BgEffect.SPARKS) } })
            }
            Spacer(Modifier.height(8.dp))
            SliderRow(R.string.fx_intensity, draft.bgEffectIntensity, 0f..1f) { v -> vm.edit { it.copy(bgEffectIntensity = v) } }

            SectionLabel(stringResource(R.string.effects))
            SliderRow(R.string.glow_strength, draft.glow, 0f..1f) { v -> vm.edit { it.copy(glow = v) } }
            SliderRow(R.string.shadow, draft.shadow, 0f..1f) { v -> vm.edit { it.copy(shadow = v) } }
            SliderRow(R.string.transparency, draft.surfaceAlpha, 0.2f..1f) { v -> vm.edit { it.copy(surfaceAlpha = v) } }
            SliderRow(R.string.button_radius, draft.buttonCorner.toFloat(), 0f..36f) { v -> vm.edit { it.copy(buttonCorner = v.toInt()) } }
            SliderRow(R.string.card_radius, draft.cardCorner.toFloat(), 0f..36f) { v -> vm.edit { it.copy(cardCorner = v.toInt()) } }
            SliderRow(R.string.border_width, draft.borderWidth, 0f..6f) { v -> vm.edit { it.copy(borderWidth = v) } }
            SettingRow(stringResource(R.string.animations), stringResource(R.string.animations_theme_sub), { SongSwitch(draft.animations) { v -> vm.edit { it.copy(animations = v) } } })
            Spacer(Modifier.height(24.dp))
        }

        // ---- action bar
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(
                if (applied) stringResource(R.string.applied) else stringResource(R.string.apply_theme),
                onClick = { vm.apply(); applied = true }, modifier = Modifier.fillMaxWidth(), height = 56.dp,
                icon = Icons.Filled.Check,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(stringResource(R.string.save_as_new), { showSave = true }, Modifier.weight(1f), ButtonStyle.OUTLINE, 50.dp, icon = Icons.Filled.Save, fontSize = 13)
                if (!draft.builtIn) NeonButton(stringResource(R.string.overwrite), { vm.overwrite() }, Modifier.weight(1f), ButtonStyle.OUTLINE, 50.dp, fontSize = 13)
                NeonButton(stringResource(R.string.reset), { vm.reset(); applied = false }, Modifier.weight(1f), ButtonStyle.OUTLINE, 50.dp, icon = Icons.Filled.Refresh, fontSize = 13)
            }
        }
    }

    LaunchedEffect(draft) { applied = false }

    pickField?.let { f ->
        ColorPickerDialog(
            title = stringResource(f.label), initial = Color(f.get(draft)),
            confirmText = stringResource(R.string.ok), cancelText = stringResource(R.string.cancel),
            onDismiss = { pickField = null },
            onConfirm = { col -> vm.edit { s -> f.set(s, col.toLong()) }; pickField = null },
        )
    }
    if (showSave) {
        var name by remember { mutableStateOf("") }
        SongDialog(
            onDismiss = { showSave = false }, title = stringResource(R.string.save_theme),
            confirmText = stringResource(R.string.save), onConfirm = { vm.saveAs(name); showSave = false },
            dismissText = stringResource(R.string.cancel),
        ) { SongField(name, { name = it }, stringResource(R.string.theme_name)) }
    }
}

@Composable
private fun SliderRow(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val t = LocalSongTheme.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.width(130.dp), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = t.neonC, activeTrackColor = t.neonC, inactiveTrackColor = t.borderC.copy(alpha = 0.4f)),
        )
    }
}

@Composable
private fun PresetChip(p: ThemeSpec, selected: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)? = null) {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.buttonCorner.dp)
    Row(
        Modifier.clip(shape).background(t.cardC.copy(alpha = 0.8f))
            .border(if (selected) 2.dp else 1.dp, if (selected) t.neonC else t.borderC, shape)
            .clickable(onClick = onClick).padding(start = 12.dp, end = if (onDelete != null) 4.dp else 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(p.background, p.primary, p.secondary, p.neon).forEach {
            Box(Modifier.padding(end = 4.dp).size(16.dp).clip(CircleShape).background(Color(it)).border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape))
        }
        Text(p.name, Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        if (onDelete != null) IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Close, null, tint = t.textSecondaryC, modifier = Modifier.size(16.dp))
        }
    }
}

/** Mini app screen rendered with the draft theme: background effect, buttons, card, card back, nav and dialog. */
@Composable
private fun ThemePreview() {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.cardCorner.dp)
    Box(Modifier.fillMaxWidth().height(330.dp).clip(shape).border(t.borderWidth.dp, t.borderC, shape)) {
        SongBackground {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("SONGLINE", fontWeight = FontWeight.Black, fontSize = 22.sp, color = t.neonC)
                    Spacer(Modifier.weight(1f))
                    Text("1976", fontWeight = FontWeight.Black, fontSize = 22.sp, color = t.accentC)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SongSurface(Modifier.weight(1f).height(110.dp), glowColor = t.neonC) {
                        Column(Modifier.padding(12.dp)) {
                            Text("1984", fontWeight = FontWeight.Black, fontSize = 26.sp, color = t.neonC)
                            Text(stringResource(R.string.preview_song), fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp)
                            Text(stringResource(R.string.preview_artist), color = t.textSecondaryC, maxLines = 1, fontSize = 12.sp)
                        }
                    }
                    Box(
                        Modifier.width(80.dp).height(110.dp).clip(RoundedCornerShape(t.cardCorner.dp))
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(t.cardBackC, t.cardBackEndC)))
                            .border(t.borderWidth.dp, t.borderC, RoundedCornerShape(t.cardCorner.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text("?", fontWeight = FontWeight.Black, fontSize = 40.sp, color = Color.White.copy(alpha = 0.9f)) }
                    Box(
                        Modifier.weight(1f).height(110.dp).clip(RoundedCornerShape(t.cardCorner.dp)).background(t.dialogC)
                            .border(t.borderWidth.dp, t.borderC, RoundedCornerShape(t.cardCorner.dp)).padding(10.dp),
                    ) { Text(stringResource(R.string.c_dialog), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
                NeonButton(stringResource(R.string.play_now), {}, Modifier.fillMaxWidth(), height = 52.dp)
                NeonButton(stringResource(R.string.settings), {}, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 46.dp, fontSize = 15)
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(t.navC).padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Icon(Icons.Filled.Home, null, tint = t.navSelC)
                    Icon(Icons.Filled.LibraryMusic, null, tint = t.textSecondaryC)
                    Icon(Icons.Filled.Palette, null, tint = t.textSecondaryC)
                    Icon(Icons.Filled.Settings, null, tint = t.textSecondaryC)
                }
            }
        }
    }
}
