package app.songline.ui.home

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.songline.R
import app.songline.theme.LocalSongTheme
import app.songline.theme.neonGlow
import app.songline.ui.components.*

@Composable
fun HomeScreen(onPlay: () -> Unit, onCards: () -> Unit, onDesign: () -> Unit, onSettings: () -> Unit) {
    val t = LocalSongTheme.current
    ScreenColumn(Modifier.padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        SonglineLogo(Modifier.fillMaxWidth(), textSize = 46)
        Spacer(Modifier.height(16.dp))
        val pill = RoundedCornerShape(t.buttonCorner.dp)
        Box(Modifier.align(Alignment.CenterHorizontally)) {
            Text(
                stringResource(R.string.tagline).uppercase(), fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 1.sp,
                modifier = Modifier.neonGlow(t.neonC, t.glow * 0.3f, t.buttonCorner.dp).clip(pill)
                    .border(t.borderWidth.dp, t.borderC, pill).padding(horizontal = 22.dp, vertical = 12.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            MusicHero(Modifier.fillMaxSize())
        }
        NeonButton(stringResource(R.string.play_now), onPlay, Modifier.fillMaxWidth(), height = 68.dp, icon = Icons.Filled.PlayArrow, fontSize = 22)
        Spacer(Modifier.height(12.dp))
        NeonButton(stringResource(R.string.card_management), onCards, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 58.dp, icon = Icons.Filled.LibraryMusic, fontSize = 17)
        Spacer(Modifier.height(10.dp))
        NeonButton(stringResource(R.string.design_studio), onDesign, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 58.dp, icon = Icons.Filled.Palette, fontSize = 17)
        Spacer(Modifier.height(10.dp))
        NeonButton(stringResource(R.string.settings), onSettings, Modifier.fillMaxWidth(), ButtonStyle.OUTLINE, 58.dp, icon = Icons.Filled.Settings, fontSize = 17)
        Spacer(Modifier.height(18.dp))
        Spacer(Modifier.navigationBarsPadding())
    }
}
