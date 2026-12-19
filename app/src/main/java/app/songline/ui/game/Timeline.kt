package app.songline.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.songline.game.SongCard
import app.songline.theme.LocalSongTheme
import app.songline.theme.neonGlow
import app.songline.ui.components.SongSurface

private sealed interface TItem {
    data class Slot(val index: Int) : TItem
    data class Existing(val card: SongCard) : TItem
    object Placeholder : TItem
    data class Revealed(val card: SongCard, val ok: Boolean) : TItem
}

@Composable
fun TimelineRow(
    cards: List<SongCard>,
    modifier: Modifier = Modifier,
    selectedSlot: Int? = null,
    interactive: Boolean = false,
    onSelectSlot: (Int) -> Unit = {},
    revealCard: SongCard? = null,
    revealSlot: Int? = null,
    revealOk: Boolean = true,
) {
    val items = remember(cards, selectedSlot, interactive, revealCard, revealSlot, revealOk) {
        buildList<TItem> {
            for (i in 0..cards.size) {
                if (revealCard != null && revealSlot == i) add(TItem.Revealed(revealCard, revealOk))
                else if (interactive) {
                    if (selectedSlot == i) add(TItem.Placeholder) else add(TItem.Slot(i))
                }
                if (i < cards.size) add(TItem.Existing(cards[i]))
            }
        }
    }
    val state = rememberLazyListState()
    val focusIndex = items.indexOfFirst { it is TItem.Placeholder || it is TItem.Revealed }
    LaunchedEffect(focusIndex, items.size) { if (focusIndex >= 0) state.animateScrollToItem(maxOf(0, focusIndex - 1)) }

    LazyRow(modifier, state = state, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        items(items.size) { idx ->
            when (val it = items[idx]) {
                is TItem.Slot -> SlotButton { onSelectSlot(it.index) }
                is TItem.Existing -> YearCard(it.card)
                TItem.Placeholder -> PlaceholderCard()
                is TItem.Revealed -> YearCard(it.card, highlight = if (it.ok) Color(0xFF2EE66B) else Color(0xFFFF3B4E))
            }
        }
    }
}

@Composable
private fun SlotButton(onClick: () -> Unit) {
    val t = LocalSongTheme.current
    Box(
        Modifier.height(150.dp).width(44.dp).clip(RoundedCornerShape(t.buttonCorner.coerceAtMost(22).dp))
            .border(1.5.dp, t.neonC.copy(alpha = 0.6f), RoundedCornerShape(t.buttonCorner.coerceAtMost(22).dp))
            .background(t.neonC.copy(alpha = 0.08f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.Add, null, tint = t.neonC) }
}

@Composable
private fun PlaceholderCard() {
    val t = LocalSongTheme.current
    val shape = RoundedCornerShape(t.cardCorner.dp)
    Box(
        Modifier.width(128.dp).height(172.dp).neonGlow(t.neonC, t.glow, t.cardCorner.dp).clip(shape)
            .background(Brush.linearGradient(listOf(t.cardBackC, t.cardBackEndC))).border(2.dp, t.neonC, shape),
        contentAlignment = Alignment.Center,
    ) { Text("?", fontSize = 56.sp, fontWeight = FontWeight.Black, color = Color.White) }
}

@Composable
fun YearCard(card: SongCard, highlight: Color? = null, modifier: Modifier = Modifier) {
    val t = LocalSongTheme.current
    SongSurface(modifier.width(128.dp).height(172.dp), borderColor = highlight, glowColor = highlight) {
        Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(listOf(t.cardBackC, t.cardBackEndC))), contentAlignment = Alignment.Center) {
                if (card.coverUrl.isNotBlank()) AsyncImage(card.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.Filled.MusicNote, null, tint = Color.White)
            }
            Spacer(Modifier.height(4.dp))
            Text(card.year.toString(), fontSize = 26.sp, fontWeight = FontWeight.Black, color = highlight ?: t.neonC)
            Text(card.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 14.sp)
            Text(card.artist, fontSize = 11.sp, color = t.textSecondaryC, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

/** Card back used for hidden songs. Flips to reveal [front] when [revealed] is true. */
@Composable
fun FlipCard(revealed: Boolean, modifier: Modifier = Modifier, front: @Composable () -> Unit) {
    val t = LocalSongTheme.current
    val rot by androidx.compose.animation.core.animateFloatAsState(
        if (revealed) 180f else 0f,
        if (t.animations) androidx.compose.animation.core.tween(750) else androidx.compose.animation.core.snap(),
        label = "flip",
    )
    val shape = RoundedCornerShape(t.cardCorner.dp)
    Box(
        modifier.graphicsLayer { rotationY = rot; cameraDistance = 14f * density }.neonGlow(t.neonC, t.glow * 0.8f, t.cardCorner.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (rot <= 90f) {
            Box(
                Modifier.fillMaxSize().clip(shape).background(Brush.linearGradient(listOf(t.cardBackC, t.cardBackEndC))).border(t.borderWidth.dp + 1.dp, Color.White.copy(alpha = 0.5f), shape),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.MusicNote, null, tint = Color.White.copy(alpha = 0.95f), modifier = Modifier.size(64.dp))
                    Text("?", fontSize = 64.sp, fontWeight = FontWeight.Black, color = Color.White)
                }
            }
        } else {
            Box(Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }) { front() }
        }
    }
}
