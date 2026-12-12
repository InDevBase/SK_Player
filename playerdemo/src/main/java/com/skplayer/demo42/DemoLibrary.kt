package com.skplayer.demo42

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Demo library.
 *
 * This is a launcher for the three bundled clips, not a redesign: the approved home
 * screen lives in `app/` and is frozen. Layout follows the SK design tokens (56 dp
 * toolbar, full-bleed list, 78 dp rows) so the prototype does not look foreign.
 */
@Composable
fun DemoLibrary(onOpen: (DemoClip) -> Unit) {
    Column(Modifier.fillMaxSize().background(BrandNavy)) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).background(BrandNavy).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("SK Player", color = BrandText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "  4.2 prototype", color = BrandCyan, fontSize = 12.sp,
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = {}) { Icon(Icons.Filled.Search, contentDescription = "Search", tint = BrandText) }
            IconButton(onClick = {}) { Icon(Icons.Filled.Sort, contentDescription = "Sort", tint = BrandText) }
            IconButton(onClick = {}) { Icon(Icons.Filled.MoreVert, contentDescription = "More options", tint = BrandText) }
        }
        Text(
            "Playback prototype · ${DEMO_CLIPS.size} clips · rotate the device at any time",
            color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(DEMO_CLIPS) { clip -> ClipRow(clip) { onOpen(clip) } }
        }
    }
}

@Composable
private fun ClipRow(clip: DemoClip, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(78.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(100.dp, 60.dp)
                .background(
                    Brush.verticalGradient(listOf(Color(clip.posterTop), Color(clip.posterBottom))),
                    RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = BrandText.copy(alpha = 0.85f), modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.Center) {
            Text(
                clip.title, color = BrandText, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                clip.description, color = TextSecondary, fontSize = 11.sp, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp),
            )
        }
        Box(Modifier.width(4.dp))
    }
}
