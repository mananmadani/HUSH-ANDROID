package app.hush.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import app.hush.HushVm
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

/** What the lyrics lookup for the current song has found so far. */
class LyricsController(val ui: LyricsUi, val retry: () -> Unit)

/** Looks the song up once its length is known (the length helps pick the right version). */
@Composable
fun rememberLyrics(enabled: Boolean, mediaId: String?, title: String, artist: String, durationMs: Long): LyricsController {
    var ui by remember(mediaId) { mutableStateOf<LyricsUi>(LyricsUi.Loading) }
    var attempt by remember(mediaId) { mutableStateOf(0) }
    val haveDuration = durationMs > 0

    LaunchedEffect(enabled, mediaId, haveDuration, attempt) {
        if (!enabled || mediaId == null || title.isBlank()) return@LaunchedEffect
        if (!haveDuration) delay(2500) // do not wait for a length that never comes
        ui = LyricsUi.Loading
        val found = LyricsRepo.load(mediaId, title, artist, durationMs / 1000)
        ui = if (found == null) LyricsUi.None else LyricsUi.Found(found)
    }
    return LyricsController(ui) { attempt++ }
}

/** Playback position, refreshed ten times a second while synced lyrics are on screen. */
@Composable
fun rememberLyricsPosition(vm: HushVm, active: Boolean): MutableLongState {
    val position = remember { mutableLongStateOf(0L) }
    LaunchedEffect(active) {
        while (active) {
            position.longValue = vm.player.positionNow()
            delay(100)
        }
    }
    return position
}

/** Fades the top and bottom edge of whatever it is applied to. */
private fun Modifier.fadingEdges(fraction: Float): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                fraction to Color.Black,
                1f - fraction to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * The scrolling lines, shared by the small card and the full-screen view. The line being sung is
 * big and bright, the rest are smaller and dimmer, and the change between the two is animated.
 */
@Composable
private fun LyricsList(
    lyrics: Lyrics,
    position: () -> Long,
    fontSp: Int,
    focus: Float,
    horizontalPadding: Dp,
    follow: Boolean,
    onUserDrag: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) onUserDrag() }

    val now by remember(lyrics) {
        derivedStateOf { if (lyrics.synced) currentLine(lyrics.lines, position()) else -1 }
    }
    LaunchedEffect(now, follow) {
        if (follow && now >= 0) listState.animateScrollToItem(now)
    }

    BoxWithConstraints(modifier) {
        // The padding lets the first line start part-way down and the last line reach the same place.
        val top = maxHeight * focus
        val bottom = maxHeight * (1f - focus)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().fadingEdges(0.12f),
            contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = top, bottom = bottom)
        ) {
            itemsIndexed(lyrics.lines) { i, line ->
                val active = !lyrics.synced || i == now
                val t by animateFloatAsState(if (active) 1f else 0f, tween(350), label = "line")
                val dim = if (i < now) 0.22f else 0.45f
                // Lines further from the current one are softly blurred (Android 12 and newer, full animations only).
                val blurTarget = if (lyrics.synced && now >= 0 && Motion.full && android.os.Build.VERSION.SDK_INT >= 31) {
                    (minOf(kotlin.math.abs(i - now), 3) * 1.6f).dp
                } else 0.dp
                val blurDp by androidx.compose.animation.core.animateDpAsState(blurTarget, tween(350), label = "lineBlur")
                Text(
                    line.text.ifBlank { " " },
                    fontSize = fontSp.sp,
                    lineHeight = (fontSp * 1.25f).sp,
                    fontWeight = FontWeight.Bold,
                    color = Dusk.Text,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val s = lerp(0.84f, 1f, t)
                            scaleX = s
                            scaleY = s
                            alpha = lerp(dim, 1f, t)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .then(if (blurDp > 0.1.dp) Modifier.blur(blurDp) else Modifier)
                        .clickable(enabled = lyrics.synced && line.timeMs >= 0) { onSeek(line.timeMs) }
                        .padding(vertical = (fontSp * 0.3f).dp)
                )
            }
        }
    }
}

/**
 * The lyrics card under the player. It is reached by scrolling down in the player and is only
 * there when "Show lyrics" is on in Settings.
 */
@Composable
fun LyricsCard(
    lyrics: LyricsController,
    position: MutableLongState,
    vm: HushVm,
    onExpand: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    var follow by remember { mutableStateOf(true) }
    // After scrolling by hand, go back to following the song after a few seconds.
    LaunchedEffect(follow) {
        if (!follow) {
            delay(3000)
            follow = true
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(accent.copy(alpha = 0.18f))
            .padding(horizontal = 20.dp, vertical = 14.dp)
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
            if (lyrics.ui is LyricsUi.Found) TextButton(onClick = onExpand) { Text("Expand") }
        }

        when (val s = lyrics.ui) {
            LyricsUi.Loading -> LoadingSpinner(Modifier.fillMaxWidth().height(200.dp))
            LyricsUi.None -> {
                Column(
                    Modifier.fillMaxWidth().height(200.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    Text("No lyrics for this song", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Dusk.Text)
                    Text(
                        "Not every song has lyrics yet.",
                        fontSize = 13.sp,
                        color = Dusk.Muted,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    TextButton(onClick = lyrics.retry) { Text("Try again") }
                }
            }
            is LyricsUi.Found -> LyricsList(
                lyrics = s.lyrics,
                position = { position.longValue },
                fontSp = 18,
                focus = 0.3f,
                horizontalPadding = 0.dp,
                follow = follow,
                onUserDrag = { follow = false },
                onSeek = { vm.player.seekTo(it); follow = true },
                modifier = Modifier.fillMaxWidth().height(260.dp)
            )
        }
    }
}

/** Full-screen lyrics laid over the player. Follows the song; tap a line to jump to it. */
@Composable
fun FullLyrics(lyrics: Lyrics, position: MutableLongState, vm: HushVm, title: String, onClose: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    var follow by remember { mutableStateOf(true) }

    // Keep the screen on while the lyrics are open, so it does not sleep mid-song.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Dusk.Bg)
            // Swallow touches so nothing underneath reacts.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
            LyricsList(
                lyrics = lyrics,
                position = { position.longValue },
                fontSp = 26,
                focus = 0.33f,
                horizontalPadding = 26.dp,
                follow = follow,
                onUserDrag = { follow = false },
                onSeek = { vm.player.seekTo(it); follow = true },
                modifier = Modifier.weight(1f).fillMaxWidth()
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
