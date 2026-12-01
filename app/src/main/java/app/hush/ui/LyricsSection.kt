package app.hush.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.hush.HushVm
import app.hush.Prefs
import app.hush.lyrics.LyricLine
import app.hush.lyrics.Lyrics
import app.hush.lyrics.LyricsRepo
import app.hush.lyrics.LyricsUi
import kotlinx.coroutines.delay

/** Index of the line that is being sung at [positionMs], or -1 before the first line. */
private fun currentLine(lines: List<LyricLine>, positionMs: Long): Int {
    var found = -1
    for (i in lines.indices) {
        if (lines[i].timeMs <= positionMs + 150) found = i else break
    }
    return found
}

/**
 * The lyrics card under the player. It is reached by scrolling down in the player and is only
 * there when "Show lyrics" is on in Settings.
 */
@Composable
fun LyricsSection(vm: HushVm, mediaId: String?, title: String, artist: String, durationMs: Long) {
    val accent = MaterialTheme.colorScheme.primary
    val haveDuration = durationMs > 0
    var ui by remember(mediaId) { mutableStateOf<LyricsUi>(LyricsUi.Loading) }
    var attempt by remember(mediaId) { mutableStateOf(0) }
    var expanded by remember { mutableStateOf(false) }

    // Look the song up once its length is known, because the length helps pick the right version.
    LaunchedEffect(mediaId, haveDuration, attempt) {
        if (mediaId == null || title.isBlank()) return@LaunchedEffect
        if (!haveDuration) {
            delay(2500) // do not wait for a length that never comes
        }
        ui = LyricsUi.Loading
        val found = LyricsRepo.load(mediaId, title, artist, durationMs / 1000)
        ui = if (found == null) LyricsUi.None else LyricsUi.Found(found)
    }

    var position by remember { mutableLongStateOf(0L) }
    val synced = (ui as? LyricsUi.Found)?.lyrics?.synced == true
    LaunchedEffect(mediaId, synced) {
        while (synced) {
            position = vm.player.positionNow()
            delay(100)
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .background(accent.copy(alpha = 0.18f), RoundedCornerShape(28.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "LYRICS",
                modifier = Modifier.weight(1f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Dusk.Muted,
                letterSpacing = 1.5.sp
            )
            if (ui is LyricsUi.Found) TextButton(onClick = { expanded = true }) { Text("Expand") }
        }

        when (val s = ui) {
            LyricsUi.Loading -> LoadingSpinner(Modifier.fillMaxWidth().padding(vertical = 28.dp))
            LyricsUi.None -> {
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No lyrics for this song", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Dusk.Text)
                    Text(
                        "Not every song has lyrics yet.",
                        fontSize = 13.sp,
                        color = Dusk.Muted,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    TextButton(onClick = { attempt++ }) { Text("Try again") }
                }
            }
            is LyricsUi.Found -> {
                val l = s.lyrics
                if (l.synced) {
                    val now = currentLine(l.lines, position)
                    // Show the current line with a few lines either side of it.
                    val from = (now - 2).coerceAtLeast(0)
                    val to = (from + 7).coerceAtMost(l.lines.size)
                    Column(Modifier.padding(top = 4.dp)) {
                        for (i in from until to) {
                            val line = l.lines[i]
                            val isNow = i == now
                            Text(
                                line.text,
                                fontSize = if (isNow) 23.sp else 19.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = if (isNow) 29.sp else 24.sp,
                                color = if (isNow) Dusk.Text else Dusk.Text.copy(alpha = if (i < now) 0.28f else 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.player.seekTo(line.timeMs) }
                                    .padding(vertical = 6.dp)
                            )
                        }
                    }
                } else {
                    Column(Modifier.padding(top = 4.dp)) {
                        l.lines.forEach { line ->
                            Text(
                                line.text.ifBlank { " " },
                                fontSize = 17.sp,
                                lineHeight = 24.sp,
                                color = Dusk.Text,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    (if (l.synced) "Lyrics from " else "Text only, no timing. From ") + l.source,
                    fontSize = 11.sp,
                    color = Dusk.Muted,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }

    val found = (ui as? LyricsUi.Found)?.lyrics
    if (expanded && found != null) {
        FullLyrics(vm, found, title, position) { expanded = false }
    }
}

/** Full-screen lyrics. Follows the song; tap a line to jump to it. */
@Composable
private fun FullLyrics(vm: HushVm, lyrics: Lyrics, title: String, position: Long, onClose: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var follow by remember { mutableStateOf(true) }
    val now = if (lyrics.synced) currentLine(lyrics.lines, position) else -1

    LaunchedEffect(dragged) { if (dragged) follow = false }
    LaunchedEffect(now, follow) {
        if (follow && now >= 0) listState.animateScrollToItem((now - 2).coerceAtLeast(0))
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Dusk.Bg)
        ) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoundIconButton(Icons.Filled.KeyboardArrowDown, "Close lyrics", onClose)
                    Text(
                        title,
                        modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Dusk.Muted,
                        maxLines = 1
                    )
                    Box(Modifier.height(40.dp).padding(horizontal = 20.dp))
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 26.dp, vertical = 24.dp)
                ) {
                    itemsIndexed(lyrics.lines) { i, line ->
                        val isNow = i == now
                        Text(
                            line.text.ifBlank { " " },
                            fontSize = if (isNow) 28.sp else 24.sp,
                            lineHeight = if (isNow) 34.sp else 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                !lyrics.synced -> Dusk.Text
                                isNow -> Dusk.Text
                                i < now -> Dusk.Text.copy(alpha = 0.22f)
                                else -> Dusk.Text.copy(alpha = 0.45f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = lyrics.synced && line.timeMs >= 0) {
                                    vm.player.seekTo(line.timeMs)
                                    follow = true
                                }
                                .padding(vertical = 8.dp)
                        )
                    }
                }
                Text(
                    (if (lyrics.synced) "Lyrics from " else "Text only, no timing. From ") + lyrics.source +
                        if (lyrics.synced) " · tap a line to jump" else "",
                    fontSize = 11.sp,
                    color = Dusk.Muted,
                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 12.dp)
                )
            }
            if (!follow && lyrics.synced) {
                Button(
                    onClick = { follow = true },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Dusk.OnAccent),
                    modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(24.dp)
                ) {
                    Icon(Icons.Filled.Refresh, null)
                    Text("  Sync")
                }
            }
        }
    }
}
