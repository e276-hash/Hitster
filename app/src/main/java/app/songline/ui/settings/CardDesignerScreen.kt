package app.songline.ui.settings

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.songline.R
import app.songline.core.AppContainer
import app.songline.data.cards.CardData
import app.songline.data.cards.CardDecor
import app.songline.data.cards.CardLayout
import app.songline.data.cards.CardLayouts
import app.songline.data.cards.CardRenderer
import app.songline.data.cards.QrCodes
import app.songline.data.cards.TextElement
import app.songline.theme.LocalSongTheme
import app.songline.theme.toLong
import app.songline.ui.components.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

class CardDesignerViewModel(private val c: AppContainer) : ViewModel() {
    private val _draft = MutableStateFlow(CardLayouts.classic())
    val draft: StateFlow<CardLayout> = _draft.asStateFlow()
    private val _saved = MutableStateFlow(true)
    val saved: StateFlow<Boolean> = _saved.asStateFlow()

    init {
        viewModelScope.launch {
            _draft.value = c.cardLayouts.layout.first()
            _saved.value = true
        }
    }

    fun edit(f: (CardLayout) -> CardLayout) {
        _draft.update(f)
        _saved.value = false
    }

    fun editElement(id: String, f: (TextElement) -> TextElement) =
        edit { l -> l.copy(elements = l.elements.map { if (it.id == id) f(it) else it }) }

    fun addElement() = edit { l ->
        l.copy(elements = l.elements + TextElement(id = UUID.randomUUID().toString().take(8), text = "{title}", y = 0.5f))
    }

    fun removeElement(id: String) = edit { l -> l.copy(elements = l.elements.filterNot { it.id == id }) }

    fun load(layout: CardLayout) {
        _draft.value = layout
        _saved.value = false
    }

    fun save() = viewModelScope.launch {
        c.cardLayouts.save(_draft.value)
        _saved.value = true
    }
}

private val VARIABLES = listOf("{title}", "{artist}", "{year}", "{decade}", "{set}", "{no}", "{id}", "{date}")

private val PRESETS: List<Pair<Int, () -> CardLayout>> = listOf(
    R.string.cd_preset_classic to { CardLayouts.classic() },
    R.string.cd_preset_retro to { CardLayouts.retro() },
    R.string.cd_preset_minimal to { CardLayouts.minimal() },
    R.string.cd_preset_bold to { CardLayouts.bold() },
)

