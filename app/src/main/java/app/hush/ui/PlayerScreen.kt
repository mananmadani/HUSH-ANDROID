package app.hush.ui

import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.DpSize
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import app.hush.HushVm
import app.hush.Prefs
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
fun PlayerScreen(vm: HushVm, onClose: () -> Unit) {
    val context = LocalContext.current
    val state by vm.player.state.collectAsState()
    val playError by vm.player.error.collectAsState()
    val sleep by vm.player.sleep.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val liked by remember(state.mediaId) {
        vm.repo.isLiked(state.mediaId ?: "")
    }.collectAsState(initial = false)
    val accent = MaterialTheme.colorScheme.primary
    val openArtist = LocalOpenArtist.current
    val haptic = rememberHaptics()

    var scrub by remember { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()
    // How far the player has been dragged down; it follows your finger and springs back if you let go early.
    val dragY = remember { Animatable(0f) }
    val settle = spring<Float>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
    val seekSource = remember { MutableInteractionSource() }
    val seeking by seekSource.collectIsDraggedAsState()
    val thumb by animateDpAsState(if (seeking) 24.dp else 14.dp, spring(0.55f, Spring.StiffnessMedium), label = "thumb")
    val trackH by animateDpAsState(if (seeking && Motion.on) 10.dp else 4.dp, spring(0.7f, Spring.StiffnessMedium), label = "trackH")
    var picking by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }

    // Colour wash taken from the cover art.
    var target by remember { mutableStateOf(Dusk.Violet) }
    LaunchedEffect(state.art) {
        val url = state.art ?: return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(96).build()
        val bitmap = ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
        if (bitmap != null) {
            val palette = withContext(Dispatchers.Default) {
                Palette.from(bitmap).maximumColorCount(12).generate()
            }
            val rgb = palette.getDarkVibrantColor(
                palette.getDarkMutedColor(palette.getMutedColor(android.graphics.Color.rgb(124, 92, 255)))
            )
            target = Color(rgb)
        }
    }
    val wash by animateColorAsState(target, tween(700), label = "wash")

    val fraction = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
    val shownMs = scrub?.let { (it * state.durationMs).toLong() } ?: state.positionMs

    // With lyrics on, the player becomes a page you can scroll down; dragging down at the top still closes it.
    val lyricsOn = Prefs.lyricsEnabled
    val lyrics = rememberLyrics(lyricsOn, state.mediaId, state.title, state.artist, state.durationMs)
    val lyricsPos = rememberLyricsPosition(vm, lyricsOn && ((lyrics.ui as? app.hush.lyrics.LyricsUi.Found)?.lyrics?.synced == true))
    var lyricsOpen by remember { mutableStateOf(false) }
    LaunchedEffect(state.mediaId) { lyricsOpen = false }
    BackHandler(enabled = lyricsOpen) { lyricsOpen = false }
    val closeOnPull = remember {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f) {
                    pulled += available.y
                    scope.launch { dragY.snapTo(pulled * 0.9f) }
                } else if (available.y < 0f && pulled != 0f) {
                    pulled = 0f
                    scope.launch { dragY.snapTo(0f) }
                }
                return Offset.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                val close = pulled > 160f
                pulled = 0f
                if (close) onClose() else dragY.animateTo(0f, settle)
                return Velocity.Zero
            }
        }
    }

    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoundIconButton(Icons.Filled.KeyboardArrowDown, "Close player", onClose)
                Text(
                    "NOW PLAYING",
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Dusk.Muted,
                    letterSpacing = 1.5.sp
                )
                RoundIconButton(Icons.AutoMirrored.Filled.QueueMusic, "Queue", { showQueue = true })
            }

            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                val side = if (maxWidth < maxHeight) maxWidth else maxHeight
                // The cover grows out of the mini player, shrinks when paused and cross-fades between songs.
                val enter = remember { Animatable(if (Motion.on) 0f else 1f) }
                LaunchedEffect(Unit) {
                    if (Motion.on) enter.animateTo(1f, spring(0.8f, Spring.StiffnessLow))
                }
                val breathe by animateFloatAsState(
                    if (state.playing || !Motion.on) 1f else 0.84f,
                    if (Motion.full) spring(0.5f, Spring.StiffnessMedium) else tween(250),
                    label = "breathe"
                )
                val lift = ((breathe - 0.84f) / 0.16f).coerceIn(0f, 1f)
                AnimatedContent(
                    targetState = state.art to state.title,
                    modifier = Modifier
                        .graphicsLayer {
                            val e = enter.value
                            val sc = 0.16f + 0.84f * e
                            scaleX = sc
                            scaleY = sc
                            alpha = (e * 3f).coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0.1f, 1.9f)
                        }
                        .graphicsLayer {
                            // Dragging the player down shrinks the cover toward the mini player's corner.
                            val d = if (Motion.on) (dragY.value / 700f).coerceIn(0f, 1f) else 0f
                            val k = 1f - 0.45f * d
                            scaleX = k
                            scaleY = k
                            transformOrigin = TransformOrigin(0.1f, 1.0f)
                        }
                        .graphicsLayer { scaleX = breathe; scaleY = breathe }
                        .shadow((4 + 28 * lift).dp, RoundedCornerShape(32.dp), clip = false),
                    transitionSpec = {
                        (fadeIn(tween(420)) + scaleIn(tween(420), initialScale = 0.9f)) togetherWith fadeOut(tween(260))
                    },
                    contentAlignment = Alignment.Center,
                    label = "cover"
                ) { (art, title) -> Art(art, side, radius = 32.dp, seed = title) }
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AnimatedContent(
                    targetState = Triple(state.mediaId, state.title, state.artist),
                    modifier = Modifier.weight(1f),
                    transitionSpec = {
                        (fadeIn(tween(320)) + slideInHorizontally(tween(340)) { it / 6 }) togetherWith
                            (fadeOut(tween(200)) + slideOutHorizontally(tween(220)) { -it / 6 })
                    },
                    label = "title"
                ) { (_, title, artist) ->
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        artist,
                        modifier = Modifier.clickable(enabled = artist.isNotBlank()) { openArtist(artist) },
                        fontSize = 15.sp,
                        color = Dusk.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
                IconButton(onClick = { haptic(Tap.Tick); picking = true }) {
                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to playlist")
                }
                IconButton(onClick = {
                    haptic(Tap.Confirm)
                    state.asSong()?.let { vm.setLiked(it, !liked) }
                }) {
                    LikeHeart(liked, if (liked) accent else Dusk.Text)
                }
            }

            Slider(
                value = scrub ?: fraction.coerceIn(0f, 1f),
                onValueChange = { scrub = it },
                onValueChangeFinished = {
                    scrub?.let { vm.player.seekTo((it * state.durationMs).toLong()) }
                    scrub = null
                },
                enabled = state.durationMs > 0,
                interactionSource = seekSource,
                thumb = {
                    SliderDefaults.Thumb(
                        interactionSource = seekSource,
                        thumbSize = DpSize(thumb, thumb),
                        colors = SliderDefaults.colors(thumbColor = Dusk.Text)
                    )
                },
                track = {
                    // The track gets thicker while you touch it.
                    val frac = (scrub ?: fraction).coerceIn(0f, 1f)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(trackH)
                            .clip(CircleShape)
                            .background(Dusk.Text.copy(alpha = 0.2f))
                    ) {
                        Box(Modifier.fillMaxWidth(frac).height(trackH).background(Dusk.Text))
                    }
                },
                colors = SliderDefaults.colors(
                    thumbColor = Dusk.Text,
                    activeTrackColor = Dusk.Text,
                    inactiveTrackColor = Dusk.Text.copy(alpha = 0.2f)
                ),
                modifier = Modifier.padding(top = 8.dp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatTime(shownMs), fontSize = 12.sp, color = Dusk.Muted)
                Text(formatTime(state.durationMs), fontSize = 12.sp, color = Dusk.Muted)
            }

            val notice by vm.player.notice.collectAsState()
            notice?.let { text ->
                Text(text, fontSize = 12.sp, color = Dusk.Muted, modifier = Modifier.padding(top = 10.dp))
            }
            playError?.let { failure ->
                PlayFailureBanner(
                    failure,
                    onRetry = { haptic(Tap.Tick); vm.player.retry() },
                    onSkip = { haptic(Tap.Tick); vm.player.skipFailed() }
                )
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { haptic(Tap.Click); vm.player.toggleShuffle() }) {
                    Icon(Icons.Filled.Shuffle, "Shuffle", tint = if (state.shuffle) accent else Dusk.Muted)
                }
                IconButton(onClick = { haptic(Tap.Heavy); vm.player.previous() }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipPrevious, "Previous", modifier = Modifier.size(36.dp))
                }
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable(onClickLabel = if (state.playing) "Pause" else "Play") {
                            haptic(Tap.Heavy)
                            vm.player.toggle()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (state.loading && !state.playing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 3.dp,
                            color = Dusk.OnAccent
                        )
                    } else {
                        PlayPauseIcon(state.playing, Dusk.OnAccent, 40.dp)
                    }
                }
                IconButton(onClick = { haptic(Tap.Heavy); vm.player.next() }, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Filled.SkipNext, "Next", modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = { haptic(Tap.Click); vm.player.cycleRepeat() }) {
                    val on = state.repeatMode != Player.REPEAT_MODE_OFF
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        "Repeat",
                        tint = if (on) accent else Dusk.Muted
                    )
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    state.mediaId?.let { shareSong(context, state.title, state.artist, it) }
                }) { Icon(Icons.Filled.Share, "Share", tint = Dusk.Muted) }
                IconButton(onClick = { haptic(Tap.Tick); showQueue = true }) {
                    Icon(Icons.Filled.Bedtime, "Sleep timer", tint = if (sleep.active) accent else Dusk.Muted)
                }
            }
            if (lyricsOn) {
                Text(
                    "Scroll down for lyrics",
                    fontSize = 11.sp,
                    color = Dusk.Muted,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragY.value
                val p = (dragY.value / 2000f).coerceIn(0f, 0.07f)
                scaleX = 1f - p
                scaleY = 1f - p
            }
            .background(Dusk.Bg)
            .background(Brush.verticalGradient(listOf(wash.copy(alpha = if (Prefs.light) 0.4f else 0.65f), Dusk.Bg)))
            .then(
                if (lyricsOn) {
                    Modifier.nestedScroll(closeOnPull)
                } else {
                    Modifier.pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragY.value > 200f) onClose() else scope.launch { dragY.animateTo(0f, settle) }
                            },
                            onDragCancel = { scope.launch { dragY.animateTo(0f, settle) } },
                            onVerticalDrag = { change, delta ->
                                change.consume()
                                scope.launch { dragY.snapTo((dragY.value + delta).coerceAtLeast(0f)) }
                            }
                        )
                    }
                }
            )
    ) {
        if (!lyricsOn) {
            body()
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val screen = maxHeight
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Box(Modifier.fillMaxWidth().height(screen)) { body() }
                    LyricsCard(lyrics, lyricsPos, vm) { lyricsOpen = true }
                    androidx.compose.foundation.layout.Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
    val foundLyrics = (lyrics.ui as? app.hush.lyrics.LyricsUi.Found)?.lyrics
    AnimatedVisibility(
        visible = lyricsOpen && foundLyrics != null,
        enter = fadeIn(tween(250)) + slideInVertically(tween(300)) { it / 8 },
        exit = fadeOut(tween(200))
    ) {
        if (foundLyrics != null) FullLyrics(foundLyrics, lyricsPos, vm, state.title) { lyricsOpen = false }
    }
    }

    if (picking) {
        PlaylistPickerDialog(
            playlists = playlists,
            onPick = { id -> haptic(Tap.Confirm); state.asSong()?.let { vm.addToPlaylist(id, it) }; picking = false },
            onCreate = { name -> haptic(Tap.Confirm); vm.createPlaylist(name, state.asSong()); picking = false },
            onDismiss = { picking = false }
        )
    }
    if (showQueue) QueueSheet(vm) { showQueue = false }
}