@Composable
fun CardDesignerScreen(vm: CardDesignerViewModel, onBack: () -> Unit) {
    val t = LocalSongTheme.current
    val draft by vm.draft.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    var showBack by remember { mutableStateOf(true) }
    var longTitle by remember { mutableStateOf(false) }
    val qr = remember { QrCodes.bitmap(QrCodes.customContent("a1b2c3d4e5"), 300) }
    val sampleTitle = if (longTitle) "Bohemian Rhapsody (Remastered 2011) – Live at the Wembley Stadium" else "Get Back"
    val data = CardData(sampleTitle, if (longTitle) "Queen & Special Guests" else "The Beatles", 1969, "Mein Kartenset", "a1b2c3d4e5", 7)
    val preview: Bitmap = remember(draft, showBack, longTitle) { CardRenderer.preview(draft, data, showBack, 720, qr) }

    ScreenColumn {
        SongTopBar(stringResource(R.string.card_designer), onBack)
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ChipChoice(stringResource(R.string.cd_back), showBack, { showBack = true })
                ChipChoice(stringResource(R.string.cd_front), !showBack, { showBack = false })
                ChipChoice(stringResource(R.string.cd_long_title), longTitle, { longTitle = !longTitle })
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(
                    preview.asImageBitmap(), null,
                    Modifier.height(240.dp).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).border(1.dp, t.borderC, RoundedCornerShape(12.dp)),
                )
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionLabel(stringResource(R.string.cd_presets))
            FlowRowSimple {
                PRESETS.forEach { (label, make) -> ChipChoice(stringResource(label), false, { vm.load(make()) }) }
            }

            SectionLabel(stringResource(R.string.cd_card))
            Text(stringResource(R.string.cd_size), color = t.textSecondaryC, modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
            FlowRowSimple {
                listOf(50, 55, 60).forEach { mm -> ChipChoice("$mm mm", draft.sizeMm == mm, { vm.edit { it.copy(sizeMm = mm) } }) }
            }
            Spacer(Modifier.height(8.dp))
            CdColorRow(stringResource(R.string.cd_back_bg), draft.backBackground) { v -> vm.edit { it.copy(backBackground = v) } }
            CdColorRow(stringResource(R.string.cd_front_bg), draft.frontBackground) { v -> vm.edit { it.copy(frontBackground = v) } }
            CdColorRow(stringResource(R.string.cd_border_color), draft.borderColor) { v -> vm.edit { it.copy(borderColor = v) } }
            LabeledSlider(stringResource(R.string.cd_border_width), draft.borderWidth, 0f..4f, "%.1f pt".format(draft.borderWidth)) { v -> vm.edit { it.copy(borderWidth = v) } }
            LabeledSlider(stringResource(R.string.cd_corner), draft.cornerPt, 0f..24f, "${draft.cornerPt.roundToInt()} pt") { v -> vm.edit { it.copy(cornerPt = v) } }
            Text(stringResource(R.string.cd_decor), color = t.textSecondaryC, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp))
            FlowRowSimple {
                ChipChoice(stringResource(R.string.cd_decor_none), draft.decor == CardDecor.NONE, { vm.edit { it.copy(decor = CardDecor.NONE) } })
                ChipChoice(stringResource(R.string.cd_decor_stripe), draft.decor == CardDecor.STRIPE, { vm.edit { it.copy(decor = CardDecor.STRIPE) } })
                ChipChoice(stringResource(R.string.cd_decor_frame), draft.decor == CardDecor.FRAME, { vm.edit { it.copy(decor = CardDecor.FRAME) } })
            }
            Spacer(Modifier.height(8.dp))
            if (draft.decor != CardDecor.NONE) CdColorRow(stringResource(R.string.cd_decor_color), draft.decorColor) { v -> vm.edit { it.copy(decorColor = v) } }
            SettingRow(stringResource(R.string.cd_cut_lines), null, { SongSwitch(draft.cutLines) { v -> vm.edit { it.copy(cutLines = v) } } })
            Spacer(Modifier.height(8.dp))
            SettingRow(stringResource(R.string.cd_mirror), null, { SongSwitch(draft.mirrorBack) { v -> vm.edit { it.copy(mirrorBack = v) } } })

            SectionLabel(stringResource(R.string.cd_front_section))
            LabeledSlider(stringResource(R.string.cd_qr_size), draft.qrScale, 0.5f..0.95f, "${(draft.qrScale * 100).roundToInt()} %") { v -> vm.edit { it.copy(qrScale = v) } }
            SettingRow(stringResource(R.string.cd_show_id), null, { SongSwitch(draft.showIdOnFront) { v -> vm.edit { it.copy(showIdOnFront = v) } } })
            Spacer(Modifier.height(8.dp))
            SettingRow(stringResource(R.string.cd_front_frame), null, { SongSwitch(draft.frontFrame) { v -> vm.edit { it.copy(frontFrame = v) } } })

            SectionLabel(stringResource(R.string.cd_texts))
            Text(stringResource(R.string.cd_vars_hint), color = t.textSecondaryC, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
            draft.elements.forEach { el ->
                key(el.id) {
                    ElementEditor(el, onChange = { f -> vm.editElement(el.id, f) }, onDelete = { vm.removeElement(el.id) })
                }
            }
            NeonButton(stringResource(R.string.cd_add_text), { vm.addElement() }, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 50.dp, icon = Icons.Filled.Add, fontSize = 14)
            Spacer(Modifier.height(24.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeonButton(
                stringResource(if (saved) R.string.cd_saved else R.string.cd_save), { vm.save() }, Modifier.weight(1f), height = 56.dp,
                icon = Icons.Filled.Save, enabled = !saved,
            )
            NeonButton(stringResource(R.string.cd_reset), { vm.load(CardLayouts.classic()) }, Modifier.weight(0.7f), ButtonStyle.OUTLINE, 56.dp, icon = Icons.Filled.Refresh, fontSize = 14)
        }
    }
}

@Composable
private fun ElementEditor(el: TextElement, onChange: ((TextElement) -> TextElement) -> Unit, onDelete: () -> Unit) {
    val t = LocalSongTheme.current
    SongSurface(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.cd_text), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                RoundIconButton(Icons.Filled.Delete, size = 36.dp, onClick = onDelete)
            }
            Spacer(Modifier.height(8.dp))
            SongField(el.text, { v -> onChange { it.copy(text = v) } }, stringResource(R.string.cd_text), singleLine = false)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.cd_insert), color = t.textSecondaryC, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
            FlowRowSimple(spacing = 6) {
                VARIABLES.forEach { v -> ChipChoice(v, false, { onChange { it.copy(text = it.text + v) } }) }
            }
            Spacer(Modifier.height(6.dp))
            LabeledSlider(stringResource(R.string.cd_text_size), el.sizePt, 5f..70f, "${el.sizePt.roundToInt()} pt") { v -> onChange { it.copy(sizePt = v) } }
            LabeledSlider(stringResource(R.string.cd_pos_x), el.x, 0f..1f, "${(el.x * 100).roundToInt()} %") { v -> onChange { it.copy(x = v) } }
            LabeledSlider(stringResource(R.string.cd_pos_y), el.y, 0f..1f, "${(el.y * 100).roundToInt()} %") { v -> onChange { it.copy(y = v) } }
            StepperRow(stringResource(R.string.cd_lines), el.maxLines, 1..4, { v -> onChange { it.copy(maxLines = v) } })
            Spacer(Modifier.height(8.dp))
            FlowRowSimple(spacing = 6) {
                ChipChoice(stringResource(R.string.cd_left), el.align == 0, { onChange { it.copy(align = 0) } })
                ChipChoice(stringResource(R.string.cd_center), el.align == 1, { onChange { it.copy(align = 1) } })
                ChipChoice(stringResource(R.string.cd_right), el.align == 2, { onChange { it.copy(align = 2) } })
                ChipChoice(stringResource(R.string.cd_font_sans), el.font == 0, { onChange { it.copy(font = 0) } })
                ChipChoice(stringResource(R.string.cd_font_serif), el.font == 1, { onChange { it.copy(font = 1) } })
                ChipChoice(stringResource(R.string.cd_font_mono), el.font == 2, { onChange { it.copy(font = 2) } })
                ChipChoice(stringResource(R.string.cd_bold), el.bold, { onChange { it.copy(bold = !it.bold) } })
                ChipChoice(stringResource(R.string.cd_italic), el.italic, { onChange { it.copy(italic = !it.italic) } })
                ChipChoice(stringResource(R.string.cd_upper), el.uppercase, { onChange { it.copy(uppercase = !it.uppercase) } })
            }
            Spacer(Modifier.height(8.dp))
            CdColorRow(stringResource(R.string.cd_color), el.color) { v -> onChange { it.copy(color = v) } }
        }
    }
}

@Composable
private fun CdColorRow(label: String, value: Long, onPick: (Long) -> Unit) {
    val t = LocalSongTheme.current
    var pickerOpen by remember { mutableStateOf(false) }
    SongSurface(Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = { pickerOpen = true }) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(value)).border(2.dp, t.textC.copy(alpha = 0.7f), CircleShape))
        }
    }
    if (pickerOpen) {
        ColorPickerDialog(
            title = label, initial = Color(value),
            confirmText = stringResource(R.string.ok), cancelText = stringResource(R.string.cancel),
            onDismiss = { pickerOpen = false },
            onConfirm = { col -> onPick(col.toLong()); pickerOpen = false },
        )
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    val t = LocalSongTheme.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(valueText, color = t.neonC, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = t.neonC, activeTrackColor = t.neonC, inactiveTrackColor = t.borderC.copy(alpha = 0.4f)),
        )
    }
}
